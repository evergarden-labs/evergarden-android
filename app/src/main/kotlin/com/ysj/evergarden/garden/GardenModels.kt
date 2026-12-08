package com.ysj.evergarden.garden

import com.ysj.evergarden.R
import com.ysj.evergarden.network.ApiRequest
import com.ysj.evergarden.network.HttpMethod
import com.ysj.evergarden.network.PageSize
import com.ysj.evergarden.network.Query
import com.ysj.evergarden.network.ServerDateTimeSerializer
import com.ysj.evergarden.planner.PlaceSummary
import com.ysj.evergarden.planner.RegionSummary
import java.time.Duration
import java.time.Instant
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

/*
 * 정원 · 도감 · 지역 인증 모델과 요청 (iOS `GardenModels.swift` · `RegionVisitModels.swift`,
 * evergardenapi.yaml '정원' · '지도 · 지역 인증' 태그 — GARDEN-01 · 02, MAP-01 · 02 · 03)
 * 필드 이름은 백엔드 DTO(garden/dto · map/dto)와 같아요.
 *
 * 그림은 서버가 아니라 앱에 들어 있어요(ADR-067) — [GardenArt]가 식물 이름으로 찾아요.
 * 1단계는 모든 지역 공통 새싹, 2 · 3단계는 지역별 그림(drawable-nodpi/plant_*)
 */

@Serializable
enum class GardenObjectType { PLANT, OBJECT }

/** 도감 정보 (사용자가 가졌는지와 무관한 마스터 데이터) */
@Serializable
data class GardenObject(
  /** 환경마다 달라지는 자동증가값이라 그림 매핑에 쓰지 않아요(ADR-067) */
  val gardenObjectId: Long,
  /** 유니크. 이 이름으로 앱 내장 그림을 찾아요 */
  val name: String,
  val type: GardenObjectType = GardenObjectType.PLANT,
  val maxStage: Int,
  /** 지역 전용이면 그 시/도, 공통이면 null */
  val region: RegionSummary? = null,
)

/** 내 정원에 심긴 식물 하나 */
@Serializable
data class UserGardenObject(
  val userGardenObjectId: Long,
  val gardenObject: GardenObject,
  /** 지금 성장 단계 (1부터) */
  val stage: Int,
  /** 지금은 늘 null — 해금 순서대로 정해진 자리에 자동 배치해요(ADR-066) */
  val positionX: Int? = null,
  val positionY: Int? = null,
  @Serializable(with = ServerDateTimeSerializer::class) val unlockedAt: Instant,
  @Serializable(with = ServerDateTimeSerializer::class) val lastGrownAt: Instant? = null,
) {
  val isFullyGrown: Boolean get() = stage >= gardenObject.maxStage

  /** 다음에 자랄 수 있는 때 — 마지막 성장(없으면 해금)부터 7일. 다 자랐으면 null */
  val nextGrowableAt: Instant?
    get() = if (isFullyGrown) null else (lastGrownAt ?: unlockedAt).plus(Duration.ofDays(COOLDOWN_DAYS))

  companion object {
    /** 같은 식물은 7일에 한 번만 자라요 */
    const val COOLDOWN_DAYS = 7L
  }
}

@Serializable
data class Garden(
  /** 해금한 순서(오래된 순). 이 순서대로 1번 자리부터 채워요 */
  val objects: List<UserGardenObject> = emptyList(),
  val unlockedCount: Int = 0,
  val totalCount: Int = 0,
)

// 지역 인증

/** 인증 한 번이 정원에 남긴 결과 (ADR-018 · 038) */
@Serializable
enum class RewardStatus {
  /** 그 지역 식물을 처음 심었어요 */
  UNLOCKED,
  /** 한 단계 자랐어요 */
  GROWN,
  /** 7일 안에 이미 자랐거나 다 자라서 이번엔 그대로예요 (인증 기록은 남아요) */
  COOLDOWN,
  /** 그 지역에 지정된 식물이 없어요 */
  NONE,
}

/** 지도 색칠용 — 안 간 지역도 `visited = false`로 와요. 시/도로 물으면 그 안 시군구 방문까지 더해요 */
@Serializable
data class RegionVisitStatus(
  val region: RegionSummary,
  val visited: Boolean,
  val visitCount: Int = 0,
  @Serializable(with = ServerDateTimeSerializer::class) val lastVisitedAt: Instant? = null,
)

@Serializable
data class VisitReward(
  val visitId: Long,
  val region: RegionSummary,
  val rewardStatus: RewardStatus,
  val gardenObject: GardenObject? = null,
  /** 자랐을 때만 */
  val previousStage: Int? = null,
  val currentStage: Int? = null,
  /** 쿨다운일 때 다시 자랄 수 있는 때. 다 자랐으면 null */
  @Serializable(with = ServerDateTimeSerializer::class) val nextAvailableAt: Instant? = null,
)

@Serializable
data class RegionVisitResult(
  val visitId: Long,
  /** 좌표로 판정된 지역 (대개 시군구) */
  val region: RegionSummary,
  @Serializable(with = ServerDateTimeSerializer::class) val verifiedAt: Instant,
  val isFirstVisit: Boolean = false,
  val rewardStatus: RewardStatus,
  /** `rewardStatus == NONE`이면 null */
  val reward: VisitReward? = null,
)

/** 지역 상세 (MAP-03) — 지도에서 지역을 골랐을 때 */
@Serializable
data class RegionDetail(
  val code: String,
  val name: String,
  val level: RegionSummary.Level,
  val centerLat: Double? = null,
  val centerLng: Double? = null,
  val visited: Boolean = false,
  val visitCount: Int = 0,
  /** 이 지역에서 얻을 수 있는 식물. 지역당 하나라 0개 또는 1개예요 (ADR-065) */
  val availableGardenObjects: List<GardenObject> = emptyList(),
) {
  val summary: RegionSummary get() = RegionSummary(code, name, level)
  val plant: GardenObject? get() = availableGardenObjects.firstOrNull()
}

/**
 * POST /region-visits 본문. [regionCode]를 보내면 서버가 판정한 지역 코드와 정확히 같은지 봐요.
 * 판정은 대개 시군구라 시/도 칸을 고른 지도에서는 보내지 않고, 돌아온 지역으로 앱이 맞춰요
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RegionVisitBody(
  val lat: Double,
  val lng: Double,
  val accuracyMeters: Double,
  @EncodeDefault(EncodeDefault.Mode.NEVER) val regionCode: String? = null,
)

object GardenApi {
  /** 내 정원 (GARDEN-01). 해금한 것만 와요 */
  fun garden() = ApiRequest.of<Garden>(HttpMethod.GET, "/garden")

  /** 도감 전체 (GARDEN-01). 해금 여부와 무관한 마스터 데이터 — [garden]과 id로 합쳐요 */
  fun gardenObjects() = ApiRequest.of<List<GardenObject>>(HttpMethod.GET, "/garden-objects")

  /** 내 지역 방문 현황 (MAP-02). 지도는 시/도 단위 */
  fun myRegions(level: RegionSummary.Level = RegionSummary.Level.SIDO) =
    ApiRequest.of<List<RegionVisitStatus>>(HttpMethod.GET, "/users/me/regions", query = listOf("level" to level.name))

  /** 지역 인증 (MAP-01). 정확도 100m 초과 · 판정 실패 · 관광공사 장애는 오류로 와요 */
  fun verifyRegionVisit(body: RegionVisitBody) =
    ApiRequest.of<RegionVisitResult>(HttpMethod.POST, "/region-visits", body = ApiRequest.body(body))

  /** 지역 상세 (MAP-03). 관광지 목록은 [regionPlaces]로 따로 받아요 */
  fun region(code: String) = ApiRequest.of<RegionDetail>(HttpMethod.GET, "/regions/$code")

  /** 지역의 장소 (MAP-03). 시/도 코드면 그 안 시군구 장소까지 */
  fun regionPlaces(code: String, contentTypeId: String? = null, page: Int = 1, size: Int = PageSize.DEFAULT) =
    ApiRequest.page<PlaceSummary>(
      "/regions/$code/places",
      Query.page(page, size) + listOfNotNull(contentTypeId?.let { "contentTypeId" to it }),
    )
}

/** 식물 이름 → 앱 내장 그림 (디자인 캔버스 'GardenPlantAssets' · ADR-067) */
object GardenArt {
  /** 그림이 그려진 단계까지 (1 공통 새싹 · 2 · 3) */
  const val DRAWN_STAGES = 3

  /** 서버 이름(`garden_objects.name`) → 그림. 백엔드 seed-garden-objects.sql과 같은 이름이에요 */
  private val drawings: Map<String, Pair<Int, Int>> = mapOf(
    "찔레 덤불" to (R.drawable.plant_jjille_2 to R.drawable.plant_jjille_3),
    "해당화" to (R.drawable.plant_haedang_2 to R.drawable.plant_haedang_3),
    "금빛 이삭" to (R.drawable.plant_isak_2 to R.drawable.plant_isak_3),
    "주목" to (R.drawable.plant_yew_2 to R.drawable.plant_yew_3),
    "잎새풀" to (R.drawable.plant_ipsae_2 to R.drawable.plant_ipsae_3),
    "방울토마토" to (R.drawable.plant_tomato_2 to R.drawable.plant_tomato_3),
    "루핀" to (R.drawable.plant_lupine_2 to R.drawable.plant_lupine_3),
    "꽈리" to (R.drawable.plant_kkwari_2 to R.drawable.plant_kkwari_3),
    "백일홍" to (R.drawable.plant_zinnia_2 to R.drawable.plant_zinnia_3),
    "팬지" to (R.drawable.plant_pansy_2 to R.drawable.plant_pansy_3),
    "튤립" to (R.drawable.plant_tulip_2 to R.drawable.plant_tulip_3),
    "금잔화" to (R.drawable.plant_marigold_2 to R.drawable.plant_marigold_3),
    "붉은 튤립" to (R.drawable.plant_redtulip_2 to R.drawable.plant_redtulip_3),
    "양배추" to (R.drawable.plant_cabbage_2 to R.drawable.plant_cabbage_3),
    "수레국화" to (R.drawable.plant_cornflower_2 to R.drawable.plant_cornflower_3),
    "동백꽃" to (R.drawable.plant_dongbaek_2 to R.drawable.plant_dongbaek_3),
  )

  /** 단계별 그림. 1단계 · 모르는 이름은 공통 새싹 */
  fun image(name: String, stage: Int): Int {
    val clamped = stage.coerceIn(1, DRAWN_STAGES)
    val pair = drawings[name]
    return when {
      clamped == 1 || pair == null -> R.drawable.plant_sprout_1
      clamped == 2 -> pair.first
      else -> pair.second
    }
  }
}

/*
 * 이름 뒤 조사를 받침에 맞춰요 (iOS `String+KoreanParticle.swift`)
 * "동백꽃이" / "양배추가", "부산을" / "제주를", "주목으로" / "양배추로"(ㄹ 받침도 "로")
 * 한글이 아닌 글자로 끝나면 받침이 있는 쪽을 써요
 */
private val String.lastJongseong: Int?
  get() {
    val last = lastOrNull() ?: return null
    return if (last.code in 0xAC00..0xD7A3) (last.code - 0xAC00) % 28 else null
  }

private val String.hasBatchim: Boolean get() = lastJongseong?.let { it != 0 } ?: true

val String.withSubjectParticle: String get() = this + if (hasBatchim) "이" else "가"

val String.withObjectParticle: String get() = this + if (hasBatchim) "을" else "를"

val String.withDirectionParticle: String
  get() {
    val jong = lastJongseong
    return this + if (jong == null || (jong != 0 && jong != 8)) "으로" else "로"
  }
