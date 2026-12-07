package com.ysj.evergarden.auth

import androidx.activity.ComponentActivity
import com.ysj.evergarden.app.AppSession
import com.ysj.evergarden.network.ApiError
import kotlinx.coroutines.CancellationException

/**
 * 소셜 로그인 공통 흐름 (로그인 화면 · 세션 만료 안내가 같이 써요, iOS `SocialSignInFlow`).
 * 성공하면 앱 상태를 바꾸고, 차단 · 탈퇴면 계정 안내로 보내요.
 * 실패 문구는 돌려줘서 각 화면이 토스트로 보여줘요 (취소면 null).
 */
object SocialSignInFlow {
  suspend fun signIn(activity: ComponentActivity, provider: SocialProvider): String? = try {
    AppSession.didSignIn(AuthService.signIn(activity, provider))
    null
  } catch (error: CancellationException) {
    throw error
  } catch (error: SocialLoginError) {
    error.userMessage
  } catch (error: ApiError) {
    val notice = (error as? ApiError.Server)?.let { AccountNotice.from(it.error, provider) }
    if (notice != null) {
      AppSession.showNotice(notice)
      null
    } else {
      error.userMessage
    }
  }
}
