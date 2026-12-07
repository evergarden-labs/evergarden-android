package com.ysj.evergarden.network.auth

import com.ysj.evergarden.network.ApiClient
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.network.ApiRequest
import com.ysj.evergarden.network.HttpMethod
import com.ysj.evergarden.network.RequestAuthenticator
import com.ysj.evergarden.network.ServerError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** 화면이 알아야 하는 인증 사건 */
sealed interface AuthEvent {
  /** 다시 로그인해야 함 (리프레시 토큰 만료 · 폐기, 토큰 변조 등) → '계정 안내 · 세션 만료' 화면 */
  data object SessionExpired : AuthEvent

  /** 쓰는 도중 계정이 차단 · 탈퇴됨 → 계정 안내 화면 */
  data class AccountRestricted(val error: ServerError) : AuthEvent
}

/**
 * 로그인 토큰을 들고 있고, 만료되면 재발급해요 (AUTH-05, ADR-055, iOS `AuthSession.swift`).
 *
 * ⚠️ 재발급은 동시에 한 번만:
 * 서버는 재발급할 때 리프레시 토큰을 새로 주고 이전 것은 **즉시 폐기**해요(rotation).
 * 요청 여러 개가 동시에 401을 받고 각자 재발급하면, 두 번째부터는 폐기된 토큰을 내밀어
 * REFRESH_TOKEN_EXPIRED → 멀쩡한 사용자가 로그아웃돼요.
 * 그래서 진행 중인 재발급이 있으면 새로 보내지 않고 그 결과를 같이 기다려요.
 */
class AuthSession(
  private val store: TokenStore,
  /** 재발급 요청 전용 (토큰 자동 처리 없는 클라이언트로 보내야 재발급이 재발급을 부르지 않아요) */
  private val refresh: suspend (refreshToken: String) -> TokenPair,
) : RequestAuthenticator {

  constructor(store: TokenStore, refreshClient: ApiClient) : this(
    store,
    { refreshToken -> refreshClient.data(AuthRequests.refreshToken(refreshToken)) },
  )

  private val mutex = Mutex()
  private var tokens: TokenPair? = null
  private var loaded = false
  /** 진행 중인 재발급. 있으면 다른 요청들은 이걸 같이 기다려요 */
  private var refreshing: Deferred<TokenPair>? = null
  /** 재발급은 화면(요청한 코루틴)이 사라져도 끝까지 마쳐야 다른 요청들이 결과를 받아요 */
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _events = MutableSharedFlow<AuthEvent>(extraBufferCapacity = 4)
  val events: SharedFlow<AuthEvent> = _events.asSharedFlow()

  // 로그인 상태

  /** 저장된 토큰이 있으면 로그인된 것으로 봐요 (앱 시작 시 확인용). 만료됐으면 첫 요청에서 조용히 재발급돼요. */
  suspend fun isSignedIn(): Boolean = mutex.withLock { current() != null }

  /** 로그인 · 복구 · 재발급으로 새 토큰을 받았을 때 */
  suspend fun update(newTokens: TokenPair) = mutex.withLock { save(newTokens) }

  /** 로그아웃 · 탈퇴. 기기에 남은 토큰을 지워요 (서버 호출은 부르는 쪽에서) */
  suspend fun signOut() = mutex.withLock { clearLocked() }

  // RequestAuthenticator

  override suspend fun accessToken(): String? = mutex.withLock { current()?.accessToken }

  override suspend fun refreshAccessToken(rejected: String?): String {
    val task = mutex.withLock {
      val current = current()
      // 1) 그사이 다른 요청이 이미 재발급을 끝냄 → 새 토큰을 그대로 씀
      if (current != null && current.accessToken != rejected) return current.accessToken
      // 2) 재발급이 진행 중 → 같이 기다림 / 3) 내가 재발급을 시작
      refreshing ?: run {
        val refreshToken = current?.refreshToken
        if (refreshToken == null) {
          expireLocked()
          throw ApiError.Server(401, ServerError(ApiErrorCode.UNAUTHENTICATED, "다시 로그인해 주세요."))
        }
        scope.async { refresh(refreshToken) }.also { refreshing = it }
      }
    }

    return try {
      val newTokens = task.await()
      mutex.withLock {
        if (refreshing === task) {
          refreshing = null
          save(newTokens)
        }
      }
      newTokens.accessToken
    } catch (error: ApiError) {
      mutex.withLock {
        if (refreshing === task) refreshing = null
        // 리프레시 토큰이 만료 · 폐기 · 변조됨 → 다시 로그인. (네트워크 오류는 토큰을 지우지 않음)
        if (error is ApiError.Server && error.status == 401) expireLocked()
      }
      throw error
    }
  }

  override suspend fun sessionDidExpire() = mutex.withLock { expireLocked() }

  override suspend fun accountDidBecomeRestricted(error: ServerError) = mutex.withLock {
    // 차단 · 탈퇴된 계정의 토큰은 더 쓸 수 없으니 지움. 여러 요청이 동시에 403을 받아도 알림은 한 번만
    val wasSignedIn = current() != null
    clearLocked()
    if (wasSignedIn) _events.tryEmit(AuthEvent.AccountRestricted(error))
  }

  // 내부 (mutex 안에서만 불러요)

  private fun current(): TokenPair? {
    if (!loaded) {
      tokens = store.load()
      loaded = true
    }
    return tokens
  }

  private fun save(newTokens: TokenPair) {
    tokens = newTokens
    loaded = true
    store.save(newTokens)
  }

  private fun clearLocked() {
    refreshing?.cancel()
    refreshing = null
    tokens = null
    loaded = true
    store.clear()
  }

  private fun expireLocked() {
    val wasSignedIn = current() != null
    clearLocked()
    // 이미 로그아웃 상태였으면 알림을 또 보내지 않음 (동시에 여러 요청이 실패해도 한 번만)
    if (wasSignedIn) _events.tryEmit(AuthEvent.SessionExpired)
  }
}

/** POST /auth/token/refresh 본문 */
@Serializable
data class RefreshTokenBody(val refreshToken: String)

object AuthRequests {
  /** 액세스 토큰 재발급 (AUTH-05). 리프레시 토큰도 함께 새로 받아요 */
  fun refreshToken(refreshToken: String) = ApiRequest.of<TokenPair>(
    HttpMethod.POST,
    "/auth/token/refresh",
    body = ApiRequest.body(RefreshTokenBody(refreshToken)),
    requiresAuth = false,
  )
}
