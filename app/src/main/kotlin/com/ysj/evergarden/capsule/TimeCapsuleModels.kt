package com.ysj.evergarden.capsule

import com.ysj.evergarden.R
import com.ysj.evergarden.archive.Media
import com.ysj.evergarden.community.PostAuthor
import com.ysj.evergarden.community.PublicProfile
import com.ysj.evergarden.network.ApiDateCoding
import com.ysj.evergarden.network.ApiRequest
import com.ysj.evergarden.planner.BlankAsNullSerializer
import com.ysj.evergarden.network.HttpMethod
import com.ysj.evergarden.network.PageSize
import com.ysj.evergarden.network.Query
import com.ysj.evergarden.network.ServerDateSerializer
import com.ysj.evergarden.network.ServerDateTimeSerializer
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

/*
 * 타임캡슐 모델 · 요청 (iOS `TimeCapsuleModels.swift`, evergardenapi.yaml '타임캡슐' 태그 · TC-01 ~ 07)
 * - 봉인(SEALED) → 조건 충족(UNLOCKABLE) → 열어봄(OPENED)
 *   날짜 조건은 서버가 매일 바꾸고, 위치 조건은 앱이 현재 위치를 알려 줘야 바뀌어요 (ADR-026)
 * - 목록에는 글 · 사진이 오지 않아요. 열리는 조건(날짜 · 장소 이름)만 와요
 * - 나 또는 다른 사람 한 명에게 보낼 수 있어요. 다른 사람과 주고받은 캡슐만 sender · recipient가 있어요
 *   받는 사람만 열 수 있고, 보낸 사람은 받는 사람이 연 뒤에야 내용을 봐요
 */

@Serializable
enum class TimeCapsuleStatus {
  SEALED, UNLOCKABLE, OPENED;

  /** 상태 표시 (라벨 · 칠 · 글자색) — 목록 카드와 상세 머리에서 같이 써요 */
  val badge: CapsuleBadge
    get() = when (this) {
      UNLOCKABLE -> CapsuleBadge("열 수 있음", 0xFFE9A93F, 0xFF3B2A1E)
      SEALED -> CapsuleBadge("봉인 중", 0xFFDDE6F0, 0xFF2E4F74)
      OPENED -> CapsuleBadge("열어봄", 0xFFE3F0DC, 0xFF2F5A27)
    }
}

data class CapsuleBadge(val label: String, val fill: Long, val text: Long)

@Serializable
enum class CapsuleUnlockType { DATE, LOCATION }

/** 목록 한 줄 */
@Serializable
data class TimeCapsuleSummary(
  val capsuleId: Long,
  val title: String,
  val status: TimeCapsuleStatus,
  val unlockType: CapsuleUnlockType,
  /** 열어본 캡슐만 (봉인 중이면 null) */
  @Serializable(with = BlankAsNullSerializer::class) val thumbnailUrl: String? = null,
  @Serializable(with = ServerDateTimeSerializer::class) val createdAt: Instant,
  @Serializable(with = ServerDateTimeSerializer::class) val openedAt: Instant? = null,
  /** 날짜 조건일 때만 */
  @Serializable(with = ServerDateSerializer::class) val unlockDate: LocalDate? = null,
  /** 위치 조건일 때만 (이름을 안 정했으면 null) */
  val placeName: String? = null,
  /** 보낸 사람 — 나에게 쓴 캡슐이면 null */
  val sender: PostAuthor? = null,
  /** 받는 사람 — 나에게 쓴 캡슐이면 null */
  val recipient: PostAuthor? = null,
) {
  /** 내 사용자 id를 모르면(프로필을 아직 못 받았으면) 받은 쪽으로 봐요 — 보낸 캡슐은 '보낸 캡슐' 탭에서만 와요 */
  fun role(myUserId: Long?): CapsuleRole {
    if (sender == null || recipient == null || sender.userId == recipient.userId) return CapsuleRole.TO_SELF
    return if (sender.userId == myUserId) CapsuleRole.SENT else CapsuleRole.RECEIVED
  }

  /** 열리는 날까지 남은 날 (날짜 조건 · 봉인 중일 때만). 오늘이면 0 */
  fun daysLeft(today: LocalDate = CapsuleText.today()): Int? {
    if (status != TimeCapsuleStatus.SEALED || unlockDate == null) return null
    return maxOf(ChronoUnit.DAYS.between(today, unlockDate).toInt(), 0)
  }

  /** 묻은 날부터 열리는 날까지 중 지난 비율 (날짜 조건만) */
  fun waitedFraction(now: Instant = Instant.now()): Double? {
    val date = unlockDate ?: return null
    val end = date.atStartOfDay(ApiDateCoding.zone).toInstant()
    val total = ChronoUnit.MILLIS.between(createdAt, end).toDouble()
    if (total <= 0) return 1.0
    return (ChronoUnit.MILLIS.between(createdAt, now) / total).coerceIn(0.0, 1.0)
  }

  /** 유리병 그림 — 봉인 중엔 씨앗 → 새싹, 열 수 있거나 열었으면 다 자란 싹 */
  val jarImage: Int
    get() = when (status) {
      TimeCapsuleStatus.UNLOCKABLE, TimeCapsuleStatus.OPENED -> CapsuleArt.GROWN
      TimeCapsuleStatus.SEALED -> if ((waitedFraction() ?: 0.5) < 0.5) CapsuleArt.SEED else CapsuleArt.SPROUT
    }

  /** 배경 없는 병 그림 (봉인 중 화면) */
  val jarClearImage: Int
    get() = when (status) {
      TimeCapsuleStatus.UNLOCKABLE, TimeCapsuleStatus.OPENED -> CapsuleArt.GROWN_CLEAR
      TimeCapsuleStatus.SEALED -> if ((waitedFraction() ?: 0.5) < 0.5) CapsuleArt.SEED_CLEAR else CapsuleArt.SPROUT_CLEAR
    }
}

/** 열리는 조건 (상세에만) */
@Serializable
data class UnlockCondition(
  val type: CapsuleUnlockType,
  /** 지금 조건이 충족됐는지 */
  val satisfied: Boolean = false,
  @Serializable(with = ServerDateSerializer::class) val unlockDate: LocalDate? = null,
  val lat: Double? = null,
  val lng: Double? = null,
  val radiusMeters: Int? = null,
  val placeName: String? = null,
)

/** 상세 — 글 · 사진은 열어본(OPENED) 뒤에만 와요 */
@Serializable
data class TimeCapsuleDetail(
  val capsuleId: Long,
  val title: String,
  val status: TimeCapsuleStatus,
  val unlockType: CapsuleUnlockType,
  @Serializable(with = BlankAsNullSerializer::class) val thumbnailUrl: String? = null,
  @Serializable(with = ServerDateTimeSerializer::class) val createdAt: Instant,
  @Serializable(with = ServerDateTimeSerializer::class) val openedAt: Instant? = null,
  @Serializable(with = ServerDateSerializer::class) val unlockDate: LocalDate? = null,
  val placeName: String? = null,
  val sender: PostAuthor? = null,
  val recipient: PostAuthor? = null,
  val unlockCondition: UnlockCondition,
  /** 열어본 뒤에만 */
  val content: String? = null,
  /** 열어본 뒤에만 (그 전엔 빈 배열) */
  val media: List<Media> = emptyList(),
) {
  val summary: TimeCapsuleSummary
    get() = TimeCapsuleSummary(
      capsuleId, title, status, unlockType, thumbnailUrl, createdAt, openedAt, unlockDate, placeName, sender, recipient,
    )

  fun role(myUserId: Long?) = summary.role(myUserId)
}

/** 이 캡슐에서 나는 누구인지 */
enum class CapsuleRole {
  /** 나에게 쓴 캡슐 */
  TO_SELF,
  /** 다른 사람이 나에게 보낸 캡슐 */
  RECEIVED,
  /** 내가 다른 사람에게 보낸 캡슐 — 열 수 없고, 받는 사람이 열기 전엔 내용도 못 봐요 */
  SENT,
}

/** 위치 확인 요청 본문 */
@Serializable
data class CapsuleUnlockCheckBody(val lat: Double, val lng: Double)

/** 만들기 요청 — 열리는 조건은 날짜와 위치 중 하나만 (TC-01) */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class TimeCapsuleCreateBody(
  val title: String,
  val content: String,
  val unlockType: CapsuleUnlockType,
  /** 날짜 조건일 때 — 오늘보다 뒤 */
  @Serializable(with = ServerDateSerializer::class) val unlockDate: LocalDate? = null,
  val unlockLat: Double? = null,
  val unlockLng: Double? = null,
  /** 위치 조건일 때 — 50 이상 */
  val unlockRadiusMeters: Int? = null,
  val placeName: String? = null,
  /** 올리기를 마친(READY) 사진 */
  @EncodeDefault val mediaIds: List<Long> = emptyList(),
  /** 받는 사람 — 비우면 나에게. 활성 회원이 아니면 404 USER_NOT_FOUND */
  val recipientUserId: Long? = null,
)

/** 받은 · 열어본 캡슐에서 '답장 캡슐 묻기'로 올 때 — 제목과 받는 사람(나에게 쓴 캡슐이면 null)을 미리 채워요 */
@Serializable
data class CapsuleReply(val title: String, val to: PostAuthor?)

/** 열리는 장소 */
@Serializable
data class CapsulePlace(val lat: Double, val lng: Double, val name: String? = null)

/** 카카오 로컬로 찾은 생활 장소 — 아파트 · 학교 · 가게 · 주소 (GET /places/local-search) */
@Serializable
data class LocalPlace(
  val name: String,
  /** 도로명, 없으면 지번 */
  val address: String,
  /** 카카오 분류 마지막 단계("아파트", "카페"). 주소로 찾았으면 null */
  val category: String? = null,
  val lat: Double,
  val lng: Double,
)

object TimeCapsuleApi {
  /** 캡슐 열릴 장소 찾기 — 카카오맵 검색과 같은 결과 (관광지 목록엔 없는 곳까지). 기준 좌표가 있으면 함께 */
  fun searchLocalPlaces(query: String, near: Pair<Double, Double>? = null) = ApiRequest.of<List<LocalPlace>>(
    HttpMethod.GET,
    "/places/local-search",
    query = Query.optional("query" to query, "lat" to near?.first?.toString(), "lng" to near?.second?.toString()),
  )

  /** 내 타임캡슐 — 봉인 · 해제 함께, 최신순 (TC-02) */
  fun capsules(cursor: String?, size: Int = PageSize.DEFAULT) =
    ApiRequest.cursor<TimeCapsuleSummary>("/time-capsules", Query.cursor(cursor, size))

  /** 열어본 캡슐만, 최근에 연 순 (TC-06) */
  fun opened(cursor: String?, size: Int = PageSize.DEFAULT) =
    ApiRequest.cursor<TimeCapsuleSummary>("/time-capsules/opened", Query.cursor(cursor, size))

  /** 내가 다른 사람에게 보낸 캡슐, 최신순 — 나에게 쓴 것 · 내가 지운 것은 빠져요 */
  fun sent(cursor: String?, size: Int = PageSize.DEFAULT) =
    ApiRequest.cursor<TimeCapsuleSummary>("/time-capsules/sent", Query.cursor(cursor, size))

  /** 봉인하고 묻기 — 만든 직후는 SEALED (TC-01) */
  fun create(body: TimeCapsuleCreateBody) =
    ApiRequest.of<TimeCapsuleDetail>(HttpMethod.POST, "/time-capsules", body = ApiRequest.body(body))

  /** 조건 확인 · 열어본 캡슐 다시 보기 (TC-03 · TC-06) */
  fun capsule(id: Long) = ApiRequest.of<TimeCapsuleDetail>(HttpMethod.GET, "/time-capsules/$id")

  /** 열기 — UNLOCKABLE일 때만 (TC-05). 아니면 409 CAPSULE_NOT_UNLOCKABLE · CAPSULE_ALREADY_OPENED */
  fun open(id: Long) = ApiRequest.of<TimeCapsuleDetail>(HttpMethod.POST, "/time-capsules/$id/open")

  /** 지금 위치로 위치 조건 캡슐 확인 — 이번에 새로 열 수 있게 된 것만 와요 (TC-04 · ADR-026) */
  fun unlockCheck(lat: Double, lng: Double) = ApiRequest.of<List<TimeCapsuleSummary>>(
    HttpMethod.POST, "/time-capsules/unlock-check", body = ApiRequest.body(CapsuleUnlockCheckBody(lat, lng)),
  )

  /** 내 목록에서 지우기 — 봉인 중이어도 지울 수 있어요 (TC-07). 받는 사람 · 보낸 사람이 각자 자기 목록에서만 */
  fun delete(id: Long) = ApiRequest.execute(HttpMethod.DELETE, "/time-capsules/$id")

  /** 닉네임이 **정확히 같은** 사용자 찾기 (받는 사람) */
  fun searchUsers(nickname: String) =
    ApiRequest.of<List<PublicProfile>>(HttpMethod.GET, "/users/search", listOf("nickname" to nickname))
}

/** 유리병 그림 (다 자란 병은 알림 목록에 이미 있는 그림을 같이 써요) */
object CapsuleArt {
  val SEED = R.drawable.capsule_jar_seed
  val SPROUT = R.drawable.capsule_jar_sprout
  val GROWN = R.drawable.notif_capsule_open
  /** 같은 병의 배경 없는 그림 — 봉인 중 화면 · 알림 아이콘처럼 바탕 위에 병만 올릴 때 */
  val SEED_CLEAR = R.drawable.capsule_jar_seed_clear
  val SPROUT_CLEAR = R.drawable.capsule_jar_sprout_clear
  val GROWN_CLEAR = R.drawable.capsule_jar_grown_clear
}

object CapsuleText {
  fun today(): LocalDate = LocalDate.now(ApiDateCoding.zone)

  /** 묻은 날부터 연 날(또는 지금)까지 — "1년" · "3개월" · "12일" · "하루" */
  fun span(start: Instant, end: Instant): String {
    val from = start.atZone(ApiDateCoding.zone)
    val to = end.atZone(ApiDateCoding.zone)
    if (!to.isAfter(from)) return "하루"
    val period = Period.between(from.toLocalDate(), to.toLocalDate()).let {
      // 시각까지 보면 하루가 덜 지났을 수 있어요 (iOS Calendar.dateComponents와 같게)
      if (to.toLocalTime() < from.toLocalTime()) Period.between(from.toLocalDate(), to.toLocalDate().minusDays(1)) else it
    }
    return when {
      period.years > 0 -> "${period.years}년"
      period.months > 0 -> "${period.months}개월"
      period.days > 1 -> "${period.days}일"
      else -> "하루"
    }
  }

  /** 날짜만 — 오늘부터 그날까지 */
  fun span(start: LocalDate, end: LocalDate): String =
    span(start.atStartOfDay(ApiDateCoding.zone).toInstant(), end.atStartOfDay(ApiDateCoding.zone).toInstant())

  /** 편지 끝 서명 — 내가 쓴 편지면 "2025년 가을의 나", 받은 편지면 "2025년 가을, 바다정원사" */
  fun signature(date: Instant, from: String? = null): String {
    val local = date.atZone(ApiDateCoding.zone)
    val season = when (local.monthValue) {
      in 3..5 -> "봄"
      in 6..8 -> "여름"
      in 9..11 -> "가을"
      else -> "겨울"
    }
    return if (from != null) "${local.year}년 $season, $from" else "${local.year}년 ${season}의 나"
  }

  /** "300m" · "1km" · "1.5km" */
  fun meters(value: Double): String {
    if (value < 1000) return "${Math.round(value)}m"
    val km = value / 1000
    return if (km >= 10 || Math.round(km).toDouble() == km) "${Math.round(km)}km" else "%.1fkm".format(km)
  }

  /** "2026.11.29" */
  fun dotted(date: LocalDate) = "%04d.%02d.%02d".format(date.year, date.monthValue, date.dayOfMonth)

  fun dotted(instant: Instant) = dotted(ApiDateCoding.dateOf(instant))
}
