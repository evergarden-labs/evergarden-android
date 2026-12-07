package com.ysj.evergarden.planner

import com.ysj.evergarden.network.ApiRequest
import com.ysj.evergarden.network.HttpMethod
import com.ysj.evergarden.network.Query
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/*
 * 플래너 요청 정의 (evergardenapi.yaml 플래너 태그 · PLAN-01 ~ PLAN-11, iOS `PlannerAPI.swift`)
 * 장소 검색 · 상세 · 주변 추천 · AI 순서 정리는 다음 단계에서 화면과 함께 붙여요.
 *
 * 사용 예:
 *   val page = Api.client.page(PlannerApi.trips(1))
 *   val trip = Api.client.data(PlannerApi.trip(12))
 *   Api.client.execute(PlannerApi.deleteTrip(12))
 */
object PlannerApi {
  /** 일정 목록 (PLAN-11). 다가오는 · 진행 중 여행이 먼저(시작일 순), 지난 여행은 뒤(최근 순) — ADR-040 */
  fun trips(page: Int) = ApiRequest.page<TripSummary>("/trips", Query.page(page))

  /** 일정 생성 (PLAN-01). 400 INVALID_DATE_RANGE · 404 REGION_NOT_FOUND */
  fun createTrip(body: TripCreateBody) =
    ApiRequest.of<TripDetail>(HttpMethod.POST, "/trips", body = ApiRequest.body(body))

  /** 일정 상세 (PLAN-03). 403 NOT_RESOURCE_OWNER · 404 TRIP_NOT_FOUND */
  fun trip(id: Long) = ApiRequest.of<TripDetail>(HttpMethod.GET, "/trips/$id")

  /** 일정 정보 수정 (PLAN-04). 사라질 날에 장소가 있으면 409 TRIP_DAYS_HAVE_PLACES (details: [DisplacedDays]) */
  fun updateTrip(id: Long, body: TripUpdateBody) =
    ApiRequest.of<TripDetail>(HttpMethod.PATCH, "/trips/$id", body = ApiRequest.body(body))

  /** 일정 삭제 (PLAN-05). 연결된 아카이브는 남아요 (ADR-001) */
  fun deleteTrip(id: Long) = ApiRequest.execute(HttpMethod.DELETE, "/trips/$id")

  /** 방문 순서 변경 (PLAN-02 · PLAN-04). 담긴 장소를 **모두** 보내야 해요 */
  fun reorderTripPlaces(tripId: Long, body: TripPlaceOrderBody) =
    ApiRequest.of<TripDetail>(HttpMethod.PUT, "/trips/$tripId/places/order", body = ApiRequest.body(body))

  /** 일정에 장소 담기 (PLAN-02 · PLAN-08). dayNumber가 기간 밖이면 400 */
  fun addTripPlace(tripId: Long, body: TripPlaceCreateBody) =
    ApiRequest.of<TripPlace>(HttpMethod.POST, "/trips/$tripId/places", body = ApiRequest.body(body))

  /** 담긴 장소 수정 — 날짜 · 순서 옮기기, 메모 (PLAN-04). [clearMemo]면 메모를 null로 보내 지워요 */
  fun updateTripPlace(tripId: Long, tripPlaceId: Long, body: TripPlaceUpdateBody, clearMemo: Boolean = false) =
    ApiRequest.of<TripPlace>(
      HttpMethod.PATCH,
      "/trips/$tripId/places/$tripPlaceId",
      body = buildJsonObject {
        body.dayNumber?.let { put("dayNumber", it) }
        body.sortOrder?.let { put("sortOrder", it) }
        if (clearMemo) put("memo", JsonNull) else body.memo?.let { put("memo", it) }
      },
    )

  /** 담긴 장소 빼기 (PLAN-04) */
  fun removeTripPlace(tripId: Long, tripPlaceId: Long) =
    ApiRequest.execute(HttpMethod.DELETE, "/trips/$tripId/places/$tripPlaceId")

  /** 코스 지도 데이터 (PLAN-10). 거리는 직선 거리 (ADR-043) */
  fun tripRoute(tripId: Long) = ApiRequest.of<TripRoute>(HttpMethod.GET, "/trips/$tripId/route")
}
