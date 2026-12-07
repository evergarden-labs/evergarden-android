package com.ysj.evergarden.planner

import com.ysj.evergarden.network.ApiJson
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoArrangePlanTest {
  private val gu = RegionSummary("50110", "제주시", RegionSummary.Level.SIGUNGU)

  // 경도만 다른 일직선 위 장소: A(0) · B(0.02) · C(0.01)
  private val a = PlaceSummary(placeId = 1, title = "A", lat = 33.5, lng = 126.50, region = gu)
  private val b = PlaceSummary(placeId = 2, title = "B", lat = 33.5, lng = 126.52, region = gu)
  private val c = PlaceSummary(placeId = 3, title = "C", lat = 33.5, lng = 126.51, region = gu)

  private fun trip(): TripDetail {
    val start = LocalDate.of(2026, 12, 24)
    val day1 = listOf(TripPlace(11, a, 1, 1), TripPlace(12, b, 1, 2), TripPlace(13, c, 1, 3))
    val day2 = listOf(TripPlace(21, a, 2, 1))
    return TripDetail(
      tripId = 1, title = "제주", startDate = start, endDate = start.plusDays(1), status = TripStatus.UPCOMING,
      days = listOf(TripDay(1, start, day1), TripDay(2, start.plusDays(1), day2)), placeCount = 4,
    )
  }

  private val result = AutoArrangeResult(
    items = listOf(
      AutoArrangeItem(11, 1, 1, a), AutoArrangeItem(12, 1, 3, b), AutoArrangeItem(13, 1, 2, c),
      AutoArrangeItem(21, 2, 1, a),
    ),
    currentDistanceMeters = 0,
    proposedDistanceMeters = 0,
  )

  @Test
  fun `장소가 두 곳 이상인 날만 비교하고 추천 순서 · 원래 번호를 알려줘요`() {
    val plans = AutoArrangePlan.from(trip(), result)
    assertEquals(listOf(1), plans.map { it.dayNumber })
    val plan = plans.single()
    assertEquals(listOf(11L, 13L, 12L), plan.proposedIds)
    assertTrue(plan.isBetter)
    assertEquals(listOf(1, 3, 2), plan.proposed.indices.map { plan.originalNumber(it) })
    assertEquals(33, plan.percentSaved) // A→B→C = 3칸, A→C→B = 2칸
  }

  @Test
  fun `이미 가장 짧으면 바꿀 필요 없어요`() {
    val same = result.copy(items = result.items.map { if (it.tripPlaceId == 12L) it.copy(sortOrder = 2) else if (it.tripPlaceId == 13L) it.copy(sortOrder = 3) else it })
    assertFalse(AutoArrangePlan.from(trip(), same).single().isBetter)
  }

  @Test
  fun `그날만 순서를 바꾸고, 장소가 맞지 않으면 null`() {
    val arranged = trip().arrangingDay(1, listOf(11, 13, 12))!!
    assertEquals(listOf(11L, 13L, 12L), arranged.days[0].places.map { it.tripPlaceId })
    assertEquals(listOf(1, 2, 3), arranged.days[0].places.map { it.sortOrder })
    assertEquals(listOf(21L), arranged.days[1].places.map { it.tripPlaceId })
    assertNull(trip().arrangingDay(1, listOf(11, 13)))
    assertNull(trip().arrangingDay(1, listOf(11, 13, 99)))
  }

  @Test
  fun `제안 결과 디코딩 — 새로 더할 장소는 tripPlaceId가 없어요`() {
    val json = """
      {"items":[{"tripPlaceId":null,"dayNumber":1,"sortOrder":1,
        "place":{"placeId":5,"title":"새 곳","lat":33.5,"lng":126.5,"region":{"code":"50110","name":"제주시","level":"SIGUNGU"}}}],
       "currentDistanceMeters":1200,"proposedDistanceMeters":900}
    """.trimIndent()
    val decoded = ApiJson.decodeFromString<AutoArrangeResult>(json)
    assertNull(decoded.items.single().tripPlaceId)
    assertEquals(900, decoded.proposedDistanceMeters)
  }
}
