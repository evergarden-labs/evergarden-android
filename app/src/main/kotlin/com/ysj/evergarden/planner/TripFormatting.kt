package com.ysj.evergarden.planner

import com.ysj.evergarden.network.ApiDateCoding
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 일정 날짜를 화면 문구로 (디자인 시안 표기 기준, 한국 시간 — iOS `TripFormatting.swift`)
 *   기간:  "2026.12.19 – 12.20"   (해가 다르면 "2026.12.31 – 2027.01.02", 하루면 "2025.10.11")
 *   길이:  "1박 2일"              (하루면 "당일")
 *   D-day: "D-20" / "D-DAY" / "여행 중"
 */
object TripFormatting {
  /** 오늘 (한국 시간) */
  fun today(): LocalDate = LocalDate.now(ApiDateCoding.zone)

  /** "2026.12.19" */
  fun dotted(date: LocalDate) = "%04d.%02d.%02d".format(date.year, date.monthValue, date.dayOfMonth)

  /** "12.19" */
  fun monthDay(date: LocalDate) = "%02d.%02d".format(date.monthValue, date.dayOfMonth)

  /** 여행 일수 (같은 날이면 1) */
  fun dayCount(start: LocalDate, end: LocalDate): Int = ChronoUnit.DAYS.between(start, end).toInt() + 1

  fun period(start: LocalDate, end: LocalDate): String = when {
    start == end -> dotted(start)
    start.year == end.year -> "${dotted(start)} – ${monthDay(end)}"
    else -> "${dotted(start)} – ${dotted(end)}"
  }

  fun length(start: LocalDate, end: LocalDate): String {
    val days = dayCount(start, end)
    return if (days <= 1) "당일" else "${days - 1}박 ${days}일"
  }

  /** 지난 여행이면 null */
  fun dday(start: LocalDate, status: TripStatus, today: LocalDate = today()): String? = when (status) {
    TripStatus.PAST -> null
    TripStatus.ONGOING -> "여행 중"
    TripStatus.UPCOMING -> {
      val left = ChronoUnit.DAYS.between(today, start)
      if (left <= 0) "D-DAY" else "D-$left"
    }
  }

  private val weekdays = listOf("월", "화", "수", "목", "금", "토", "일")

  /** "12.19 (토)" — 일자 탭 아래 */
  fun dayLabel(date: LocalDate) = "${monthDay(date)} (${weekdays[date.dayOfWeek.value - 1]})"
}

/** 콘텐츠랩 contentTypeId → 화면 이름 */
object PlaceCategory {
  fun name(contentTypeId: String?): String? = when (contentTypeId) {
    "12" -> "관광지"
    "14" -> "문화시설"
    "15" -> "축제·행사"
    "25" -> "여행코스"
    "28" -> "레포츠"
    "32" -> "숙박"
    "38" -> "쇼핑"
    "39" -> "음식점"
    else -> null
  }

  /** 검색 화면 분류 칩 (시안: 전체 · 관광지 · 음식점 · 숙박 · 문화시설 …) — contentTypeId가 null이면 전체 */
  val filters: List<Pair<String, String?>> = listOf(
    "전체" to null, "관광지" to "12", "음식점" to "39", "숙박" to "32", "문화시설" to "14",
    "레포츠" to "28", "쇼핑" to "38", "축제·행사" to "15",
  )
}

/** 관광공사 글(소개 · 이용시간 · 휴무일 · 전화)에 섞인 HTML 태그를 걷어내요 */
object TourText {
  private val entities = listOf("&nbsp;" to " ", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&#39;" to "'", "&amp;" to "&")

  fun clean(raw: String?): String? {
    var text = raw ?: return null
    text = text.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
    text = text.replace(Regex("<[^>]+>"), "")
    entities.forEach { (entity, char) -> text = text.replace(entity, char) }
    text = text.replace(Regex("\n{3,}"), "\n\n")
    return text.trim().ifEmpty { null }
  }
}

/** 직선거리 (ADR-043 — 이동 거리는 직선 거리로 계산) */
object GeoDistance {
  private const val EARTH_RADIUS = 6_371_000.0

  /** 두 좌표 사이 직선거리(미터, 하버사인) */
  fun meters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = sin(dLat / 2).let { it * it } +
      cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).let { it * it }
    return 2 * EARTH_RADIUS * asin(sqrt(a))
  }

  fun meters(a: PlaceSummary, b: PlaceSummary) = meters(a.lat, a.lng, b.lat, b.lng)

  /** "850m" / "1.2km" */
  fun text(meters: Double): String =
    if (meters < 1000) "${meters.roundToInt()}m" else "%.1fkm".format(meters / 1000)

  /** 방문 순서대로 이은 총 이동 거리(미터) */
  fun total(places: List<PlaceSummary>): Double = places.zipWithNext { a, b -> meters(a, b) }.sum()

  data class Radius(val centerLat: Double, val centerLng: Double, val meters: Double)

  /** 이동 반경: 장소들의 가운데에서 가장 먼 장소까지. 장소가 없으면 null */
  fun radius(places: List<PlaceSummary>): Radius? {
    if (places.isEmpty()) return null
    val lat = places.sumOf { it.lat } / places.size
    val lng = places.sumOf { it.lng } / places.size
    return Radius(lat, lng, places.maxOf { meters(lat, lng, it.lat, it.lng) })
  }
}
