package com.ysj.evergarden.planner

import com.ysj.evergarden.network.ServerDateSerializer
import java.time.LocalDate
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonPrimitive

/*
 * 플래너(여행 일정) 모델 — evergardenapi.yaml '여행 일정(코스)' · '지역 · 장소' 스키마 (iOS `PlannerModels.swift`)
 * 필드 이름은 백엔드 DTO(trip/dto, place/dto)와 같아요.
 */

// 지역 · 장소

/** 시/도 또는 시군구 (콘텐츠랩 코드 그대로 — ADR-004) */
@Serializable
data class RegionSummary(
  /** 예) "11"(서울특별시), "11110"(종로구) */
  val code: String,
  val name: String,
  val level: Level,
) {
  @Serializable
  enum class Level {
    @SerialName("SIDO") SIDO,
    @SerialName("SIGUNGU") SIGUNGU,
  }
}

/** 장소 요약 (검색 결과, 일정에 담긴 장소) */
@Serializable
data class PlaceSummary(
  val placeId: Long,
  /** 콘텐츠랩 contentid */
  val contentId: String? = null,
  /** 관광지 · 음식점 · 숙박 등 분류 코드 */
  val contentTypeId: String? = null,
  val title: String,
  @Serializable(with = BlankAsNullSerializer::class) val thumbnailUrl: String? = null,
  val lat: Double,
  val lng: Double,
  val region: RegionSummary,
)

/** 장소 상세 (PLAN-07). 이용 시간 · 휴무일은 콘텐츠랩 원문 그대로 (ADR-049) */
@Serializable
data class PlaceDetail(
  val placeId: Long,
  val contentId: String? = null,
  val contentTypeId: String? = null,
  val title: String,
  @Serializable(with = BlankAsNullSerializer::class) val thumbnailUrl: String? = null,
  val lat: Double,
  val lng: Double,
  val region: RegionSummary,
  val addr: String? = null,
  val tel: String? = null,
  val overview: String? = null,
  val useTime: String? = null,
  val restDate: String? = null,
  @Serializable(with = BlankFilteredListSerializer::class) val imageUrls: List<String> = emptyList(),
) {
  val summary get() = PlaceSummary(placeId, contentId, contentTypeId, title, thumbnailUrl, lat, lng, region)
}

// 일정

/** 오늘과 여행 기간을 비교해 서버가 계산 */
@Serializable
enum class TripStatus {
  @SerialName("UPCOMING") UPCOMING,
  @SerialName("ONGOING") ONGOING,
  @SerialName("PAST") PAST,
}

/** 일정 목록 한 줄 (PLAN-11) */
@Serializable
data class TripSummary(
  val tripId: Long,
  val title: String,
  @Serializable(with = ServerDateSerializer::class) val startDate: LocalDate,
  @Serializable(with = ServerDateSerializer::class) val endDate: LocalDate,
  val status: TripStatus,
  val regions: List<RegionSummary> = emptyList(),
  /** 담긴 장소 수 */
  val placeCount: Int = 0,
  /** 담긴 장소 중 첫 번째의 대표 이미지 */
  @Serializable(with = BlankAsNullSerializer::class) val thumbnailUrl: String? = null,
  /** 연결된 아카이브 (ADR-001) */
  val linkedArchiveId: Long? = null,
)

/** 일정 상세 (PLAN-03). [days]에는 장소가 없는 날도 모두 들어 있어요 */
@Serializable
data class TripDetail(
  val tripId: Long,
  val title: String,
  @Serializable(with = ServerDateSerializer::class) val startDate: LocalDate,
  @Serializable(with = ServerDateSerializer::class) val endDate: LocalDate,
  val status: TripStatus,
  val regions: List<RegionSummary> = emptyList(),
  val placeCount: Int = 0,
  @Serializable(with = BlankAsNullSerializer::class) val thumbnailUrl: String? = null,
  val linkedArchiveId: Long? = null,
  val days: List<TripDay> = emptyList(),
  /** 남의 코스를 가져와 만든 일정이면 원본 (ADR-005) */
  val originTripId: Long? = null,
) {
  /** 담긴 장소 전체 (일자 → 방문 순서) */
  val allPlaces: List<TripPlace> get() = days.flatMap { it.places }

  /** 목록 한 줄로 (방금 만든 · 고친 일정을 목록에 바로 반영할 때) */
  fun toSummary() = TripSummary(tripId, title, startDate, endDate, status, regions, placeCount, thumbnailUrl, linkedArchiveId)

  /** 몇몇 날의 장소 목록을 바꾼 사본 (그날 순서는 1부터 다시 매김). 화면에 먼저 반영할 때 써요 */
  fun replacingPlaces(placesByDay: Map<Int, List<TripPlace>>): TripDetail {
    val newDays = days.map { day ->
      val places = placesByDay[day.dayNumber] ?: return@map day
      day.copy(places = places.mapIndexed { index, stop -> stop.copy(dayNumber = day.dayNumber, sortOrder = index + 1) })
    }
    return copy(days = newDays, placeCount = newDays.sumOf { it.places.size })
  }

  /** 새 기간이면 사라지는 날 중 장소가 담긴 날. 비어 있으면 줄여도 돼요 (ADR-041) */
  fun displacedDays(newStart: LocalDate, newEnd: LocalDate): List<DisplacedDays.Day> {
    val newLength = TripFormatting.dayCount(newStart, newEnd)
    return days
      .filter { it.dayNumber > newLength && it.places.isNotEmpty() }
      .map { DisplacedDays.Day(it.dayNumber, it.places.size) }
  }
}

/** 하루치 일정. [places]는 방문 순서(sortOrder) 오름차순 */
@Serializable
data class TripDay(
  /** 여행 1일차 = 1 */
  val dayNumber: Int,
  @Serializable(with = ServerDateSerializer::class) val date: LocalDate,
  val places: List<TripPlace> = emptyList(),
)

/** 일정에 담긴 장소 한 건. 같은 장소를 다른 날 또 담으면 tripPlaceId가 달라요 */
@Serializable
data class TripPlace(
  val tripPlaceId: Long,
  val place: PlaceSummary,
  val dayNumber: Int,
  /** 그 날의 방문 순서 (1부터) */
  val sortOrder: Int,
  val memo: String? = null,
)

// 요청 본문

/** POST /trips (PLAN-01) */
@Serializable
data class TripCreateBody(
  /** 1~60자 */
  val title: String,
  @Serializable(with = ServerDateSerializer::class) val startDate: LocalDate,
  @Serializable(with = ServerDateSerializer::class) val endDate: LocalDate,
  /** 여행지 1곳 이상 (시/도 또는 시군구 코드) */
  val regionCodes: List<String>,
)

/** PATCH /trips/{tripId} (PLAN-04). null인 필드는 보내지 않아 변경하지 않아요 */
@Serializable
data class TripUpdateBody(
  val title: String? = null,
  @Serializable(with = ServerDateSerializer::class) val startDate: LocalDate? = null,
  @Serializable(with = ServerDateSerializer::class) val endDate: LocalDate? = null,
  val regionCodes: List<String>? = null,
)

/** POST /trips/{tripId}/places (PLAN-02 · PLAN-08). sortOrder를 빼면 그날 맨 뒤에 붙어요 */
@Serializable
data class TripPlaceCreateBody(
  val placeId: Long,
  val dayNumber: Int,
  val sortOrder: Int? = null,
  /** 500자까지 */
  val memo: String? = null,
)

/** PATCH /trips/{tripId}/places/{tripPlaceId}. null인 필드는 보내지 않아요 */
@Serializable
data class TripPlaceUpdateBody(
  val dayNumber: Int? = null,
  val sortOrder: Int? = null,
  val memo: String? = null,
)

/** PUT /trips/{tripId}/places/order — 일정에 담긴 **모든** 장소를 보내야 해요 (부분 전송 거부) */
@Serializable
data class TripPlaceOrderBody(val items: List<Item>) {
  @Serializable
  data class Item(val tripPlaceId: Long, val dayNumber: Int, val sortOrder: Int)
}

// AI 순서 정리 (PLAN-09)

/** POST /trips/{tripId}/auto-arrange 본문. 비우면 담긴 장소만 다시 놓아요 */
@Serializable
data class AutoArrangeBody(val additionalPlaceIds: List<Long>? = null)

/** 제안된 자리 하나. tripPlaceId가 null이면 새로 더해질 장소 (ADR-060) */
@Serializable
data class AutoArrangeItem(val tripPlaceId: Long? = null, val dayNumber: Int, val sortOrder: Int, val place: PlaceSummary)

/** 제안 결과. **저장되지 않아요** (ADR-031) */
@Serializable
data class AutoArrangeResult(
  val items: List<AutoArrangeItem>,
  /** 지금 순서대로 다녔을 때 이동 거리 합 (직선, 미터) */
  val currentDistanceMeters: Int = 0,
  /** 제안한 순서의 이동 거리 합 */
  val proposedDistanceMeters: Int = 0,
)

// 코스 지도 (PLAN-10)

@Serializable
data class TripRoute(
  val tripId: Long,
  val days: List<Day> = emptyList(),
  /** 지도를 여기에 맞추면 동선 전체가 보여요. 장소가 없으면 null */
  val boundingBox: BoundingBox? = null,
) {
  @Serializable
  data class Day(
    val dayNumber: Int,
    /** 방문 순서대로 */
    val points: List<Point> = emptyList(),
    /** 그날 이동 거리 합 — 직선 거리라 실제보다 짧아요 (ADR-043) */
    val totalDistanceMeters: Int? = null,
  )

  @Serializable
  data class Point(val sortOrder: Int, val tripPlaceId: Long? = null, val lat: Double, val lng: Double, val title: String)

  @Serializable
  data class BoundingBox(val minLat: Double, val minLng: Double, val maxLat: Double, val maxLng: Double)
}

/** 409 TRIP_DAYS_HAVE_PLACES의 details — 사라질 날에 담긴 장소 수 (ADR-041) */
@Serializable
data class DisplacedDays(val displacedDays: List<Day> = emptyList()) {
  @Serializable
  data class Day(val dayNumber: Int, val placeCount: Int)
}

/**
 * 관광공사 자료는 사진이 없으면 `"thumbnailUrl": ""`처럼 빈 글자로 와요.
 * 빈 글자는 '없음'으로 받아서 화면이 빈 링크로 이미지를 부르지 않게 해요.
 */
object BlankAsNullSerializer : KSerializer<String?> {
  override val descriptor = PrimitiveSerialDescriptor("BlankAsNull", PrimitiveKind.STRING).nullable

  override fun deserialize(decoder: Decoder): String? {
    val element = (decoder as? JsonDecoder)?.decodeJsonElement()
      ?: return decoder.decodeString().trim().ifEmpty { null }
    if (element is JsonNull) return null
    return element.jsonPrimitive.content.trim().ifEmpty { null }
  }

  override fun serialize(encoder: Encoder, value: String?) {
    if (value == null) encoder.encodeNull() else encoder.encodeString(value)
  }
}

/** 이미지 링크 목록에서 빈 글자를 뺀 것 */
object BlankFilteredListSerializer : KSerializer<List<String>> {
  private val delegate = ListSerializer(String.serializer())
  override val descriptor = delegate.descriptor
  override fun deserialize(decoder: Decoder) = delegate.deserialize(decoder).map { it.trim() }.filter { it.isNotEmpty() }
  override fun serialize(encoder: Encoder, value: List<String>) = delegate.serialize(encoder, value)
}
