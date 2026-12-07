package com.ysj.evergarden.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.activity.ComponentActivity
import com.ysj.evergarden.auth.social.GoogleLogin
import com.ysj.evergarden.auth.social.KakaoLogin
import com.ysj.evergarden.auth.social.NaverLogin
import com.ysj.evergarden.network.Api
import kotlinx.coroutines.CancellationException

/**
 * 로그인 · 복구 · 로그아웃 흐름을 한곳에 모았어요 (iOS `AuthService.swift`). 화면은 이 함수들만 불러요.
 *
 * 로그인: 소셜 SDK 토큰 → POST /auth/social/{provider} → 우리 토큰 저장(Keystore)
 *
 * 실패할 수 있는 것:
 * - [SocialLoginError.Cancelled]   사용자가 창을 닫음 → 아무것도 안 보여줌
 * - [SocialLoginError.NotConfigured] · [SocialLoginError.Failed]   SDK 문제
 * - ApiError 401 SOCIAL_AUTH_FAILED   서버가 소셜 토큰을 거부 (키 · 앱 설정 불일치 등)
 * - ApiError 403 USER_BLOCKED   차단 안내 (details: 사유 · 시점)
 * - ApiError 403 USER_WITHDRAWN   탈퇴 계정 → 복구 권유 (details: restorableUntil)
 */
object AuthService {
  private lateinit var prefs: SharedPreferences

  /** 앱 시작 시 한 번 ([com.ysj.evergarden.EverGardenApp]) — 소셜 SDK 초기화 */
  fun init(context: Context) {
    prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    KakaoLogin.configure(context.applicationContext)
    NaverLogin.configure(context.applicationContext)
  }

  /** 소셜 로그인. 성공하면 토큰이 저장되고, 결과로 온보딩이 필요한지 알려줘요 */
  suspend fun signIn(activity: ComponentActivity, provider: SocialProvider): AuthResult {
    val socialToken = socialAccessToken(activity, provider)
    val result = Api.client.data(AuthApi.socialLogin(provider, socialToken))
    Api.auth.update(result.tokens)
    lastProvider = provider
    return result
  }

  /** 탈퇴 후 30일 안의 계정 복구. 같은 소셜 계정으로 다시 확인해요 */
  suspend fun restore(activity: ComponentActivity, provider: SocialProvider): AuthResult {
    val socialToken = socialAccessToken(activity, provider)
    val result = Api.client.data(AuthApi.restoreAccount(provider, socialToken))
    Api.auth.update(result.tokens)
    lastProvider = provider
    return result
  }

  /** 로그아웃. 서버 호출이 실패해도(오프라인 등) 기기의 토큰은 지워요 */
  suspend fun signOut() {
    try {
      Api.client.execute(AuthApi.logout())
    } catch (error: CancellationException) {
      throw error
    } catch (_: Exception) {
      // 서버 쪽 폐기는 실패해도 기기 로그인은 지움
    }
    clearLocalSession()
  }

  /**
   * 회원 탈퇴. 서버가 실패하면 오류를 그대로 던지고 기기의 로그인은 그대로 둬요.
   * 성공하면 서버 토큰은 이미 폐기돼서 /auth/logout은 부르지 않아요
   * (부르면 403 USER_WITHDRAWN이 와서 '탈퇴한 계정' 안내가 떠요)
   */
  suspend fun withdraw() {
    Api.client.execute(AuthApi.withdrawMe())
    clearLocalSession()
  }

  /** 저장된 로그인이 있는지 (앱 시작 시 첫 화면 결정용) */
  suspend fun isSignedIn(): Boolean = Api.auth.isSignedIn()

  /**
   * 마지막으로 로그인한 제공자. 로그아웃 시 그 SDK도 정리하고,
   * 쓰는 도중 탈퇴 상태가 되면 복구할 때 이 제공자로 다시 확인해요
   */
  var lastProvider: SocialProvider?
    get() = SocialProvider.fromPath(prefs.getString(KEY_LAST_PROVIDER, null))
    private set(value) {
      prefs.edit().putString(KEY_LAST_PROVIDER, value?.path).apply()
    }

  // 내부

  /** 기기의 토큰과 소셜 SDK 로그인을 지움. 소셜 연결(unlink)은 끊지 않아요 — 30일 안 복구에 같은 계정이 필요해서 */
  private suspend fun clearLocalSession() {
    Api.auth.signOut()
    when (lastProvider) {
      SocialProvider.KAKAO -> KakaoLogin.logout()
      SocialProvider.NAVER -> NaverLogin.logout()
      // 구글 Authorization API는 앱이 들고 있는 로그인 상태가 없어요
      SocialProvider.GOOGLE, null -> Unit
    }
    lastProvider = null
  }

  private suspend fun socialAccessToken(activity: ComponentActivity, provider: SocialProvider): String =
    when (provider) {
      SocialProvider.KAKAO -> KakaoLogin.login(activity)
      SocialProvider.NAVER -> NaverLogin.login(activity)
      SocialProvider.GOOGLE -> GoogleLogin.login(activity)
    }

  private const val PREFS = "eg_auth_meta"
  private const val KEY_LAST_PROVIDER = "lastProvider"
}
