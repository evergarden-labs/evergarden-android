package com.ysj.evergarden.auth

import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.network.ApiJson
import com.ysj.evergarden.network.ServerErrorEnvelope
import java.time.Instant
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 로그인 응답 · 계정 안내 변환 · 닉네임 규칙 (iOS AuthAPI · UserAPI와 같은 동작) */
class AuthModelsTest {

  private fun serverError(json: String) = ApiJson.decodeFromString(ServerErrorEnvelope.serializer(), json).error

  @Test
  fun `로그인 응답을 읽는다`() {
    val result = ApiJson.decodeFromString(
      AuthResult.serializer(),
      """{"accessToken":"a","refreshToken":"r","isNewUser":true,"onboardingCompleted":false}""",
    )
    assertEquals("a", result.tokens.accessToken)
    assertEquals("r", result.tokens.refreshToken)
    assertTrue(result.isNewUser)
    assertFalse(result.onboardingCompleted)
  }

  @Test
  fun `소셜 로그인 요청은 토큰 없이 제공자 경로로 보낸다`() {
    val request = AuthApi.socialLogin(SocialProvider.NAVER, "naver-token")
    assertEquals("/auth/social/naver", request.path)
    assertFalse(request.requiresAuth)
    assertEquals("\"naver-token\"", request.body!!.jsonObject["socialAccessToken"].toString())
  }

  @Test
  fun `차단 오류는 사유와 차단 시점을 담은 안내가 된다`() {
    val error = serverError(
      """{"error":{"code":"USER_BLOCKED","message":"차단","details":{"reason":"스팸","blockedAt":"2026-11-18T14:20:00"}}}""",
    )
    val notice = AccountNotice.from(error, SocialProvider.KAKAO) as AccountNotice.Blocked
    assertEquals("스팸", notice.reason)
    // 서버는 시간대 없이 KST로 보내요
    assertEquals(Instant.parse("2026-11-18T05:20:00Z"), notice.blockedAt)
  }

  @Test
  fun `탈퇴 오류에 복구 기한이 있으면 복구 안내, 없으면 기간 지남`() {
    val restorable = serverError(
      """{"error":{"code":"USER_WITHDRAWN","message":"탈퇴","details":{"restorableUntil":"2026-12-20T00:00:00"}}}""",
    )
    val notice = AccountNotice.from(restorable, SocialProvider.GOOGLE) as AccountNotice.Restorable
    assertEquals(SocialProvider.GOOGLE, notice.provider)
    assertEquals(Instant.parse("2026-12-19T15:00:00Z"), notice.until)

    val expired = serverError("""{"error":{"code":"USER_WITHDRAWN","message":"탈퇴"}}""")
    assertEquals(AccountNotice.RestoreExpired, AccountNotice.from(expired, SocialProvider.KAKAO))
  }

  @Test
  fun `그 밖의 오류는 안내가 아니다`() {
    val error = serverError("""{"error":{"code":"SOCIAL_AUTH_FAILED","message":"실패"}}""")
    assertEquals(ApiErrorCode.SOCIAL_AUTH_FAILED, error.code)
    assertNull(AccountNotice.from(error, SocialProvider.KAKAO))
  }

  @Test
  fun `닉네임은 한글 영문 숫자 1~20자`() {
    assertTrue(NicknameRule.isValid("바다정원사"))
    assertTrue(NicknameRule.isValid("Garden01"))
    assertTrue(NicknameRule.isValid("가".repeat(20)))
    assertFalse(NicknameRule.isValid(""))
    assertFalse(NicknameRule.isValid("가".repeat(21)))
    assertFalse(NicknameRule.isValid("바다 정원"))
    assertFalse(NicknameRule.isValid("ㅎㅎ"))
    assertFalse(NicknameRule.isValid("정원!"))
  }

  @Test
  fun `온보딩 본문은 사진이 없으면 profileMediaId를 빼고 보낸다`() {
    val body = UserApi.completeOnboarding("바다정원사").body!!.jsonObject
    assertEquals(setOf("nickname"), body.keys)
    val withPhoto = UserApi.completeOnboarding("바다정원사", 7).body!!.jsonObject
    assertEquals("7", withPhoto["profileMediaId"].toString())
  }

  @Test
  fun `내 정보는 기록 현황까지 읽고, 없으면 null`() {
    val profile = ApiJson.decodeFromString(
      MyProfile.serializer(),
      """{"userId":1,"nickname":"devuser","onboardingCompleted":true,
         "stats":{"archiveCount":5,"tripCount":2,"visitedRegionCount":0,"gardenUnlockedCount":3,"gardenTotalCount":16,
                  "postCount":4,"receivedLikeCount":9,"sealedCapsuleCount":1,"unlockableCapsuleCount":2}}""",
    )
    assertEquals(5, profile.stats?.archiveCount)
    assertEquals(16, profile.stats?.gardenTotalCount)
    assertEquals(2, profile.stats?.unlockableCapsuleCount)
    val bare = ApiJson.decodeFromString(MyProfile.serializer(), """{"userId":1,"nickname":"a","onboardingCompleted":true}""")
    assertNull(bare.stats)
  }

  @Test
  fun `프로필 수정은 바꾼 것만 보내요`() {
    val photoOnly = UserApi.updateMyProfile(ProfileUpdateBody(profileMediaId = 7)).body!!.jsonObject
    assertEquals(setOf("profileMediaId"), photoOnly.keys)
    val nicknameOnly = UserApi.updateMyProfile(ProfileUpdateBody(nickname = "바다정원사")).body!!.jsonObject
    assertEquals(setOf("nickname"), nicknameOnly.keys)
  }
}
