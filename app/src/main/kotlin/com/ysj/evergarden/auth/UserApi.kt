package com.ysj.evergarden.auth

import com.ysj.evergarden.network.ApiRequest
import com.ysj.evergarden.network.HttpMethod
import kotlinx.serialization.Serializable

/*
 * 내 정보 · 온보딩 · 닉네임 (evergardenapi.yaml 마이페이지 · 온보딩 태그, iOS `UserAPI.swift`)
 */

/** GET /users/me */
@Serializable
data class MyProfile(
  val userId: Long,
  val nickname: String,
  val profileImageUrl: String? = null,
  val onboardingCompleted: Boolean = false,
  val stats: MyStats? = null,
)

/** 마이페이지 기록 현황 (ADR-034 — 기록 · 정원 · 커뮤니티 · 타임캡슐) */
@Serializable
data class MyStats(
  val archiveCount: Int = 0,
  val tripCount: Int = 0,
  val visitedRegionCount: Int = 0,
  val gardenUnlockedCount: Int = 0,
  val gardenTotalCount: Int = 0,
  val postCount: Int = 0,
  val receivedLikeCount: Int = 0,
  val sealedCapsuleCount: Int = 0,
  val unlockableCapsuleCount: Int = 0,
)

/** PATCH /users/me · /users/me/onboarding 본문. null인 필드는 JSON에서 빠져서 '변경 안 함'이 돼요 */
@Serializable
data class ProfileUpdateBody(
  val nickname: String? = null,
  val profileMediaId: Long? = null,
)

@Serializable
data class NicknameAvailability(val available: Boolean)

/** 닉네임 규칙 (ADR-025 · ADR-053) */
object NicknameRule {
  const val MAX_LENGTH = 20
  private val pattern = Regex("^[가-힣a-zA-Z0-9]{1,20}$")

  /** 한글(완성형) · 영문 · 숫자 1~20자. 공백 · 특수문자 · 자음/모음 단독은 안 돼요 */
  fun isValid(nickname: String): Boolean = pattern.matches(nickname)
}

object UserApi {
  /** 내 프로필 (MY-01). 앱 시작 시 온보딩 여부 확인에도 써요 */
  fun myProfile() = ApiRequest.of<MyProfile>(HttpMethod.GET, "/users/me")

  /** 초기 설정 완료 (ONB-01). 409 NICKNAME_DUPLICATED · ONBOARDING_ALREADY_COMPLETED */
  fun completeOnboarding(nickname: String, profileMediaId: Long? = null) = ApiRequest.of<MyProfile>(
    HttpMethod.PATCH,
    "/users/me/onboarding",
    body = ApiRequest.body(ProfileUpdateBody(nickname, profileMediaId)),
  )

  /** 프로필 수정 (MY-02). 409 NICKNAME_DUPLICATED. 사진을 기본 이미지로 되돌리는 방법은 없어요 */
  fun updateMyProfile(body: ProfileUpdateBody) = ApiRequest.of<MyProfile>(
    HttpMethod.PATCH,
    "/users/me",
    body = ApiRequest.body(body),
  )

  /** 초기 설정 건너뛰기 (ONB-02). 서버가 '여행자####' 닉네임을 정해 줘요 (ADR-050) */
  fun skipOnboarding() = ApiRequest.of<MyProfile>(HttpMethod.POST, "/users/me/onboarding/skip")

  /** 닉네임 중복 확인 (ONB-03). 미리보기일 뿐 저장을 보장하지 않아요 (ADR-069) */
  fun nicknameAvailability(nickname: String) = ApiRequest.of<NicknameAvailability>(
    HttpMethod.GET,
    "/users/nickname-availability",
    query = listOf("nickname" to nickname),
  )
}
