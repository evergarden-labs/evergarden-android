package com.ysj.evergarden.planner

/**
 * AI 순서 정리 하루치 비교 (PLAN-09, iOS `AutoArrangeModel.DayPlan`)
 * - 서버가 날마다 이동(직선)이 가장 짧은 순서를 계산해 줘요. 날짜는 그대로, 하루 안에서만 바꿔요 (ADR-020)
 */
data class AutoArrangePlan(
  val day: TripDay,
  /** 추천 순서 */
  val proposed: List<PlaceSummary>,
  val proposedIds: List<Long>,
) {
  val dayNumber get() = day.dayNumber
  /** 지금 순서 */
  val current: List<TripPlace> get() = day.places
  val currentMeters: Double get() = GeoDistance.total(current.map { it.place })
  val proposedMeters: Double get() = GeoDistance.total(proposed)

  /** 1m 넘게 줄어야 바꿀 만해요 (반올림 차이 무시) */
  val isBetter: Boolean get() = proposedMeters < currentMeters - 1 && proposedIds != current.map { it.tripPlaceId }

  /** 줄어드는 비율 (0~100) */
  val percentSaved: Int
    get() = if (currentMeters <= 0) 0 else Math.round((currentMeters - proposedMeters) / currentMeters * 100).toInt()

  /** 추천 순서의 [index]번째가 원래 몇 번이었는지 (1부터) */
  fun originalNumber(index: Int): Int? {
    val id = proposedIds.getOrNull(index) ?: return null
    return current.indexOfFirst { it.tripPlaceId == id }.takeIf { it >= 0 }?.plus(1)
  }

  companion object {
    /** 장소가 두 곳 이상인 날만 (한 곳이면 순서가 없어요). 새로 더해질 장소(tripPlaceId 없음)는 빼요 */
    fun from(trip: TripDetail, result: AutoArrangeResult): List<AutoArrangePlan> {
      val byDay = result.items.filter { it.tripPlaceId != null }.groupBy { it.dayNumber }
      return trip.days.mapNotNull { day ->
        if (day.places.size < 2) return@mapNotNull null
        val items = byDay[day.dayNumber]?.sortedBy { it.sortOrder } ?: return@mapNotNull null
        AutoArrangePlan(day, items.map { it.place }, items.mapNotNull { it.tripPlaceId })
      }
    }
  }
}

/** 그날 순서를 [tripPlaceIds] 순서로 바꾼 일정. 그사이 그날 장소가 바뀌어 맞지 않으면 null */
fun TripDetail.arrangingDay(dayNumber: Int, tripPlaceIds: List<Long>): TripDetail? {
  val places = days.firstOrNull { it.dayNumber == dayNumber }?.places ?: return null
  val byId = places.associateBy { it.tripPlaceId }
  if (tripPlaceIds.size != places.size || tripPlaceIds.toSet() != byId.keys) return null
  return replacingPlaces(mapOf(dayNumber to tripPlaceIds.map { byId.getValue(it) }))
}
