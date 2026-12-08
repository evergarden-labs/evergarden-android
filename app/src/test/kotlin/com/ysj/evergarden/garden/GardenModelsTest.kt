package com.ysj.evergarden.garden

import com.ysj.evergarden.R
import com.ysj.evergarden.network.ApiDateCoding
import com.ysj.evergarden.network.ApiJson
import com.ysj.evergarden.planner.RegionSummary
import com.ysj.evergarden.ui.garden.GardenCollectionViewModel
import com.ysj.evergarden.ui.garden.RewardContent
import java.time.Instant
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 정원 응답 읽기 · 그림 · 조사 · 보상 문구 (iOS Garden 모델과 같은 동작) */
class GardenModelsTest {
  private fun kst(text: String): Instant = LocalDateTime.parse(text).atZone(ApiDateCoding.zone).toInstant()

  private val busan = RegionSummary("26", "부산광역시", RegionSummary.Level.SIDO)
  private val dongbaek = GardenObject(2, "동백꽃", GardenObjectType.PLANT, 3, busan)
  private val cabbage = GardenObject(9, "양배추", GardenObjectType.PLANT, 3, null)

  private fun mine(plant: GardenObject, stage: Int, unlocked: Instant, grown: Instant? = null, id: Long = 10) =
    UserGardenObject(id, plant, stage, 160, 532, unlocked, grown)

  @Test
  fun `정원을 읽어요`() {
    val garden = ApiJson.decodeFromString(
      Garden.serializer(),
      """{"objects":[{"userGardenObjectId":5,"gardenObject":{"gardenObjectId":1,"name":"찔레 덤불","type":"PLANT","maxStage":3,
         "region":{"code":"11","name":"서울특별시","level":"SIDO"}},"stage":1,"positionX":160,"positionY":532,
         "unlockedAt":"2026-12-05T13:10:00","lastGrownAt":null}],"unlockedCount":1,"totalCount":16}""",
    )
    val plant = garden.objects.single()
    assertEquals("찔레 덤불", plant.gardenObject.name)
    assertEquals("11", plant.gardenObject.region?.code)
    assertEquals(kst("2026-12-05T13:10:00"), plant.unlockedAt)
    assertNull(plant.lastGrownAt)
    assertEquals(16, garden.totalCount)
  }

  @Test
  fun `인증 결과를 읽어요 — 쿨다운이면 다음 성장일이 와요`() {
    val result = ApiJson.decodeFromString(
      RegionVisitResult.serializer(),
      """{"visitId":7,"region":{"code":"26350","name":"해운대구","level":"SIGUNGU"},"verifiedAt":"2026-12-08T10:00:00",
         "isFirstVisit":false,"rewardStatus":"COOLDOWN","reward":{"visitId":7,"region":{"code":"26","name":"부산광역시","level":"SIDO"},
         "rewardStatus":"COOLDOWN","gardenObject":{"gardenObjectId":2,"name":"동백꽃","type":"PLANT","maxStage":3,
         "region":{"code":"26","name":"부산광역시","level":"SIDO"}},"previousStage":null,"currentStage":2,
         "nextAvailableAt":"2026-12-12T09:00:00"}}""",
    )
    assertEquals(RewardStatus.COOLDOWN, result.rewardStatus)
    assertEquals(RegionSummary.Level.SIGUNGU, result.region.level)
    assertEquals(2, result.reward?.currentStage)
    assertEquals(kst("2026-12-12T09:00:00"), result.reward?.nextAvailableAt)
  }

  @Test
  fun `식물이 없는 지역이면 보상이 비어 있어요`() {
    val result = ApiJson.decodeFromString(
      RegionVisitResult.serializer(),
      """{"visitId":8,"region":{"code":"36110","name":"세종특별자치시","level":"SIDO"},"verifiedAt":"2026-12-08T10:00:00",
         "isFirstVisit":true,"rewardStatus":"NONE","reward":null}""",
    )
    assertEquals(RewardStatus.NONE, result.rewardStatus)
    assertNull(result.reward)
  }

  @Test
  fun `인증 요청에 지역 코드를 안 보내요`() {
    val json = ApiJson.encodeToString(RegionVisitBody.serializer(), RegionVisitBody(37.5, 127.0, 12.0))
    assertFalse(json.contains("regionCode"))
    assertTrue(json.contains("\"accuracyMeters\":12.0"))
  }

  @Test
  fun `다음 성장은 마지막 성장(없으면 해금)에서 7일 뒤, 다 자라면 없어요`() {
    val unlocked = kst("2026-12-01T09:00:00")
    assertEquals(kst("2026-12-08T09:00:00"), mine(dongbaek, 1, unlocked).nextGrowableAt)
    assertEquals(kst("2026-12-10T09:00:00"), mine(dongbaek, 2, unlocked, kst("2026-12-03T09:00:00")).nextGrowableAt)
    assertNull(mine(dongbaek, 3, unlocked).nextGrowableAt)
    assertTrue(mine(dongbaek, 3, unlocked).isFullyGrown)
  }

  @Test
  fun `그림 — 1단계와 모르는 이름은 새싹, 단계는 1~3으로 맞춰요`() {
    assertEquals(R.drawable.plant_sprout_1, GardenArt.image("동백꽃", 1))
    assertEquals(R.drawable.plant_dongbaek_2, GardenArt.image("동백꽃", 2))
    assertEquals(R.drawable.plant_dongbaek_3, GardenArt.image("동백꽃", 3))
    assertEquals(R.drawable.plant_dongbaek_3, GardenArt.image("동백꽃", 9))
    assertEquals(R.drawable.plant_sprout_1, GardenArt.image("없는 식물", 3))
    assertEquals(R.drawable.plant_redtulip_3, GardenArt.image("붉은 튤립", 3))
  }

  @Test
  fun `조사를 받침에 맞춰요`() {
    assertEquals("동백꽃이", "동백꽃".withSubjectParticle)
    assertEquals("양배추가", "양배추".withSubjectParticle)
    assertEquals("부산을", "부산".withObjectParticle)
    assertEquals("제주를", "제주".withObjectParticle)
    assertEquals("주목으로", "주목".withDirectionParticle)
    assertEquals("양배추로", "양배추".withDirectionParticle)
    assertEquals("백일홍으로", "백일홍".withDirectionParticle)
    assertEquals("꽈리로", "꽈리".withDirectionParticle)
    assertEquals("금잔화로", "금잔화".withDirectionParticle)
    assertEquals("서울로", "서울".withDirectionParticle)
  }

  @Test
  fun `도감 — 해금한 것(해금 순서) 다음에 아직인 것(도감 순서)`() {
    val tulip = GardenObject(5, "튤립", GardenObjectType.PLANT, 3, null)
    val owned = listOf(mine(cabbage, 1, kst("2026-12-01T09:00:00"), id = 1), mine(dongbaek, 2, kst("2026-12-02T09:00:00"), id = 2))
    val entries = GardenCollectionViewModel.merge(listOf(dongbaek, tulip, cabbage), owned)
    assertEquals(listOf("양배추", "동백꽃", "튤립"), entries.map { it.plant.name })
    assertEquals(listOf(true, true, false), entries.map { it.owned != null })
  }

  private fun result(status: RewardStatus, reward: VisitReward) =
    RegionVisitResult(1, busan, kst("2026-12-08T10:00:00"), status == RewardStatus.UNLOCKED, status, reward)

  @Test
  fun `보상 — 해금`() {
    val reward = VisitReward(1, busan, RewardStatus.UNLOCKED, dongbaek, null, 1, null)
    val content = RewardContent.of(result(RewardStatus.UNLOCKED, reward), reward, dongbaek, "부산")
    assertEquals("새 식물을 얻었어요!", content.title)
    assertEquals("정원에서 보기", content.primaryTitle)
    assertEquals("1단계 / 3 · 새싹", content.stageText)
    assertEquals("정원에 자동으로 심었어요. 부산을 다시 방문하면 동백꽃으로 자라요.", content.body)
    assertEquals(0, content.fromStage)
  }

  @Test
  fun `보상 — 성장은 다음 성장일, 다 자라면 그렇다고`() {
    val grown = VisitReward(1, busan, RewardStatus.GROWN, dongbaek, 1, 2, null)
    val content = RewardContent.of(result(RewardStatus.GROWN, grown), grown, dongbaek, "부산")
    assertEquals("동백꽃이 자랐어요!", content.title)
    assertEquals("1단계 → 2단계", content.stageText)
    assertEquals("다음 성장은 7일 뒤(12.15)부터 가능해요.", content.body)
    assertEquals("정원 보러 가기", content.primaryTitle)

    val full = VisitReward(1, busan, RewardStatus.GROWN, dongbaek, 2, 3, null)
    assertTrue(RewardContent.of(result(RewardStatus.GROWN, full), full, dongbaek, "부산").body.startsWith("다 자랐어요!"))
  }

  @Test
  fun `보상 — 쿨다운은 쉬는 중, 다음 성장일이 없으면 다 자람`() {
    val resting = VisitReward(1, busan, RewardStatus.COOLDOWN, dongbaek, null, 2, kst("2026-12-12T09:00:00"))
    val content = RewardContent.of(result(RewardStatus.COOLDOWN, resting), resting, dongbaek, "부산")
    assertEquals("인증 완료!", content.title)
    assertTrue(content.isResting)
    assertEquals("같은 지역은 7일에 한 번만 자라요. 12.12부터 다시 키울 수 있어요. 방문 기록은 남았어요.", content.body)

    val done = VisitReward(1, busan, RewardStatus.COOLDOWN, dongbaek, null, 3, null)
    val doneContent = RewardContent.of(result(RewardStatus.COOLDOWN, done), done, dongbaek, "부산")
    assertEquals("동백꽃이 다 자랐어요", doneContent.title)
    assertFalse(doneContent.isResting)
    assertEquals("3단계 / 3 · 최대", doneContent.stageText)
  }
}
