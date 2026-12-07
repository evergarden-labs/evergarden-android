package com.ysj.evergarden.media

import com.ysj.evergarden.network.ApiRequest
import com.ysj.evergarden.network.HttpMethod
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/*
 * 미디어 올리기 (evergardenapi.yaml 미디어 태그 · MEDIA-01, iOS `ArchiveAPI.swift` · `ArchiveModels.swift`)
 * 1) 올릴 주소 받기 → 2) 스토리지(S3)에 PUT → 3) 끝 알리기 → READY
 * 지금은 프로필 사진만 써요. 아카이브 단계에서 영상 · 여러 장 올리기를 붙여요.
 */

@Serializable
data class MediaUploadFile(
  val fileName: String,
  /** image/jpeg · image/png · image/heic · image/webp · video/mp4 · video/quicktime */
  val contentType: String,
  val sizeBytes: Long,
  /** 영상이면 width · height · durationMs 필수 (ADR-052). 사진은 서버가 EXIF에서 읽어요 */
  val width: Int? = null,
  val height: Int? = null,
  val durationMs: Long? = null,
)

@Serializable
data class MediaUploadUrlsBody(val files: List<MediaUploadFile>)

/** 보낸 순서 그대로 돌아와요. [uploadUrl]에 파일을 PUT (이 API가 아니라 스토리지로 직접) */
@Serializable
data class MediaUploadTicket(val mediaId: Long, val uploadUrl: String)

@Serializable
data class MediaCompleteBody(val mediaIds: List<Long>)

/** 올리기 끝 알리기 응답. 지금 필요한 것만 — 나머지 필드는 아카이브 단계에서 */
@Serializable
data class Media(
  val mediaId: Long,
  /** PENDING 주소만 받음 · READY 올리기 끝 (ADR-023) */
  val status: String,
  val url: String? = null,
  val thumbnailUrl: String? = null,
) {
  val isReady: Boolean get() = status == "READY"
}

/** 미디어 제한 (서버 검증과 같음) */
object MediaLimit {
  const val IMAGE_BYTES: Long = 10L * 1024 * 1024
}

object MediaApi {
  /**
   * 올릴 주소 받기. 1 ~ 20개, 보낸 순서대로 돌아와요
   * 400 INVALID_MEDIA_FORMAT · MEDIA_TOO_LARGE(사진 10MB · 영상 200MB)
   */
  fun uploadUrls(files: List<MediaUploadFile>) = ApiRequest.of<List<MediaUploadTicket>>(
    HttpMethod.POST,
    "/media/upload-urls",
    body = ApiRequest.body(MediaUploadUrlsBody(files)),
  )

  /** 올리기 끝 알리기 → READY. 400 MEDIA_UPLOAD_INCOMPLETE · 403 NOT_RESOURCE_OWNER */
  fun complete(mediaIds: List<Long>) = ApiRequest.of<List<Media>>(
    HttpMethod.POST,
    "/media/complete",
    body = ApiRequest.body(MediaCompleteBody(mediaIds)),
  )
}

/** 서명된 주소로 파일을 직접 올려요. 우리 서버가 아니라서 토큰을 붙이지 않아요 (iOS `MediaStorageUploader`) */
object MediaStorage {
  private val http = OkHttpClient.Builder()
    .callTimeout(300, TimeUnit.SECONDS)
    .build()

  /** 성공하면 true. 네트워크가 끊기면 한 번 더 시도해요 */
  suspend fun put(bytes: ByteArray, contentType: String, url: String): Boolean = withContext(Dispatchers.IO) {
    // Content-Type은 서명에 들어 있는 값 — 다르면 403 SignatureDoesNotMatch
    val request = Request.Builder()
      .url(url)
      .put(bytes.toRequestBody(contentType.toMediaType()))
      .build()
    repeat(2) { attempt ->
      try {
        http.newCall(request).execute().use { return@withContext it.isSuccessful }
      } catch (error: CancellationException) {
        throw error
      } catch (error: IOException) {
        if (attempt == 1) return@withContext false
      }
    }
    false
  }
}
