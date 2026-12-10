package com.ysj.evergarden.auth.social

import android.content.Context
import android.util.Log
import com.kakao.sdk.auth.model.OAuthToken
import com.kakao.sdk.common.KakaoSdk
import com.kakao.sdk.common.model.ApiError
import com.kakao.sdk.common.model.AuthError
import com.kakao.sdk.common.model.AuthErrorCause
import com.kakao.sdk.common.model.ClientError
import com.kakao.sdk.common.model.ClientErrorCause
import com.kakao.sdk.common.util.Utility
import com.kakao.sdk.user.UserApiClient
import com.ysj.evergarden.BuildConfig
import com.ysj.evergarden.auth.SocialLoginError
import com.ysj.evergarden.auth.SocialProvider
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * 카카오 SDK로 로그인해서 카카오 액세스 토큰을 받아요 (iOS `KakaoLoginService.swift`).
 * 서버는 이 토큰의 app_id가 우리 카카오 앱인지 확인해요 (ADR-062, 백엔드 KAKAO_APP_ID).
 *
 * 흐름:
 * 1. 카카오톡으로 로그인할 수 있으면 카카오톡으로
 * 2. 없거나 카카오톡 쪽이 실패하면 → 카카오계정(웹)으로
 * 3. 사용자가 취소하면 [SocialLoginError.Cancelled] (카카오톡에서 취소했으면 웹으로 넘기지 않음)
 *
 * 필요한 설정: local.properties의 KAKAO_NATIVE_APP_KEY, 카카오 개발자 콘솔에 패키지 이름 · 키 해시 등록
 */
object KakaoLogin {
  private var configured = false

  /** 앱 시작 시 한 번. 키가 없으면 초기화하지 않아요 */
  fun configure(context: Context) {
    val key = BuildConfig.KAKAO_NATIVE_APP_KEY
    if (key.isBlank()) {
      if (BuildConfig.DEBUG) Log.w(TAG, "⚠️ [Kakao] 네이티브 앱 키가 없어 카카오 로그인을 끕니다. local.properties를 확인하세요.")
      return
    }
    KakaoSdk.init(context, key)
    configured = true
  }

  /** 카카오 로그인 → 카카오 액세스 토큰. [context]는 화면(Activity)이어야 해요 */
  suspend fun login(context: Context): String {
    if (!configured) throw SocialLoginError.NotConfigured(SocialProvider.KAKAO)
    val client = UserApiClient.instance
    try {
      if (client.isKakaoTalkLoginAvailable(context)) {
        try {
          return loginWithKakaoTalk(context)
        } catch (error: Throwable) {
          // 카카오톡에서 사용자가 직접 취소했으면 그대로 취소. 그 밖의 실패는 카카오계정으로
          if (error.isCancel()) throw error
          if (BuildConfig.DEBUG) Log.w(TAG, "🥀 [Kakao] 카카오톡 로그인 실패 → 카카오계정으로: $error")
        }
      }
      return loginWithKakaoAccount(context)
    } catch (error: Throwable) {
      if (error is kotlinx.coroutines.CancellationException) throw error
      if (error.isCancel()) throw SocialLoginError.Cancelled()
      if (BuildConfig.DEBUG) Log.w(TAG, "🥀 [Kakao] 로그인 실패: $error")
      throw SocialLoginError.Failed(SocialProvider.KAKAO, error.toString(), error.kakaoCode(context))
    }
  }

  /**
   * 화면에 보여줄 짧은 오류 코드. 키 해시 문제면 카카오가 설명에
   * "Android keyHash validation failed" 같은 문장을 넣어 줘요 (토큰 · 키는 들어 있지 않아요)
   */
  private fun Throwable.kakaoCode(context: Context): String = when (this) {
    is AuthError -> "AuthError.$reason" + (response.errorDescription?.let { " · ${it.take(80)}" } ?: "") +
      // 키 해시가 안 맞으면 이 폰에 깔린 앱의 실제 키 해시를 같이 보여줘요 (서명 인증서의 공개 지문이라 비밀이 아니에요)
      (if (reason == AuthErrorCause.Misconfigured) " · 이 앱의 키 해시: ${Utility.getKeyHash(context)}" else "")
    is ApiError -> "ApiError.$reason" + (response.msg.takeIf { it.isNotBlank() }?.let { " · ${it.take(80)}" } ?: "")
    is ClientError -> "ClientError.$reason"
    else -> this::class.simpleName ?: "Unknown"
  }

  /** 카카오 쪽 로그인 상태도 지워요 (우리 서버 로그아웃과 별개, 실패해도 무시) */
  suspend fun logout() {
    if (!configured) return
    suspendCancellableCoroutine { continuation ->
      UserApiClient.instance.logout { continuation.resume(Unit) }
    }
  }

  private suspend fun loginWithKakaoTalk(context: Context): String = suspendCancellableCoroutine { continuation ->
    UserApiClient.instance.loginWithKakaoTalk(context) { token, error -> continuation.resumeWith(token, error) }
  }

  private suspend fun loginWithKakaoAccount(context: Context): String = suspendCancellableCoroutine { continuation ->
    UserApiClient.instance.loginWithKakaoAccount(context) { token, error -> continuation.resumeWith(token, error) }
  }

  private fun kotlinx.coroutines.CancellableContinuation<String>.resumeWith(token: OAuthToken?, error: Throwable?) {
    if (!isActive) return
    when {
      error != null -> resumeWithException(error)
      token != null -> resume(token.accessToken)
      else -> resumeWithException(IllegalStateException("토큰 없이 로그인이 끝났어요"))
    }
  }

  private fun Throwable.isCancel(): Boolean =
    (this is ClientError && reason == ClientErrorCause.Cancelled) ||
      (this is AuthError && reason == AuthErrorCause.AccessDenied)

  private const val TAG = "EverGarden"
}
