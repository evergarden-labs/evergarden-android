package com.ysj.evergarden.auth

import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.network.ApiRequest
import com.ysj.evergarden.network.HttpMethod
import com.ysj.evergarden.network.ServerDateTimeSerializer
import com.ysj.evergarden.network.ServerError
import com.ysj.evergarden.network.auth.TokenPair
import java.time.Instant
import kotlinx.serialization.Serializable

/*
 * 로그인 · 복구 · 로그아웃 · 탈퇴 (evergardenapi.yaml 인증 태그, iOS `AuthAPI.swift`)
 */

/** 로그인 · 복구 응답 */
@Serializable
data class AuthResult(
  val accessToken: String,
  val refreshToken: String,
  /** 이번 요청으로 회원가입이 일어났으면 true (AUTH-01) */
  val isNewUser: Boolean = false,
  /** false면 온보딩(초기 설정) 화면으로 보내요 */
  val onboardingCompleted: Boolean = false,
) {
  val tokens: TokenPair get() = TokenPair(accessToken, refreshToken)
}

@Serializable
data class SocialTokenBody(val socialAccessToken: String)

object AuthApi {
  /**
   * 소셜 로그인 · 회원가입 (AUTH-01 · AUTH-02 · AUTH-06)
   * - 403 USER_BLOCKED: `details.reason`, `details.blockedAt`
   * - 403 USER_WITHDRAWN: 유예 중이면 `details.restorableUntil` → 복구 권유
   */
  fun socialLogin(provider: SocialProvider, socialAccessToken: String) = ApiRequest.of<AuthResult>(
    HttpMethod.POST,
    "/auth/social/${provider.path}",
    body = ApiRequest.body(SocialTokenBody(socialAccessToken)),
    requiresAuth = false,
  )

  /** 탈퇴한 계정 복구 (AUTH-07). 30일이 지났으면 400 RESTORE_PERIOD_EXPIRED */
  fun restoreAccount(provider: SocialProvider, socialAccessToken: String) = ApiRequest.of<AuthResult>(
    HttpMethod.POST,
    "/auth/restore/${provider.path}",
    body = ApiRequest.body(SocialTokenBody(socialAccessToken)),
    requiresAuth = false,
  )

  /** 로그아웃 (AUTH-03). 서버의 리프레시 토큰을 모두 폐기해요 */
  fun logout() = ApiRequest.execute(HttpMethod.POST, "/auth/logout")

  /**
   * 회원 탈퇴 (AUTH-04). 서버가 계정을 탈퇴 상태로 바꾸고 리프레시 토큰을 모두 폐기해요.
   * 30일 안에는 같은 소셜 계정으로 복구할 수 있어요 (ADR-054)
   */
  fun withdrawMe() = ApiRequest.execute(HttpMethod.DELETE, "/users/me")
}

// 403 오류의 details

@Serializable
data class BlockedDetails(
  val reason: String? = null,
  @Serializable(with = ServerDateTimeSerializer::class) val blockedAt: Instant? = null,
)

@Serializable
data class WithdrawnDetails(
  @Serializable(with = ServerDateTimeSerializer::class) val restorableUntil: Instant? = null,
)

/** 계정 안내 화면에 보여줄 상황 (AUTH-05/06/07) */
sealed interface AccountNotice {
  /** 탈퇴 후 30일 안 → 같은 소셜 계정으로 복구 가능 */
  data class Restorable(val until: Instant?, val provider: SocialProvider) : AccountNotice

  /** 탈퇴 후 30일이 지남 → 이 소셜 계정으로는 더 이상 로그인 못 함 */
  data object RestoreExpired : AccountNotice

  /** 차단됨 (무기한, 해제될 때까지 — ADR-033) */
  data class Blocked(val reason: String?, val blockedAt: Instant?) : AccountNotice

  /** 오래 쉬어서 로그인이 풀림 */
  data object SessionExpired : AccountNotice

  companion object {
    /**
     * 403 USER_BLOCKED · USER_WITHDRAWN 오류를 안내 상황으로 바꿔요. 해당 오류가 아니면 null
     * @param provider 로그인을 시도한 소셜 제공자 (복구할 때 같은 계정으로 다시 확인)
     */
    fun from(error: ServerError, provider: SocialProvider): AccountNotice? = when (error.code) {
      ApiErrorCode.USER_BLOCKED -> {
        val details = error.detailsAs<BlockedDetails>()
        Blocked(details?.reason, details?.blockedAt)
      }
      ApiErrorCode.USER_WITHDRAWN -> {
        val until = error.detailsAs<WithdrawnDetails>()?.restorableUntil
        if (until != null) Restorable(until, provider) else RestoreExpired
      }
      else -> null
    }
  }
}
