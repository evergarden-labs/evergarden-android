package com.ysj.evergarden.notification

import com.ysj.evergarden.network.ApiRequest
import com.ysj.evergarden.network.HttpMethod
import com.ysj.evergarden.network.PageSize
import com.ysj.evergarden.network.Query
import com.ysj.evergarden.network.ServerDateTimeSerializer
import java.time.Instant
import kotlinx.serialization.Serializable

/*
 * 알림 (evergardenapi.yaml /notifications · NOTI-01 ~ NOTI-06, iOS `NotificationModels.swift` · `NotificationAPI.swift`)
 * - 지금은 앱 안 알림만 있어요. 푸시는 없어요 (ADR-047)
 * - 종류: 공동 편집 초대 · 타임캡슐 · 경고. 경고는 끌 수 없어요
 * - 앱이 모르는 새 종류가 와도 목록이 깨지지 않게 type · targetType은 글자로 받고 [kind] · [target]으로 풀어요
 */

/** 알림 종류 */
enum class NotificationKind(val raw: String) {
  /** 공동 편집 초대 (NOTI-02) */
  COLLAB_INVITE("COLLAB_INVITE"),
  /** 타임캡슐 해제 (TC-04) */
  CAPSULE_UNLOCK("CAPSULE_UNLOCK"),
  /** 다른 사람이 보낸 타임캡슐이 도착 (받는 사람에게) */
  CAPSULE_RECEIVED("CAPSULE_RECEIVED"),
  /** 내가 보낸 타임캡슐을 받는 사람이 엶 (보낸 사람에게) */
  CAPSULE_OPENED("CAPSULE_OPENED"),
  /** 경고 (NOTI-05). 끌 수 없어요 */
  WARNING("WARNING"),
  UNKNOWN(""),
  ;

  /** 디자인 '알림 설정'의 이름 */
  val settingTitle: String
    get() = when (this) {
      COLLAB_INVITE -> "공동 편집 초대"
      CAPSULE_UNLOCK -> "타임캡슐 열림"
      CAPSULE_RECEIVED -> "타임캡슐 도착"
      CAPSULE_OPENED -> "보낸 타임캡슐 열림"
      WARNING -> "이용 제재 안내"
      UNKNOWN -> ""
    }

  val settingDescription: String
    get() = when (this) {
      COLLAB_INVITE -> "다른 사람이 아카이브를 함께 꾸미자고 초대하면 알려드려요."
      CAPSULE_UNLOCK -> "정해둔 날짜가 되거나 지정한 장소 근처에 가면 알려드려요."
      CAPSULE_RECEIVED -> "다른 사람이 나에게 타임캡슐을 보내면 알려드려요."
      CAPSULE_OPENED -> "내가 보낸 타임캡슐을 받은 사람이 열면 알려드려요."
      WARNING -> "경고·차단 같은 계정 관련 안내예요."
      UNKNOWN -> ""
    }

  companion object {
    fun from(raw: String): NotificationKind = entries.firstOrNull { it.raw == raw && it != UNKNOWN } ?: UNKNOWN
  }
}

/** 알림을 눌렀을 때 갈 곳 */
enum class NotificationTarget {
  ARCHIVE,
  TIME_CAPSULE,
  /** 제재 안내 (경고) */
  SANCTION,
  UNKNOWN,
  ;

  companion object {
    fun from(raw: String?): NotificationTarget? = when (raw) {
      null -> null
      "ARCHIVE" -> ARCHIVE
      "TIME_CAPSULE" -> TIME_CAPSULE
      "SANCTION" -> SANCTION
      else -> UNKNOWN
    }
  }
}

/** 알림 한 건 (명세 `Notification`) */
@Serializable
data class AppNotification(
  val notificationId: Long,
  val type: String,
  val title: String,
  val body: String = "",
  val targetType: String? = null,
  val targetId: Long? = null,
  val isRead: Boolean = false,
  @Serializable(with = ServerDateTimeSerializer::class) val createdAt: Instant,
) {
  val kind: NotificationKind get() = NotificationKind.from(type)
  val target: NotificationTarget? get() = NotificationTarget.from(targetType)
}

/** 안 읽은 알림 개수 (NOTI-06). 모두 읽음(NOTI-04) 뒤에는 늘 0 */
@Serializable
data class UnreadCount(val unreadCount: Int)

/** 종류별 받기 설정 (NOTI-03). [editable]이 false면 끌 수 없어요 (경고) */
@Serializable
data class NotificationSetting(val type: String, val enabled: Boolean, val editable: Boolean = true) {
  val kind: NotificationKind get() = NotificationKind.from(type)
}

/** PATCH /notifications/settings. 보낸 종류만 바뀌어요 */
@Serializable
data class NotificationSettingsBody(val settings: List<Item>) {
  @Serializable
  data class Item(val type: String, val enabled: Boolean)
}

object NotificationApi {
  /** 알림 목록 (NOTI-01). 최근 순 */
  fun notifications(page: Int, size: Int = PageSize.DEFAULT) =
    ApiRequest.page<AppNotification>("/notifications", Query.page(page, size))

  /** 하나 읽음 (NOTI-04). 내 알림이 아니면 404 */
  fun markRead(id: Long) = ApiRequest.of<AppNotification>(HttpMethod.PATCH, "/notifications/$id/read")

  /** 안 읽은 알림 개수 (NOTI-06) */
  fun unreadCount() = ApiRequest.of<UnreadCount>(HttpMethod.GET, "/notifications/unread-count")

  /** 모두 읽음 (NOTI-04). 늘 0이 돌아와요 */
  fun markAllRead() = ApiRequest.of<UnreadCount>(HttpMethod.POST, "/notifications/read-all")

  /** 알림 설정 (NOTI-03) */
  fun settings() = ApiRequest.of<List<NotificationSetting>>(HttpMethod.GET, "/notifications/settings")

  /** 알림 설정 바꾸기 (NOTI-03). 경고(WARNING)는 끌 수 없어요 */
  fun updateSettings(kind: NotificationKind, enabled: Boolean) = ApiRequest.of<List<NotificationSetting>>(
    HttpMethod.PATCH,
    "/notifications/settings",
    body = ApiRequest.body(NotificationSettingsBody(listOf(NotificationSettingsBody.Item(kind.raw, enabled)))),
  )

  /** 배지 글자. 0이면 null, 100개부터는 "99+" */
  fun badgeText(count: Int): String? = if (count <= 0) null else if (count > 99) "99+" else "$count"
}
