package com.ysj.evergarden.app

import com.ysj.evergarden.capsule.CapsuleUnlockWatcher
import com.ysj.evergarden.auth.AccountNotice
import com.ysj.evergarden.auth.AuthResult
import com.ysj.evergarden.auth.AuthService
import com.ysj.evergarden.auth.MyProfile
import com.ysj.evergarden.auth.SocialProvider
import com.ysj.evergarden.auth.UserApi
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ServerError
import com.ysj.evergarden.network.auth.AuthEvent
import com.ysj.evergarden.notification.UnreadNotifications
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 앱 전체의 로그인 상태. 첫 화면을 무엇으로 보여줄지 정해요 (iOS `AppSession.swift`).
 *
 * ```
 * Launching → 저장된 토큰 없음               → SignedOut : 로그인 화면
 *           → 토큰 있음 → GET /users/me     → SignedIn  : 탭 화면 (온보딩 전이면 온보딩부터)
 *
 * SignedIn  → 세션 만료(AuthEvent.SessionExpired)        → Notice(SessionExpired)
 *           → 차단 · 탈퇴됨(AuthEvent.AccountRestricted) → Notice(Blocked / Restorable / RestoreExpired)
 * SignedOut → 로그인 시도가 차단 · 탈퇴로 막힘             → Notice(...)
 * ```
 */
object AppSession {
  sealed interface Phase {
    /** 저장된 로그인을 확인하는 중 (아주 짧음) */
    data object Launching : Phase
    /** 로그인 화면 */
    data object SignedOut : Phase
    /** 계정 안내 화면 (차단 · 탈퇴 복구 · 세션 만료) */
    data class Notice(val notice: AccountNotice) : Phase
    /** 로그인됨. [needsOnboarding]이면 초기 설정 화면부터 */
    data class SignedIn(val needsOnboarding: Boolean) : Phase
  }

  private val _phase = MutableStateFlow<Phase>(Phase.Launching)
  val phase: StateFlow<Phase> = _phase.asStateFlow()

  private val _profile = MutableStateFlow<MyProfile?>(null)
  /** 내 프로필. 앱 시작 · 온보딩 완료 때 채워져요 (오프라인으로 시작하면 null일 수 있음) */
  val profile: StateFlow<MyProfile?> = _profile.asStateFlow()

  /** 앱 시작 시 한 번 ([com.ysj.evergarden.EverGardenApp]) — 쓰는 도중 생기는 인증 사건을 듣기 시작해요 */
  fun start(scope: CoroutineScope) {
    scope.launch {
      Api.auth.events.collect { event ->
        when (event) {
          AuthEvent.SessionExpired -> handleSessionExpired()
          is AuthEvent.AccountRestricted -> handleAccountRestricted(event.error)
        }
      }
    }
  }

  /**
   * 첫 화면 정하기. 화면이 처음 뜰 때 불러요
   * @param debugScreen 디버그 빌드에서 첫 화면을 바로 띄우는 이름 (`adb shell am start ... --es egDebugScreen login`)
   */
  suspend fun bootstrap(debugScreen: String? = null) {
    if (_phase.value != Phase.Launching) return

    debugPhase(debugScreen)?.let {
      _phase.value = it
      return
    }

    if (!AuthService.isSignedIn()) {
      _phase.value = Phase.SignedOut
      return
    }

    try {
      val profile = Api.client.data(UserApi.myProfile())
      _profile.value = profile
      _phase.value = Phase.SignedIn(needsOnboarding = !profile.onboardingCompleted)
    } catch (error: CancellationException) {
      throw error
    } catch (error: ApiError) {
      when (error.kind) {
        // 토큰이 만료 · 폐기됨 (재발급도 실패) → 로그인 화면
        ApiError.Kind.UNAUTHORIZED -> _phase.value = Phase.SignedOut
        // 차단 · 탈퇴면 AccountRestricted 사건이 계정 안내로 보냄. 그 밖의 403은 로그인 화면
        ApiError.Kind.FORBIDDEN -> if (_phase.value == Phase.Launching) _phase.value = Phase.SignedOut
        // 오프라인 등으로 확인 못 함 → 일단 탭 화면으로 (각 화면이 오류를 보여줌)
        else -> _phase.value = Phase.SignedIn(needsOnboarding = false)
      }
    }
  }

  /** 로그인(또는 계정 복구)에 성공했을 때 */
  fun didSignIn(result: AuthResult) {
    _phase.value = Phase.SignedIn(needsOnboarding = !result.onboardingCompleted)
  }

  /** 로그인 시도가 차단 · 탈퇴로 막혔을 때 */
  fun showNotice(notice: AccountNotice) {
    _phase.value = Phase.Notice(notice)
  }

  /** 계정 안내에서 '로그인 화면으로' */
  fun showLogin() {
    _phase.value = Phase.SignedOut
  }

  /** 온보딩(완료 또는 건너뛰기)을 마쳤을 때 */
  fun didFinishOnboarding(profile: MyProfile) {
    _profile.value = profile
    _phase.value = Phase.SignedIn(needsOnboarding = false)
  }

  /** 마이페이지에서 받은 최신 프로필 (프로필 수정 · 마이 메뉴 새로 받기) */
  fun didUpdateProfile(profile: MyProfile) {
    _profile.value = profile
  }

  /** 마지막으로 로그인한 소셜 계정 ("카카오 계정으로 로그인"). 모르면 null */
  val signInLabel: String? get() = AuthService.lastProvider?.let { "${it.displayName} 계정으로 로그인" }

  /** 마이페이지의 로그아웃 */
  suspend fun signOut() {
    AuthService.signOut()
    _profile.value = null
    UnreadNotifications.clear()
    CapsuleUnlockWatcher.clear()
    _phase.value = Phase.SignedOut
  }

  /** 마이페이지의 회원 탈퇴. 실패하면 오류를 던지고 로그인은 그대로예요 */
  suspend fun withdraw() {
    AuthService.withdraw()
    _profile.value = null
    UnreadNotifications.clear()
    CapsuleUnlockWatcher.clear()
    _phase.value = Phase.SignedOut
  }

  // 사건 처리

  private fun handleSessionExpired() {
    if (_phase.value !is Phase.SignedIn) return
    _profile.value = null
    UnreadNotifications.clear()
    CapsuleUnlockWatcher.clear()
    _phase.value = Phase.Notice(AccountNotice.SessionExpired)
  }

  private fun handleAccountRestricted(error: ServerError) {
    _profile.value = null
    UnreadNotifications.clear()
    CapsuleUnlockWatcher.clear()
    // 쓰는 도중 탈퇴 상태가 됐다면 마지막으로 로그인한 제공자로 복구를 권해요
    val provider = AuthService.lastProvider ?: SocialProvider.KAKAO
    _phase.value = AccountNotice.from(error, provider)?.let { Phase.Notice(it) } ?: Phase.SignedOut
  }

  /** 개발용: 서버 없이 화면 확인 (iOS `-EGDebugScreen`과 같은 이름) */
  private fun debugPhase(name: String?): Phase? = if (!com.ysj.evergarden.BuildConfig.DEBUG) null else when (name) {
    "login" -> Phase.SignedOut
    "onboarding" -> Phase.SignedIn(needsOnboarding = true)
    "main" -> Phase.SignedIn(needsOnboarding = false)
    "notice-restore" -> Phase.Notice(AccountNotice.Restorable(Instant.now().plus(Duration.ofDays(19)), SocialProvider.KAKAO))
    "notice-expired" -> Phase.Notice(AccountNotice.RestoreExpired)
    "notice-blocked" -> Phase.Notice(AccountNotice.Blocked("스팸·광고 반복 게시", Instant.now().minus(Duration.ofDays(1))))
    "notice-session" -> Phase.Notice(AccountNotice.SessionExpired)
    else -> null
  }
}
