package com.ysj.evergarden.auth

/** 소셜 로그인 제공자 (iOS `SocialProvider.swift`). [path]는 `/auth/social/{provider}`에 들어가는 값이에요 */
enum class SocialProvider(val path: String, val displayName: String) {
  KAKAO("kakao", "카카오"),
  NAVER("naver", "네이버"),
  GOOGLE("google", "Google");

  companion object {
    fun fromPath(path: String?): SocialProvider? = entries.firstOrNull { it.path == path }
  }
}

/** 소셜 SDK 쪽 실패. 서버 오류는 [com.ysj.evergarden.network.ApiError]로 와요 */
sealed class SocialLoginError(message: String?) : Exception(message) {
  /** 사용자가 로그인 창을 닫음 → 아무것도 보여주지 않음 */
  class Cancelled : SocialLoginError("cancelled")

  /** 키가 설정되지 않았거나 아직 붙이지 않은 제공자 */
  class NotConfigured(val provider: SocialProvider) : SocialLoginError("${provider.path} not configured")

  /**
   * SDK가 실패함 ([detail]은 로그용).
   * [code]는 화면에 작게 같이 보여줘요 — 출시판은 로그를 못 보니까, 사용자가 알려주면 원인을 찾을 수 있게요
   */
  class Failed(val provider: SocialProvider, val detail: String, val code: String? = null) : SocialLoginError(detail)

  /** 사용자에게 보여줄 문장. 취소면 null */
  val userMessage: String?
    get() = when (this) {
      is Cancelled -> null
      is NotConfigured -> "${provider.displayName} 로그인을 아직 쓸 수 없어요."
      is Failed -> "${provider.displayName} 로그인에 실패했어요. 잠시 후 다시 시도해 주세요." +
        (code?.let { "\n(오류 코드: $it)" } ?: "")
    }
}
