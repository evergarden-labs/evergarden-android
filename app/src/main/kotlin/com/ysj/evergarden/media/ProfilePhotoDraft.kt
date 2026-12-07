package com.ysj.evergarden.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 새로 고른 프로필 사진 (ADR-068, iOS `ProfilePhotoDraft.swift`) — 온보딩(ONB-01) · 프로필 수정(MY-02)이 같이 써요
 * - 고르면 JPEG로 맞추고(긴 변 2048px) 미리보기를 만들어요. 올리기는 저장할 때
 *   (다시 저장하면서 EXIF의 위치 정보도 빠져요 — 프로필 사진엔 필요 없어요)
 * - 올리기: 올릴 주소 받기 → 스토리지에 PUT → 끝 알리기 → mediaId
 *   한 번 올린 사진은 기억해 두고, 저장이 실패해 다시 눌러도 또 올리지 않아요
 */
@Stable
class ProfilePhotoDraft(context: Context) {
  private val resolver = context.applicationContext.contentResolver

  /** 새로 고른 사진 (미리보기) */
  var preview by mutableStateOf<ImageBitmap?>(null)
    private set
  var isLoading by mutableStateOf(false)
    private set

  private var jpeg: ByteArray? = null
  /** 이미 올린 사진의 mediaId (다시 저장할 때 또 올리지 않게) */
  private var uploadedMediaId: Long? = null

  class Failure(override val message: String) : Exception(message)

  /** 사진을 골랐는지 */
  val hasPhoto: Boolean get() = preview != null

  /** 사진 고르기 결과를 받아 형식 · 크기를 맞추고 미리보기를 만들어요. 못 쓰는 사진이면 안내 문구를 던져요 */
  suspend fun pick(uri: Uri) {
    isLoading = true
    try {
      val (bitmap, bytes) = withContext(Dispatchers.Default) {
        val bitmap = decode(uri) ?: throw Failure(UNREADABLE)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        bitmap to out.toByteArray()
      }
      if (bytes.size > MediaLimit.IMAGE_BYTES) throw Failure("사진이 너무 커요. 10MB 이하의 사진을 골라 주세요.")
      jpeg = bytes
      preview = bitmap.asImageBitmap()
      uploadedMediaId = null
    } catch (error: CancellationException) {
      throw error
    } catch (error: Failure) {
      throw error
    } catch (error: Exception) {
      throw Failure(UNREADABLE)
    } finally {
      isLoading = false
    }
  }

  /** 서버가 올린 사진을 못 쓴다고 했을 때 — 다음엔 새로 올려요 */
  fun forgetUpload() {
    uploadedMediaId = null
  }

  /**
   * 고른 사진을 올리고 mediaId를 돌려줘요. 고른 게 없으면 null
   * API 오류는 [ApiError]로, 스토리지 · 완료 확인 실패는 [Failure]로 던져요
   */
  suspend fun upload(): Long? {
    val bytes = jpeg ?: return null
    uploadedMediaId?.let { return it }
    val file = MediaUploadFile("profile.jpg", CONTENT_TYPE, bytes.size.toLong())
    val ticket = Api.client.data(MediaApi.uploadUrls(listOf(file))).firstOrNull()
      ?: throw ApiError.InvalidResponse(200)
    if (!MediaStorage.put(bytes, CONTENT_TYPE, ticket.uploadUrl)) {
      throw Failure("사진을 올리지 못했어요. 인터넷 연결을 확인하고 다시 시도해 주세요.")
    }
    val done = Api.client.data(MediaApi.complete(listOf(ticket.mediaId)))
    if (done.none { it.mediaId == ticket.mediaId && it.isReady }) {
      throw Failure("사진을 올리지 못했어요. 잠시 후 다시 시도해 주세요.")
    }
    uploadedMediaId = ticket.mediaId
    return ticket.mediaId
  }

  /** 긴 변을 [MAX_PIXELS] 이하로 줄여서 읽어요. 안드로이드 9 이상은 사진의 회전 정보도 반영돼요 */
  private fun decode(uri: Uri): Bitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val source = ImageDecoder.createSource(resolver, uri)
      return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val longest = max(info.size.width, info.size.height)
        if (longest > MAX_PIXELS) {
          val scale = MAX_PIXELS.toFloat() / longest
          decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
        }
        // 하드웨어 비트맵은 JPEG로 다시 저장할 수 없어요
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
      }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_PIXELS) sample *= 2
    return resolver.openInputStream(uri)?.use {
      BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    }
  }

  private companion object {
    const val CONTENT_TYPE = "image/jpeg"
    const val MAX_PIXELS = 2048
    const val JPEG_QUALITY = 85
    const val UNREADABLE = "이 사진은 쓸 수 없어요. 다른 사진을 골라 주세요."
  }
}
