package com.ysj.evergarden.ui.planner

import com.ysj.evergarden.planner.TripDetail
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 플래너 화면끼리 주고받는 소식 (iOS의 onChanged · onDeleted 콜백 · `.egTripsChanged` 알림).
 * 상세 · 새 일정 화면이 일정을 바꾸면 목록이 듣고 새로 받아요.
 */
object PlannerEvents {
  sealed interface Event {
    /** 만들기 · 수정 · 장소 편집 — 목록을 새로 받아요 */
    data object Changed : Event
    /** 상세에서 지움 — 목록에서 바로 빼고 토스트 */
    data class Deleted(val tripId: Long) : Event
  }

  private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 8)
  val events: SharedFlow<Event> = _events.asSharedFlow()

  fun changed() { _events.tryEmit(Event.Changed) }
  fun deleted(tripId: Long) { _events.tryEmit(Event.Deleted(tripId)) }

  /** 방금 만든 일정 — 상세에 바로 넘겨서 다시 불러오는 동안 빈 화면이 안 보이게 */
  private var justCreated: TripDetail? = null

  fun rememberCreated(detail: TripDetail) { justCreated = detail }

  /** 그 일정이면 한 번만 꺼내 줘요 */
  fun takeCreated(tripId: Long): TripDetail? = justCreated?.takeIf { it.tripId == tripId }?.also { justCreated = null }
}
