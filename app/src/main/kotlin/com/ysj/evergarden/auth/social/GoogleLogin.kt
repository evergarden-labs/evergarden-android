package com.ysj.evergarden.auth.social

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.Scopes
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.ysj.evergarden.BuildConfig
import com.ysj.evergarden.auth.SocialLoginError
import com.ysj.evergarden.auth.SocialProvider
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * 구글 Authorization API(Google Play 서비스)로 구글 액세스 토큰을 받아요 (iOS `GoogleLoginService.swift`).
 * 서버는 tokeninfo로 이 토큰의 aud(발급 대상)가 백엔드 GOOGLE_CLIENT_ID 목록에 있는지 확인해요 (ADR-062 · ADR-077).
 *
 * 앱에 넣는 키는 없어요. Google Cloud의 **안드로이드** OAuth 클라이언트(패키지 이름 + 서명 SHA-1)와
 * 자동으로 짝지어지고, 받은 토큰의 aud가 그 클라이언트 ID예요 → 백엔드 GOOGLE_CLIENT_ID에 그 ID가 들어 있어야 해요.
 * 서명이 등록한 SHA-1과 다르면(다른 PC의 디버그 키 등) DEVELOPER_ERROR로 실패해요.
 */
object GoogleLogin {
  private val scopes = listOf(Scope(Scopes.OPEN_ID), Scope(Scopes.EMAIL), Scope(Scopes.PROFILE))

  /** 구글 로그인 → 구글 액세스 토큰 */
  suspend fun login(activity: ComponentActivity): String {
    try {
      val client = Identity.getAuthorizationClient(activity)
      val request = AuthorizationRequest.builder().setRequestedScopes(scopes).build()
      var result = client.authorize(request).await()
      // 처음이면 계정 고르기 · 동의 화면을 띄워야 함
      if (result.hasResolution()) {
        val pendingIntent = result.pendingIntent
          ?: throw SocialLoginError.Failed(SocialProvider.GOOGLE, "동의 화면 정보가 없어요")
        val data = activity.launchForResult(pendingIntent) ?: throw SocialLoginError.Cancelled()
        result = client.getAuthorizationResultFromIntent(data)
      }
      return result.accessTokenOrThrow()
    } catch (error: CancellationException) {
      throw error
    } catch (error: SocialLoginError) {
      throw error
    } catch (error: ApiException) {
      if (error.statusCode == CommonStatusCodes.CANCELED) throw SocialLoginError.Cancelled()
      if (BuildConfig.DEBUG) Log.w(TAG, "🥀 [Google] 로그인 실패 status=${error.statusCode}: ${error.message}")
      throw SocialLoginError.Failed(SocialProvider.GOOGLE, "status=${error.statusCode} ${error.message}")
    } catch (error: Exception) {
      if (BuildConfig.DEBUG) Log.w(TAG, "🥀 [Google] 로그인 실패: $error")
      throw SocialLoginError.Failed(SocialProvider.GOOGLE, error.toString())
    }
  }

  private fun AuthorizationResult.accessTokenOrThrow(): String =
    accessToken?.takeIf { it.isNotBlank() }
      ?: throw SocialLoginError.Failed(SocialProvider.GOOGLE, "토큰 없이 로그인이 끝났어요")

  /** 동의 화면을 띄우고 결과를 기다려요. 사용자가 닫으면 null */
  private suspend fun ComponentActivity.launchForResult(pendingIntent: PendingIntent): Intent? =
    suspendCancellableCoroutine { continuation ->
      // 화면이 만들어진 뒤라 lifecycle 없이 등록하고, 결과를 받으면 바로 해제해요
      lateinit var launcher: androidx.activity.result.ActivityResultLauncher<IntentSenderRequest>
      launcher = activityResultRegistry.register(
        "eg-google-auth-${UUID.randomUUID()}",
        ActivityResultContracts.StartIntentSenderForResult(),
      ) { result ->
        launcher.unregister()
        if (continuation.isActive) {
          continuation.resume(if (result.resultCode == Activity.RESULT_OK) result.data else null)
        }
      }
      continuation.invokeOnCancellation { launcher.unregister() }
      launcher.launch(IntentSenderRequest.Builder(pendingIntent).build())
    }

  private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
    addOnFailureListener { if (continuation.isActive) continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
  }

  private const val TAG = "EverGarden"
}
