package com.ysj.evergarden.capsule

import com.ysj.evergarden.community.PostAuthor
import com.ysj.evergarden.network.ApiDateCoding
import com.ysj.evergarden.network.ApiJson
import com.ysj.evergarden.ui.capsule.curve
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 타임캡슐 응답 읽기 · 역할 · 문구 (iOS TimeCapsuleModels와 같은 동작) */
class TimeCapsuleModelsTest {
  private fun kst(text: String): Instant = LocalDateTime.parse(text).atZone(ApiDateCoding.zone).toInstant()

  private fun summary(
    status: TimeCapsuleStatus = TimeCapsuleStatus.SEALED,
    createdAt: Instant = kst("2026-01-01T10:00:00"),
    unlockDate: LocalDate? = LocalDate.of(2030, 1, 1),
    sender: PostAuthor? = null,
    recipient: PostAuthor? = null,
  ) = TimeCapsuleSummary(1, "캡슐", status, CapsuleUnlockType.DATE, null, createdAt, null, unlockDate, null, sender, recipient)

  @Test
  fun `상세를 읽어요 — 봉인 중이면 글은 없고 사진은 빈 목록`() {
    val detail = ApiJson.decodeFromString(
      TimeCapsuleDetail.serializer(),
      """{"capsuleId":2,"title":"해운대 노을","status":"SEALED","unlockType":"LOCATION","createdAt":"2026-06-21T18:00:00",
         "placeName":"해운대해수욕장","unlockCondition":{"type":"LOCATION","satisfied":false,"lat":35.1587,"lng":129.1604,
         "radiusMeters":300,"placeName":"해운대해수욕장"},"media":[]}""",
    )
    assertEquals(TimeCapsuleStatus.SEALED, detail.status)
    assertNull(detail.content)
    assertTrue(detail.media.isEmpty())
    assertEquals(300, detail.unlockCondition.radiusMeters)
    assertNull(detail.unlockDate)
  }

  @Test
  fun `만들기 본문 — 날짜 조건이면 위치 칸은 빼고, 사진 목록은 비어도 보내요`() {
    val body = ApiJson.encodeToJsonElement(
      TimeCapsuleCreateBody.serializer(),
      TimeCapsuleCreateBody("제목", "편지", CapsuleUnlockType.DATE, unlockDate = LocalDate.of(2027, 12, 8)),
    ).jsonObject
    assertEquals("\"2027-12-08\"", body["unlockDate"].toString())
    assertEquals("[]", body["mediaIds"].toString())
    assertFalse("unlockLat" in body)
    assertFalse("recipientUserId" in body)
  }

  @Test
  fun `역할 — 둘 다 있고 다른 사람이면 보낸 · 받은, 아니면 나에게`() {
    val me = PostAuthor(2, "나")
    val friend = PostAuthor(3, "친구")
    assertEquals(CapsuleRole.TO_SELF, summary().role(2))
    assertEquals(CapsuleRole.TO_SELF, summary(sender = me, recipient = me).role(2))
    assertEquals(CapsuleRole.SENT, summary(sender = me, recipient = friend).role(2))
    assertEquals(CapsuleRole.RECEIVED, summary(sender = friend, recipient = me).role(2))
    // 내 id를 모르면 받은 쪽으로
    assertEquals(CapsuleRole.RECEIVED, summary(sender = me, recipient = friend).role(null))
  }

  @Test
  fun `남은 날 · 기다린 비율 · 병 그림`() {
    val capsule = summary(createdAt = kst("2026-01-01T00:00:00"), unlockDate = LocalDate.of(2027, 1, 1))
    assertEquals(365, capsule.daysLeft(LocalDate.of(2026, 1, 1)))
    assertEquals(0, capsule.daysLeft(LocalDate.of(2027, 3, 1)))
    assertEquals(0.5, capsule.waitedFraction(kst("2026-07-02T12:00:00"))!!, 0.01)
    assertNull(summary(status = TimeCapsuleStatus.UNLOCKABLE).daysLeft())
    assertEquals(CapsuleArt.GROWN, summary(status = TimeCapsuleStatus.OPENED).jarImage)
  }

  @Test
  fun `기간 · 서명 · 거리 문구`() {
    assertEquals("1년", CapsuleText.span(kst("2025-11-29T12:00:00"), kst("2026-12-05T18:00:00")))
    assertEquals("3개월", CapsuleText.span(kst("2026-01-10T12:00:00"), kst("2026-04-11T12:00:00")))
    assertEquals("12일", CapsuleText.span(kst("2026-01-01T12:00:00"), kst("2026-01-13T12:00:00")))
    assertEquals("하루", CapsuleText.span(kst("2026-01-01T12:00:00"), kst("2026-01-02T13:00:00")))
    // 시각까지 봐요 — 1년에서 몇 시간 모자라면 11개월
    assertEquals("11개월", CapsuleText.span(kst("2025-12-08T12:00:00"), kst("2026-12-08T09:00:00")))
    assertEquals("2025년 가을의 나", CapsuleText.signature(kst("2025-11-29T12:00:00")))
    assertEquals("2026년 겨울, 바다정원사", CapsuleText.signature(kst("2026-12-01T12:00:00"), "바다정원사"))
    assertEquals("300m", CapsuleText.meters(300.0))
    assertEquals("1km", CapsuleText.meters(1000.0))
    assertEquals("1.5km", CapsuleText.meters(1500.0))
    assertEquals("12km", CapsuleText.meters(12_345.0))
  }

  @Test
  fun `여는 연출 키프레임 — 끝점은 그대로, 가운데는 부드럽게`() {
    val frames = listOf(0.0 to 0.0, 0.5 to 10.0, 1.0 to 10.0)
    assertEquals(0.0, curve(0.0, frames), 0.0)
    assertEquals(5.0, curve(0.25, frames), 0.001)
    assertEquals(10.0, curve(0.9, frames), 0.0)
  }
}
