package com.ysj.evergarden.network

import android.util.Log
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** 요청에 토큰을 붙이고, 만료되면 재발급하는 쪽 (구현: [com.ysj.evergarden.network.auth.AuthSession]) */
interface RequestAuthenticator {
  /** 지금 가진 액세스 토큰. 로그인 전이면 null */
  suspend fun accessToken(): String?

  /**
   * `rejected` 토큰이 만료됐다고 거절당함 → 새 액세스 토큰을 받아 돌려줘요.
   * 여러 요청이 동시에 불러도 재발급은 한 번만 나가야 해요.
   */
  suspend fun refreshAccessToken(rejected: String?): String

  /** 다시 로그인해야 하는 상태가 됨 */
  suspend fun sessionDidExpire()

  /** 쓰는 도중 계정이 차단 · 탈퇴 상태가 됨 (403 USER_BLOCKED · USER_WITHDRAWN) */
  suspend fun accountDidBecomeRestricted(error: ServerError)
}

/**
 * 서버에 요청을 보내고 응답을 봉투 타입으로 바꿔요 (iOS `APIClient.swift`). 실패하면 항상 [ApiError]를 던져요.
 *
 * 인증 (AUTH-05):
 * - `requiresAuth` 요청에는 [RequestAuthenticator]가 준 액세스 토큰을 붙여요.
 * - 401 TOKEN_EXPIRED → 화면 없이 조용히 재발급하고 원래 요청을 한 번 더 보내요.
 * - 그 밖의 401 → 세션 만료로 알리고 오류를 그대로 던져요.
 * - 403 USER_BLOCKED · USER_WITHDRAWN → 계정 제한으로 알리고 오류를 그대로 던져요.
 */
class ApiClient(
  baseUrl: String,
  private val authenticator: RequestAuthenticator? = null,
  httpClient: OkHttpClient? = null,
  /** 요청 로그 (디버그 빌드만) */
  private val log: ((String) -> Unit)? = null,
) {
  private val baseUrl: HttpUrl = baseUrl.toHttpUrl()
  private val http: OkHttpClient = httpClient ?: OkHttpClient.Builder()
    .callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .build()

  // 보내기

  /** 봉투 전체(`data` + `meta`)를 돌려줘요. */
  suspend fun <P, M> send(request: ApiRequest<P, M>): ApiEnvelope<P, M> {
    val base = buildRequest(request)
    val auth = authenticator
    if (!request.requiresAuth || auth == null) return sendOnce(base, request)

    val usedToken = auth.accessToken()
    try {
      return sendOnce(base.withBearer(usedToken), request)
    } catch (error: ApiError.Server) {
      // 차단 · 탈퇴된 계정 → 계정 안내 화면으로
      if (error.status == 403 &&
        (error.error.code == ApiErrorCode.USER_BLOCKED || error.error.code == ApiErrorCode.USER_WITHDRAWN)
      ) {
        auth.accountDidBecomeRestricted(error.error)
        throw error
      }
      if (error.status != 401) throw error

      // 만료가 아닌 401은 재발급해도 소용없음 → 다시 로그인
      if (error.error.code != ApiErrorCode.TOKEN_EXPIRED) {
        auth.sessionDidExpire()
        throw error
      }

      // 조용히 재발급하고 한 번만 다시 보냄. 재발급 실패 시 AuthSession이 세션 만료를 알림
      val newToken = auth.refreshAccessToken(rejected = usedToken)
      try {
        return sendOnce(base.withBearer(newToken), request)
      } catch (retryError: ApiError.Server) {
        if (retryError.status == 401) auth.sessionDidExpire()
        throw retryError
      }
    }
  }

  /** `data`만 */
  suspend fun <P, M> data(request: ApiRequest<P, M>): P = send(request).data

  /** 본문이 없는 요청 (`data: null`) */
  suspend fun <M> execute(request: ApiRequest<EmptyMeta?, M>) {
    send(request)
  }

  /** 번호 방식 목록 */
  suspend fun <T> page(request: ApiRequest<List<T>, PageMeta>): Page<T> {
    val envelope = send(request)
    val meta = envelope.meta ?: throw ApiError.Decoding("목록 응답에 meta(PageMeta)가 없어요: ${request.path}")
    return Page(envelope.data, meta)
  }

  /** 커서 방식 목록 */
  suspend fun <T> cursorPage(request: ApiRequest<List<T>, CursorMeta>): CursorPage<T> {
    val envelope = send(request)
    val meta = envelope.meta ?: throw ApiError.Decoding("목록 응답에 meta(CursorMeta)가 없어요: ${request.path}")
    return CursorPage(envelope.data, meta)
  }

  // 내부

  private fun <P, M> buildRequest(request: ApiRequest<P, M>): Request {
    val url = baseUrl.newBuilder().apply {
      request.path.trim('/').split('/').filter { it.isNotEmpty() }.forEach { addPathSegment(it) }
      // OkHttp는 쿼리 값의 '+'도 %2B로 바꿔 보내요 — 서버가 '+'를 공백으로 읽는 문제가 없어요
      request.query.forEach { (name, value) -> addQueryParameter(name, value) }
    }.build()

    val body: RequestBody? = request.body?.let { ApiJson.encodeToString(JsonElement.serializer(), it).toRequestBody(JSON) }
    return Request.Builder()
      .url(url)
      .header("Accept", "application/json")
      .method(request.method.name, body ?: if (request.method.needsBody) EMPTY_JSON_BODY else null)
      .build()
  }

  private suspend fun <P, M> sendOnce(httpRequest: Request, request: ApiRequest<P, M>): ApiEnvelope<P, M> {
    val started = System.nanoTime()
    val response = try {
      http.newCall(httpRequest).await()
    } catch (error: IOException) {
      log?.invoke("🥀 [API] ${httpRequest.method} ${httpRequest.url.encodedPath} → ${error.message}")
      throw ApiError.Network(error)
    }
    // 본문 읽기 · 해석은 백그라운드에서 — 응답이 크면 메인 스레드에서 소켓을 읽다 앱이 죽어요 (NetworkOnMainThreadException)
    return withContext(Dispatchers.IO) {
      response.use {
        val text = try {
          it.body?.string().orEmpty()
        } catch (error: IOException) {
          log?.invoke("🥀 [API] ${httpRequest.method} ${httpRequest.url.encodedPath} → 본문 읽기 실패 ${error.message}")
          throw ApiError.Network(error)
        }
        log?.invoke("🌱 [API] ${httpRequest.method} ${httpRequest.url.encodedPath} → ${it.code} (${(System.nanoTime() - started) / 1_000_000}ms)")
        decode(it.code, text, request)
      }
    }
  }

  /** 상태 코드에 따라 성공 봉투 또는 오류 봉투로 해석해요. */
  private fun <P, M> decode(status: Int, text: String, request: ApiRequest<P, M>): ApiEnvelope<P, M> {
    if (status !in 200..299) {
      val envelope = runCatching { ApiJson.decodeFromString(ServerErrorEnvelope.serializer(), text) }.getOrNull()
        ?: throw ApiError.InvalidResponse(status)
      throw ApiError.Server(status, envelope.error)
    }
    return try {
      val root: JsonObject = ApiJson.parseToJsonElement(text).jsonObject
      val data = ApiJson.decodeFromJsonElement(request.payloadSerializer, root["data"] ?: JsonNull)
      val metaJson = root["meta"]
      val meta = if (metaJson == null || metaJson is JsonNull) null else ApiJson.decodeFromJsonElement(request.metaSerializer, metaJson)
      ApiEnvelope(data, meta)
    } catch (error: IllegalArgumentException) {
      // kotlinx.serialization의 SerializationException도 여기 들어와요
      log?.invoke("🥀 [API] 응답 해석 실패 ${request.path}: ${error.message}")
      throw ApiError.Decoding(error.message ?: error.toString())
    }
  }

  companion object {
    /** 요청 한 번의 제한 시간(초) — iOS와 같음 */
    const val TIMEOUT_SECONDS = 20L
    private val JSON = "application/json".toMediaType()
    private val EMPTY_JSON_BODY = "".toRequestBody(JSON)

    /** 디버그 빌드에서 쓰는 로그 */
    val debugLog: (String) -> Unit = { Log.d("EverGarden", it) }
  }
}

private val HttpMethod.needsBody: Boolean get() = this == HttpMethod.POST || this == HttpMethod.PUT || this == HttpMethod.PATCH

private fun Request.withBearer(token: String?): Request =
  if (token == null) newBuilder().removeHeader("Authorization").build()
  else newBuilder().header("Authorization", "Bearer $token").build()

/** OkHttp 호출을 코루틴으로. 화면을 떠나 코루틴이 취소되면 요청도 끊어요. */
internal suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
  continuation.invokeOnCancellation { runCatching { cancel() } }
  enqueue(object : Callback {
    override fun onResponse(call: Call, response: Response) {
      continuation.resume(response) { _, value, _ -> value.close() }
    }

    override fun onFailure(call: Call, e: IOException) {
      if (!continuation.isCancelled) continuation.resumeWithException(e)
    }
  })
}
