package com.ysj.evergarden.ui.planner

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.planner.PlannerApi
import com.ysj.evergarden.planner.TripDay
import com.ysj.evergarden.planner.TripDetail
import com.ysj.evergarden.planner.TripPlace
import com.ysj.evergarden.planner.TripPlaceCreateBody
import com.ysj.evergarden.planner.TripPlaceOrderBody
import com.ysj.evergarden.planner.TripPlaceUpdateBody
import com.ysj.evergarden.planner.TripUpdateBody

/**
 * 일정 상세 화면의 상태 (PLAN-03 상세 · PLAN-04 수정 · PLAN-05 삭제, iOS `TripDetailModel.swift`)
 * 바꾸는 일은 화면에 먼저 반영하고 저장하며, 실패하면 원래대로 되돌려요.
 */
class TripDetailViewModel(val tripId: Long, initial: TripDetail? = null) : ViewModel() {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
  }

  var phase by mutableStateOf<Phase>(if (initial != null) Phase.Loaded else Phase.Loading)
    private set
  var trip by mutableStateOf(initial)
    private set
  /** 지금 보고 있는 일자 (1부터) */
  var selectedDay by mutableIntStateOf(1)
  /** 순서를 바꾸거나 옮기는 중 — 끝날 때까지 다음 편집은 막아요 */
  var isEditingPlaces by mutableStateOf(false)
    private set

  val days: List<TripDay> get() = trip?.days.orEmpty()
  val currentDay: TripDay? get() = days.firstOrNull { it.dayNumber == selectedDay } ?: days.firstOrNull()
  val hasAnyPlace: Boolean get() = (trip?.placeCount ?: 0) > 0

  // 불러오기

  suspend fun load() {
    if (trip == null) phase = Phase.Loading
    try {
      apply(Api.client.data(PlannerApi.trip(tripId)))
      phase = Phase.Loaded
    } catch (e: ApiError) {
      if (trip == null) phase = Phase.Failed(e)
    }
  }

  // 수정 · 삭제

  /** 일정 정보 수정. 실패하면 오류를 던져요 (수정 시트가 보여줘요) */
  suspend fun update(body: TripUpdateBody) {
    apply(Api.client.data(PlannerApi.updateTrip(tripId, body)))
  }

  suspend fun delete() {
    Api.client.execute(PlannerApi.deleteTrip(tripId))
  }

  // 담긴 장소 순서 바꾸기 · 다른 날로 옮기기 · 빼기 (PLAN-04)

  /** 같은 날 안에서 한 칸 위 · 아래로 */
  suspend fun move(dayNumber: Int, from: Int, to: Int) {
    val trip = trip ?: return
    val places = trip.days.firstOrNull { it.dayNumber == dayNumber }?.places?.toMutableList() ?: return
    if (from !in places.indices || to !in places.indices || from == to) return
    places.add(to, places.removeAt(from))
    saveOrder(trip.replacingPlaces(mapOf(dayNumber to places)))
  }

  /** 두 날의 장소를 통째로 맞바꾸기. 바꾸기 전 일정을 돌려줘요 (되돌리기용) */
  suspend fun swapDays(first: Int, second: Int): TripDetail? {
    val trip = trip ?: return null
    if (first == second) return null
    val a = trip.days.firstOrNull { it.dayNumber == first }?.places ?: return null
    val b = trip.days.firstOrNull { it.dayNumber == second }?.places ?: return null
    if (a.isEmpty() && b.isEmpty()) return null
    saveOrder(trip.replacingPlaces(mapOf(first to b, second to a)))
    return trip
  }

  /** 한 날의 장소를 전부 다른 날 끝에 붙이기. 바꾸기 전 일정을 돌려줘요 (되돌리기용) */
  suspend fun appendDay(source: Int, target: Int): TripDetail? {
    val trip = trip ?: return null
    if (source == target) return null
    val moving = trip.days.firstOrNull { it.dayNumber == source }?.places?.takeIf { it.isNotEmpty() } ?: return null
    val existing = trip.days.firstOrNull { it.dayNumber == target }?.places ?: return null
    saveOrder(trip.replacingPlaces(mapOf(source to emptyList(), target to existing + moving)))
    return trip
  }

  /** 날 바꾸기 · 붙이기를 되돌려요. 그사이 담거나 뺀 장소가 있어 되돌릴 수 없으면 false */
  suspend fun revertOrder(snapshot: TripDetail): Boolean {
    val trip = trip ?: return false
    // 서버는 담긴 장소 전부를 받아야 해서, 그사이 장소가 바뀌었으면 예전 순서로 못 돌려요
    if (trip.allPlaces.map { it.tripPlaceId }.toSet() != snapshot.allPlaces.map { it.tripPlaceId }.toSet()) return false
    val byId = trip.allPlaces.associateBy { it.tripPlaceId }
    val placesByDay = trip.days.associate { day ->
      day.dayNumber to snapshot.days.firstOrNull { it.dayNumber == day.dayNumber }?.places?.mapNotNull { byId[it.tripPlaceId] }.orEmpty()
    }
    saveOrder(trip.replacingPlaces(placesByDay))
    return true
  }

  /** 담긴 장소 전부의 날짜 · 순서를 저장. 화면에 먼저 반영하고, 실패하면 원래대로 되돌려요 */
  private suspend fun saveOrder(edited: TripDetail) {
    val before = trip ?: return
    if (isEditingPlaces || edited == before) return
    isEditingPlaces = true
    trip = edited
    try {
      // 서버는 담긴 장소 전부를 받아야 해요 (일부만 보내면 400)
      val items = edited.days.flatMap { day ->
        day.places.mapIndexed { index, stop -> TripPlaceOrderBody.Item(stop.tripPlaceId, day.dayNumber, index + 1) }
      }
      apply(Api.client.data(PlannerApi.reorderTripPlaces(tripId, TripPlaceOrderBody(items))))
    } catch (e: ApiError) {
      trip = before
      // 그사이 다른 곳에서 바뀌었을 수 있으니 서버 기준으로 다시 맞춰요
      load()
      throw e
    } finally {
      isEditingPlaces = false
    }
  }

  /** 다른 날 맨 끝으로 옮기기 */
  suspend fun move(stop: TripPlace, toDay: Int) {
    if (isEditingPlaces || stop.dayNumber == toDay) return
    isEditingPlaces = true
    try {
      Api.client.data(PlannerApi.updateTripPlace(tripId, stop.tripPlaceId, TripPlaceUpdateBody(dayNumber = toDay)))
    } finally {
      isEditingPlaces = false
    }
    load()
  }

  /** 일정에서 빼기. 화면에서 먼저 지우고, 실패하면 다시 불러와요 */
  suspend fun remove(stop: TripPlace) {
    val before = trip ?: return
    if (isEditingPlaces) return
    val places = before.days.firstOrNull { it.dayNumber == stop.dayNumber }?.places ?: return
    isEditingPlaces = true
    trip = before.replacingPlaces(mapOf(stop.dayNumber to places.filterNot { it.tripPlaceId == stop.tripPlaceId }))
    try {
      Api.client.execute(PlannerApi.removeTripPlace(tripId, stop.tripPlaceId))
    } catch (e: ApiError) {
      // 이미 빠져 있으면 뺀 것으로 봐요
      if (e.code != ApiErrorCode.TRIP_PLACE_NOT_FOUND) {
        trip = before
        isEditingPlaces = false
        load()
        throw e
      }
    }
    isEditingPlaces = false
    load()
  }

  /** 방금 뺀 장소를 같은 날 같은 자리에 다시 담기 ('되돌리기') */
  suspend fun restore(stop: TripPlace) {
    if (isEditingPlaces) return
    isEditingPlaces = true
    try {
      val dayCount = days.firstOrNull { it.dayNumber == stop.dayNumber }?.places?.size ?: 0
      Api.client.data(
        PlannerApi.addTripPlace(
          tripId,
          TripPlaceCreateBody(stop.place.placeId, stop.dayNumber, minOf(stop.sortOrder, dayCount + 1), stop.memo),
        ),
      )
    } finally {
      isEditingPlaces = false
    }
    load()
  }

  private fun apply(detail: TripDetail) {
    trip = detail
    // 기간이 줄어 보던 날이 사라졌으면 1일차로
    if (detail.days.none { it.dayNumber == selectedDay }) selectedDay = detail.days.firstOrNull()?.dayNumber ?: 1
  }
}
