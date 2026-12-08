package com.ysj.evergarden.ui.archive

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ysj.evergarden.archive.ArchiveApi
import com.ysj.evergarden.archive.ArchiveItem
import com.ysj.evergarden.archive.ArchiveItemsAddBody
import com.ysj.evergarden.archive.ArchiveLayout
import com.ysj.evergarden.archive.IncompleteMedia
import com.ysj.evergarden.archive.MediaLimit
import com.ysj.evergarden.archive.MediaStatus
import com.ysj.evergarden.archive.MediaType
import com.ysj.evergarden.archive.MediaUploadFile
import com.ysj.evergarden.archive.MediaUploadTicket
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.network.await
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source

/**
 * 사진 · 영상을 아카이브에 넣기 (MEDIA-01 · ARCH-06, iOS `ArchiveMediaUpload`)
 * 1. 사진 선택기에서 고른 파일의 형식 · 크기 · 가로세로(영상은 길이까지)를 읽음
 * 2. POST /media/upload-urls 로 올릴 주소를 받음 (한 번에 최대 20개)
 * 3. 주소마다 파일을 직접 PUT — 서명에 Content-Type과 크기가 들어 있어 둘이 정확히 같아야 해요
 * 4. POST /media/complete → READY (사진은 서버가 EXIF 촬영 시각 · 좌표를 읽음)
 * 5. POST /archives/{id}/items 로 담기
 *
 * 원본(JPEG · PNG · HEIC · WEBP)을 그대로 올려야 EXIF가 남아요. 서버가 받지 않는 형식이나 10MB가 넘는 사진만
 * JPEG으로 바꾸고, 이때도 촬영 시각 · 위치 EXIF는 옮겨 담아요. 영상은 바꾸지 않고 200MB를 넘으면 건너뛰어요
 */
class ArchiveMediaUpload(context: Context) {
  enum class Phase { IDLE, PREPARING, UPLOADING, SAVING, FINISHED, FAILED }

  private val context = context.applicationContext

  var phase by mutableStateOf(Phase.IDLE)
    private set
  /** 실패 이유 (FAILED일 때) */
  var failure by mutableStateOf<String?>(null)
    private set
  /** 이번에 고른 개수 */
  var total by mutableIntStateOf(0)
    private set
  /** 0 ~ 1 — 받기 · 올리기 · 담기를 합친 진행률 */
  var progress by mutableDoubleStateOf(0.0)
    private set
  var added by mutableStateOf<List<ArchiveItem>>(emptyList())
    private set
  /** 못 넣은 파일마다 이유 한 줄 */
  var skipped by mutableStateOf<List<String>>(emptyList())
    private set

  val isRunning get() = phase == Phase.PREPARING || phase == Phase.UPLOADING || phase == Phase.SAVING

  /** 화면 문구 — "사진 3장 올리는 중" */
  val statusText: String
    get() = when (phase) {
      Phase.IDLE -> ""
      Phase.PREPARING -> "사진 ${total}장 준비하는 중"
      Phase.UPLOADING -> "사진 ${total}장 올리는 중"
      Phase.SAVING -> "아카이브에 담는 중"
      Phase.FINISHED ->
        if (skipped.isEmpty()) "${added.size}장을 담았어요" else "${added.size}장을 담았어요 · ${skipped.size}장은 못 넣었어요"
      Phase.FAILED -> failure ?: GENERIC_FAILURE
    }

  private val sentBytes = ConcurrentHashMap<Long, Long>()
  private var uploadTotalBytes = 1L

  fun reset() {
    phase = Phase.IDLE
    failure = null
    total = 0
    progress = 0.0
    added = emptyList()
    skipped = emptyList()
  }

  /**
   * 고른 파일을 올리고 아카이브에 담아요. 담긴 항목을 돌려줘요 (실패하면 빈 목록)
   * @param needsCover 대표 사진이 없으면 true — 처음 담긴 사진을 대표로 정해요 (서버는 자동으로 안 정해요)
   * @param layouts 실제로 담기는 장수를 받아 쪽 · 자리를 돌려줘요
   */
  suspend fun run(
    uris: List<Uri>,
    archiveId: Long,
    needsCover: Boolean = false,
    layouts: (Int) -> List<ArchiveLayout> = { emptyList() },
  ): List<ArchiveItem> {
    if (uris.isEmpty() || isRunning) return emptyList()
    reset()
    val ready = prepareAndUpload(uris)
    if (ready.isEmpty()) return emptyList()
    return try {
      val placed = layouts(ready.size)
      val bodies = ready.mapIndexed { index, mediaId -> ArchiveItemsAddBody.Item(mediaId, placed.getOrNull(index)) }
      val items = Api.client.data(ArchiveApi.addItems(archiveId, bodies))
      added = items
      // 영상은 대표가 될 수 없어요. 실패해도 담기는 끝났으니 넘어가요
      if (needsCover) {
        items.firstOrNull { it.media.type == MediaType.IMAGE }?.let { first ->
          runCatching { Api.client.data(ArchiveApi.setCover(archiveId, first.itemId)) }
            .onFailure { if (it is CancellationException) throw it }
        }
      }
      progress = 1.0
      phase = Phase.FINISHED
      items
    } catch (e: CancellationException) {
      phase = Phase.IDLE
      throw e
    } catch (e: ApiError) {
      fail(e.userMessage)
      emptyList()
    }
  }

  /**
   * 올리기만 하고 아카이브에는 담지 않아요 (타임캡슐 사진). READY가 된 mediaId를 고른 순서대로 돌려줘요 (실패하면 빈 목록)
   */
  suspend fun upload(uris: List<Uri>): List<Long> {
    if (uris.isEmpty() || isRunning) return emptyList()
    reset()
    val ready = prepareAndUpload(uris)
    if (ready.isNotEmpty()) {
      progress = 1.0
      phase = Phase.FINISHED
    }
    return ready
  }

  /** 1. 파일 읽기 → 2. 올릴 주소 → 3. 스토리지 PUT → 4. 끝 알리기 (진행률 0 ~ 0.9) */
  private suspend fun prepareAndUpload(uris: List<Uri>): List<Long> {
    val picked = uris.take(MediaLimit.BATCH)
    total = picked.size
    val workDir = File(context.cacheDir, "archive-upload-${UUID.randomUUID()}").apply { mkdirs() }
    try {
      // 1. 파일 읽기 (진행률 0 ~ 0.2)
      phase = Phase.PREPARING
      val prepared = mutableListOf<PreparedMedia>()
      val problems = mutableListOf<String>()
      picked.forEachIndexed { index, uri ->
        try {
          prepared += withContext(Dispatchers.IO) { MediaPreparer.prepare(context, uri, workDir, index) }
        } catch (e: PrepareException) {
          problems += e.problem.text
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          problems += MediaPrepareProblem.UNREADABLE.text
        }
        progress = 0.2 * (index + 1) / picked.size
      }
      skipped = problems
      if (prepared.isEmpty()) {
        fail(problems.firstOrNull() ?: MediaPrepareProblem.UNREADABLE.text)
        return emptyList()
      }

      // 2. 올릴 주소
      phase = Phase.UPLOADING
      val tickets = Api.client.data(ArchiveApi.mediaUploadUrls(prepared.map { it.file }))
      if (tickets.size != prepared.size) {
        fail(GENERIC_FAILURE)
        return emptyList()
      }

      // 3. 스토리지로 PUT (진행률 0.2 ~ 0.85) — 동시에 3개씩
      val pairs = prepared.zip(tickets)
      uploadTotalBytes = maxOf(1L, pairs.sumOf { it.first.file.sizeBytes })
      sentBytes.clear()
      val gate = Semaphore(3)
      val results = coroutineScope {
        pairs.map { (media, ticket) ->
          async(Dispatchers.IO) {
            gate.withPermit { ticket.mediaId to MediaStorageUploader.put(context, media, ticket) { didSend(it, ticket.mediaId) } }
          }
        }.awaitAll()
      }
      val uploaded = results.filter { it.second }.map { it.first }
      skipped = skipped + results.filterNot { it.second }.map { INTERRUPTED }
      if (uploaded.isEmpty()) {
        fail("사진을 올리지 못했어요. 인터넷 연결을 확인하고 다시 시도해 주세요.")
        return emptyList()
      }

      // 4. 올리기 끝 알리기 — 스토리지에 아직 안 보이는 항목은 빼고 한 번 더 (고른 순서대로)
      phase = Phase.SAVING
      progress = 0.9
      val ready = complete(tickets.map(MediaUploadTicket::mediaId).filter { it in uploaded })
      if (ready.isEmpty()) {
        fail("사진을 올리지 못했어요. 잠시 후 다시 시도해 주세요.")
        return emptyList()
      }
      return ready
    } catch (e: CancellationException) {
      phase = Phase.IDLE
      throw e
    } catch (e: ApiError) {
      fail(e.userMessage)
      return emptyList()
    } finally {
      withContext(Dispatchers.IO) { workDir.deleteRecursively() }
    }
  }

  private suspend fun complete(mediaIds: List<Long>): List<Long> = try {
    val media = Api.client.data(ArchiveApi.completeMedia(mediaIds))
    mediaIds.filter { id -> media.any { it.mediaId == id && it.status == MediaStatus.READY } }
  } catch (e: ApiError.Server) {
    if (e.error.code != ApiErrorCode.MEDIA_UPLOAD_INCOMPLETE) throw e
    val missing = e.error.detailsAs<IncompleteMedia>()?.mediaIds.orEmpty()
    val rest = mediaIds.filterNot { it in missing }
    skipped = skipped + missing.map { INTERRUPTED }
    if (rest.isEmpty() || rest.size == mediaIds.size) emptyList() else complete(rest)
  }

  private fun didSend(sent: Long, mediaId: Long) {
    if (phase != Phase.UPLOADING) return
    sentBytes[mediaId] = sent
    progress = 0.2 + 0.65 * minOf(1.0, sentBytes.values.sum().toDouble() / uploadTotalBytes)
  }

  private fun fail(message: String) {
    failure = message
    phase = Phase.FAILED
  }

  companion object {
    const val GENERIC_FAILURE = "잠시 문제가 생겼어요. 잠시 후 다시 시도해 주세요."
    const val INTERRUPTED = "올리다가 끊긴 파일이 있어요"
  }
}

// 파일 준비

/** 올릴 준비가 된 파일 한 개 — 원본 Uri 그대로거나, 바꾼 JPEG 파일 */
internal class PreparedMedia(val uri: Uri?, val converted: File?, val file: MediaUploadFile) {
  fun open(context: Context): InputStream =
    converted?.inputStream() ?: context.contentResolver.openInputStream(uri!!) ?: throw IOException("읽을 수 없는 파일")
}

internal enum class MediaPrepareProblem(val text: String) {
  UNREADABLE("사진을 불러오지 못했어요. 잠시 뒤 다시 시도해 주세요."),
  UNSUPPORTED("넣을 수 없는 형식의 파일이 있어요."),
  IMAGE_TOO_LARGE("10MB가 넘는 사진은 넣을 수 없어요."),
  VIDEO_TOO_LARGE("200MB가 넘는 영상은 넣을 수 없어요."),
  ;

  fun exception() = PrepareException(this)
}

internal class PrepareException(val problem: MediaPrepareProblem) : Exception(problem.text)

internal object MediaPreparer {
  /** 서버가 받는 형식 */
  private val imageTypes = setOf("image/jpeg", "image/png", "image/heic", "image/webp")
  private val videoTypes = setOf("video/mp4", "video/quicktime")
  private const val MAX_PIXEL = 4032
  private const val JPEG_QUALITY = 85

  fun prepare(context: Context, uri: Uri, dir: File, index: Int): PreparedMedia {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri)?.lowercase() ?: throw MediaPrepareProblem.UNREADABLE.exception()
    var name: String? = null
    var size = -1L
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        name = cursor.getString(0)
        if (!cursor.isNull(1)) size = cursor.getLong(1)
      }
    }
    if (size <= 0) size = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
    return when {
      mime.startsWith("video/") -> prepareVideo(context, uri, mime, name ?: "video-$index.mp4", size)
      mime.startsWith("image/") -> prepareImage(context, uri, mime, name ?: "photo-$index.jpg", size, dir, index)
      else -> throw MediaPrepareProblem.UNSUPPORTED.exception()
    }
  }

  private fun prepareImage(context: Context, uri: Uri, mime: String, name: String, size: Long, dir: File, index: Int): PreparedMedia {
    if (mime in imageTypes && size in 1..MediaLimit.IMAGE_BYTES) {
      val pixels = pixelSize { context.contentResolver.openInputStream(uri) }
      return PreparedMedia(uri, null, MediaUploadFile(name, mime, size, pixels?.first, pixels?.second))
    }
    // 받지 않는 형식이거나 너무 큰 사진 → JPEG (긴 변 4032px까지, 촬영 정보 유지)
    val target = File(dir, "photo-$index-converted.jpg")
    if (!ImageTranscoder.jpeg(context, uri, target, MAX_PIXEL, JPEG_QUALITY)) throw MediaPrepareProblem.UNSUPPORTED.exception()
    if (target.length() > MediaLimit.IMAGE_BYTES) throw MediaPrepareProblem.IMAGE_TOO_LARGE.exception()
    val pixels = pixelSize { target.inputStream() }
    return PreparedMedia(null, target, MediaUploadFile(target.name, "image/jpeg", target.length(), pixels?.first, pixels?.second))
  }

  /** 영상 — 가로 · 세로 · 길이는 앱이 읽어서 보내야 해요 (ADR-052) */
  private fun prepareVideo(context: Context, uri: Uri, mime: String, name: String, size: Long): PreparedMedia {
    if (mime !in videoTypes) throw MediaPrepareProblem.UNSUPPORTED.exception()
    if (size <= 0) throw MediaPrepareProblem.UNREADABLE.exception()
    if (size > MediaLimit.VIDEO_BYTES) throw MediaPrepareProblem.VIDEO_TOO_LARGE.exception()
    val retriever = MediaMetadataRetriever()
    try {
      retriever.setDataSource(context, uri)
      fun read(key: Int) = retriever.extractMetadata(key)?.toIntOrNull() ?: 0
      val rawWidth = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
      val rawHeight = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
      // 세로로 찍은 영상은 90 · 270도 돌아가 있어요 — 화면에 보이는 방향 기준
      val rotated = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0
      val width = if (rotated) rawHeight else rawWidth
      val height = if (rotated) rawWidth else rawHeight
      val ms = read(MediaMetadataRetriever.METADATA_KEY_DURATION)
      if (width <= 0 || height <= 0 || ms <= 0) throw MediaPrepareProblem.UNREADABLE.exception()
      return PreparedMedia(uri, null, MediaUploadFile(name, mime, size, width, height, ms))
    } catch (e: PrepareException) {
      throw e
    } catch (e: Exception) {
      throw MediaPrepareProblem.UNREADABLE.exception()
    } finally {
      retriever.release()
    }
  }

  /**
   * 화면에 보이는 방향 기준 가로 · 세로 픽셀.
   * 서버는 JPEG · PNG만 크기를 읽고(HEIC · WEBP는 못 읽음) 못 읽으면 앱이 보낸 값을 그대로 둬요
   */
  fun pixelSize(open: () -> InputStream?): Pair<Int, Int>? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    return if (ImageTranscoder.isQuarterTurn(ImageTranscoder.orientation(open))) {
      bounds.outHeight to bounds.outWidth
    } else {
      bounds.outWidth to bounds.outHeight
    }
  }
}

/** 서버가 받지 않는 사진을 JPEG으로 — 방향은 픽셀에 반영하고 촬영 시각 · 위치 EXIF를 옮겨 담아요 */
internal object ImageTranscoder {
  /** 옮겨 담는 EXIF (촬영 시각 · 위치 · 기기) */
  private val keptTags = listOf(
    ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_DATETIME,
    ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
    ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE,
    ExifInterface.TAG_GPS_LONGITUDE_REF, ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
    ExifInterface.TAG_GPS_DATESTAMP, ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL,
  )

  fun orientation(open: () -> InputStream?): Int = runCatching {
    open()?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
  }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

  /** EXIF 방향 5 ~ 8은 90도 돌아간 사진 */
  fun isQuarterTurn(orientation: Int) = orientation in 5..8

  fun jpeg(context: Context, source: Uri, target: File, maxPixel: Int, quality: Int): Boolean {
    val resolver = context.contentResolver
    val open = { resolver.openInputStream(source) }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    // 크기만 읽을 땐 decodeStream이 늘 null을 돌려줘요 — 결과 대신 bounds를 봐요
    (open() ?: return false).use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

    // 메모리를 아끼려고 2의 거듭제곱으로 먼저 줄여 읽고, 정확한 크기는 아래에서 맞춰요
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPixel) sample *= 2
    val decoded = open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
      ?: return false

    val orientation = orientation(open)
    val matrix = Matrix()
    when (orientation) {
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
      ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
      ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(-90f); matrix.postScale(-1f, 1f) }
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
    }
    val longest = maxOf(decoded.width, decoded.height)
    if (longest > maxPixel) {
      val scale = maxPixel.toFloat() / longest
      matrix.postScale(scale, scale)
    }
    val image = if (matrix.isIdentity) decoded else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    val written = target.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, quality, it) }
    if (image !== decoded) image.recycle()
    decoded.recycle()
    if (!written) return false

    // 촬영 정보 옮겨 담기 — 실패해도 사진은 올려요
    runCatching {
      val original = open()?.use { stream -> ExifInterface(stream).let { exif -> keptTags.associateWith { exif.getAttribute(it) } } }
      val copy = ExifInterface(target.absolutePath)
      original?.forEach { (tag, value) -> if (value != null) copy.setAttribute(tag, value) }
      copy.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
      copy.saveAttributes()
    }
    return true
  }
}

/** 서명된 주소로 파일을 직접 올려요. 우리 서버가 아니라서 토큰을 붙이지 않아요 */
internal object MediaStorageUploader {
  private val client = OkHttpClient.Builder()
    .connectTimeout(30, TimeUnit.SECONDS)
    .writeTimeout(300, TimeUnit.SECONDS)
    .readTimeout(60, TimeUnit.SECONDS)
    .build()

  /** 성공하면 true. 네트워크가 끊기면 한 번 더 시도 */
  suspend fun put(context: Context, media: PreparedMedia, ticket: MediaUploadTicket, onProgress: (Long) -> Unit): Boolean {
    repeat(2) { attempt ->
      try {
        val body = object : RequestBody() {
          // 서명에 들어 있는 값 — 다르면 403 SignatureDoesNotMatch
          override fun contentType() = media.file.contentType.toMediaType()
          override fun contentLength() = media.file.sizeBytes
          override fun writeTo(sink: BufferedSink) {
            media.open(context).source().use { source ->
              var sent = 0L
              while (true) {
                val read = source.read(sink.buffer, 64 * 1024)
                if (read == -1L) break
                sink.flush()
                sent += read
                onProgress(sent)
              }
            }
          }
        }
        val request = Request.Builder().url(ticket.uploadUrl).put(body).build()
        // OkHttp가 Content-Type에 charset을 붙이지 않게 RequestBody.contentType 그대로 보내요
        client.newCall(request).await().use { return it.isSuccessful }
      } catch (e: CancellationException) {
        throw e
      } catch (e: IOException) {
        if (attempt == 1) return false
      } catch (e: Exception) {
        return false
      }
    }
    return false
  }
}
