package com.ysj.evergarden.planner

import com.ysj.evergarden.network.ApiJson
import com.ysj.evergarden.ui.planner.PlannerListViewModel
import com.ysj.evergarden.ui.planner.periodGuide
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerModelsTest {
  private val gu = RegionSummary("26350", "해운대구", RegionSummary.Level.SIGUNGU)

  private fun place(id: Long, lat: Double, lng: Double) = PlaceSummary(placeId = id, title = "장소$id", lat = lat, lng = lng, region = gu)

  private fun stop(id: Long, day: Int, order: Int) = TripPlace(id, place(id, 35.0 + id / 100.0, 129.0), day, order)

  private fun trip(vararg days: List<TripPlace>): TripDetail {
    val start = LocalDate.of(2026, 12, 24)
    return TripDetail(
      tripId = 1, title = "부산", startDate = start, endDate = start.plusDays(days.size - 1L), status = TripStatus.UPCOMING,
      days = days.mapIndexed { i, places -> TripDay(i + 1, start.plusDays(i.toLong()), places) },
      placeCount = days.sumOf { it.size },
    )
  }

  @Test
  fun `일정 기간 · 길이 · 디데이 문구`() {
    val start = LocalDate.of(2026, 12, 19)
    assertEquals("2026.12.19 – 12.20", TripFormatting.period(start, start.plusDays(1)))
    assertEquals("2026.12.31 – 2027.01.02", TripFormatting.period(LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 2)))
    assertEquals("2026.12.19", TripFormatting.period(start, start))
    assertEquals("1박 2일", TripFormatting.length(start, start.plusDays(1)))
    assertEquals("당일", TripFormatting.length(start, start))
    assertEquals("D-20", TripFormatting.dday(start, TripStatus.UPCOMING, today = start.minusDays(20)))
    assertEquals("D-DAY", TripFormatting.dday(start, TripStatus.UPCOMING, today = start))
    assertEquals("여행 중", TripFormatting.dday(start, TripStatus.ONGOING))
    assertNull(TripFormatting.dday(start, TripStatus.PAST))
    assertEquals("12.19 (토)", TripFormatting.dayLabel(start))
    assertEquals("2박 3일 · 1일차부터 3일차까지 장소를 담을 수 있어요", periodGuide(start, start.plusDays(2)))
    assertEquals("당일 · 1일차에 장소를 담을 수 있어요", periodGuide(start, start))
  }

  @Test
  fun `직선거리 문구와 반경`() {
    assertEquals("850m", GeoDistance.text(850.4))
    assertEquals("1.2km", GeoDistance.text(1_234.0))
    // 위도 0.01도 ≈ 1.11km
    val meters = GeoDistance.meters(35.0, 129.0, 35.01, 129.0)
    assertTrue(meters in 1_100.0..1_120.0)
    assertNull(GeoDistance.radius(emptyList()))
    val r = GeoDistance.radius(listOf(place(1, 35.0, 129.0), place(2, 35.02, 129.0)))!!
    assertEquals(35.01, r.centerLat, 1e-9)
    assertTrue(r.meters in 1_100.0..1_120.0)
  }

  @Test
  fun `기간을 줄이면 장소가 담긴 날만 막아요`() {
    val detail = trip(listOf(stop(1, 1, 1)), emptyList(), listOf(stop(2, 3, 1), stop(3, 3, 2)))
    val start = detail.startDate
    assertEquals(listOf(DisplacedDays.Day(3, 2)), detail.displacedDays(start, start.plusDays(1)))
    // 2일차는 비어 있어서 3일차만 문제
    assertEquals(listOf(DisplacedDays.Day(3, 2)), detail.displacedDays(start, start))
    assertTrue(detail.displacedDays(start, start.plusDays(2)).isEmpty())
  }

  @Test
  fun `날 바꾸기는 순서를 1부터 다시 매겨요`() {
    val detail = trip(listOf(stop(1, 1, 1), stop(2, 1, 2)), listOf(stop(3, 2, 1)))
    val swapped = detail.replacingPlaces(mapOf(1 to detail.days[1].places, 2 to detail.days[0].places))
    assertEquals(listOf(3L), swapped.days[0].places.map { it.tripPlaceId })
    assertEquals(listOf(1 to 1), swapped.days[0].places.map { it.dayNumber to it.sortOrder })
    assertEquals(listOf(2 to 1, 2 to 2), swapped.days[1].places.map { it.dayNumber to it.sortOrder })
    assertEquals(3, swapped.placeCount)
  }

  @Test
  fun `빈 사진 링크는 없음으로 받아요`() {
    val json = """{"tripId":1,"title":"부산","startDate":"2026-12-24","endDate":"2026-12-25","status":"UPCOMING",
      "regions":[],"placeCount":0,"thumbnailUrl":"","linkedArchiveId":null,"newField":1}"""
    val summary = ApiJson.decodeFromString(TripSummary.serializer(), json)
    assertNull(summary.thumbnailUrl)
    assertEquals(LocalDate.of(2026, 12, 24), summary.startDate)
    val withNull = ApiJson.decodeFromString(TripSummary.serializer(), json.replace("\"thumbnailUrl\":\"\"", "\"thumbnailUrl\":null"))
    assertNull(withNull.thumbnailUrl)
    val withUrl = ApiJson.decodeFromString(TripSummary.serializer(), json.replace("\"thumbnailUrl\":\"\"", "\"thumbnailUrl\":\" https://a/b.jpg \""))
    assertEquals("https://a/b.jpg", withUrl.thumbnailUrl)
  }

  @Test
  fun `지역 이름 · 찾기`() {
    val catalog = RegionCatalog(
      listOf(
        RegionListItem("26", "부산광역시", RegionSummary.Level.SIDO),
        RegionListItem("26350", "해운대구", RegionSummary.Level.SIGUNGU, parentCode = "26"),
        RegionListItem("48", "경상남도", RegionSummary.Level.SIDO),
        RegionListItem("48220", "통영시", RegionSummary.Level.SIGUNGU, parentCode = "48"),
        RegionListItem("50", "제주특별자치도", RegionSummary.Level.SIDO),
        RegionListItem("50110", "제주시", RegionSummary.Level.SIGUNGU, parentCode = "50"),
      ),
    )
    assertEquals("제주 제주시", catalog.displayName(RegionSummary("50110", "제주시", RegionSummary.Level.SIGUNGU)))
    assertEquals("경남", RegionCatalog.shortName("경상남도"))
    assertEquals("부산", RegionCatalog.shortName("부산광역시"))
    // 시/도가 먼저, 그다음 시군구
    assertEquals(listOf("50", "50110"), catalog.search("제주").map { it.code })
    assertEquals(listOf("48220"), catalog.search("경남 통영").map { it.code })
    assertEquals(listOf("26350"), catalog.search("해운대").map { it.code })
    assertTrue(catalog.search("  ").isEmpty())
  }

  @Test
  fun `자주 가는 곳은 많이 담은 순, 같으면 먼저 나온 순`() {
    val busan = RegionSummary("26", "부산광역시", RegionSummary.Level.SIDO)
    val jeju = RegionSummary("50", "제주특별자치도", RegionSummary.Level.SIDO)
    fun summary(id: Long, vararg regions: RegionSummary) = TripSummary(
      id, "t$id", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 1), TripStatus.PAST, regions.toList(),
    )
    val trips = listOf(summary(1, gu), summary(2, jeju, busan), summary(3, busan))
    assertEquals(listOf("26", "26350", "50"), PlannerListViewModel.frequentRegions(trips).map { it.code })
  }
}
