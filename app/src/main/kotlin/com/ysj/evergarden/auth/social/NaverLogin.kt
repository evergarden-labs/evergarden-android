package com.ysj.evergarden.auth.social

import android.content.Context
import android.util.Log
import com.navercorp.nid.NidOAuth
import com.navercorp.nid.core.data.errorcode.NidOAuthErrorCode
import com.navercorp.nid.oauth.util.NidOAuthCallback
import com.ysj.evergarden.BuildConfig
import com.ysj.evergarden.auth.SocialLoginError
import com.ysj.evergarden.auth.SocialProvider
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * 네이버 아이디로 로그인 SDK(NidOAuth)로 네이버 액세스 토큰을 받아요 (iOS `NaverLoginService.swift`).
 * 서버는 이 토큰으로 네이버 프로필을 조회해서 성공하면 통과시켜요 (백엔드 NaverAuthClient, 시크릿은 서버에 없음).
 *
 * 흐름: 네이버 앱이 있으면 네이버 앱으로, 없으면 커스텀 탭(크롬)으로 (SDK 기본 동작)
 *
 * 필요한 설정: local.properties의 NAVER_CLIENT_ID · NAVER_CLIENT_SECRET,
 * 네이버 개발자센터 'API 설정'에 안드로이드 환경(패키지 이름 com.ysj.evergarden) 등록
 */
object NaverLogin {
  private var configured = false

  /** 앱 시작 시 한 번. 키가 없으면 초기화하지 않아요 */
  fun configure(context: Context) {
    val clientId = BuildConfig.NAVER_CLIENT_ID
    val clientSecret = BuildConfig.NAVER_CLIENT_SECRET
    if (clientId.isBlank() || clientSecret.isBlank()) {
      if (BuildConfig.DEBUG) Log.w(TAG, "⚠️ [Naver] 클라이언트 ID · 시크릿이 없어 네이버 로그인을 끕니다. local.properties를 확인하세요.")
      return
    }
    NidOAuth.initialize(context, clientId, clientSecret, CLIENT_NAME)
    configured = true
  }

  /** 네이버 로그인 → 네이버 액세스 토큰. [context]는 화면(Activity)이어야 해요 */
  suspend fun login(context: Context): String {
    if (!configured) throw SocialLoginError.NotConfigured(SocialProvider.NAVER)
    return suspendCancellableCoroutine { continuation ->
      NidOAuth.requestLogin(context, object : NidOAuthCallback {
        override fun onSuccess() {
          val token = NidOAuth.getAccessToken()
          if (!continuation.isActive) return
          if (token.isNullOrBlank()) {
            continuation.resumeWithException(SocialLoginError.Failed(SocialProvider.NAVER, "토큰 없이 로그인이 끝났어요"))
          } else {
            continuation.resume(token)
          }
        }

        override fun onFailure(errorCode: String, errorDescription: String) {
          if (!continuation.isActive) return
          if (errorCode == NidOAuthErrorCode.CLIENT_USER_CANCEL.code) {
            continuation.resumeWithException(SocialLoginError.Cancelled())
            return
          }
          if (BuildConfig.DEBUG) Log.w(TAG, "🥀 [Naver] 로그인 실패: $errorCode $errorDescription")
          continuation.resumeWithException(SocialLoginError.Failed(SocialProvider.NAVER, "$errorCode $errorDescription", "$errorCode"))
        }
      })
    }
  }

  /** 네이버 쪽에 저장된 토큰을 지워요 (우리 서버 로그아웃과 별개, 연결 끊기는 아님) */
  fun logout() {
    if (!configured) return
    NidOAuth.logout(object : NidOAuthCallback {
      override fun onSuccess() = Unit
      override fun onFailure(errorCode: String, errorDescription: String) = Unit
    })
  }

  /** 네이버 로그인 화면에 보이는 앱 이름 */
  private const val CLIENT_NAME = "EverGarden"
  private const val TAG = "EverGarden"
}
