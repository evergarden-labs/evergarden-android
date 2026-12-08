package com.ysj.evergarden.notification

import com.ysj.evergarden.network.ApiJson
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 알림 응답 읽기 · 설정 본문 · 배지 글자 (iOS NotificationModels와 같은 동작) */
class NotificationModelsTest {
  @Test
  fun `알림 한 건을 읽고 종류 · 갈 곳을 풀어요`() {
    val item = ApiJson.decodeFromString(
      AppNotification.serializer(),
      """{"notificationId":5,"type":"COLLAB_INVITE","title":"초대","body":"함께 꾸며요","targetType":"ARCHIVE","targetId":3,
         "isRead":false,"createdAt":"2026-12-08T10:00:00+09:00"}""",
    )
    assertEquals(NotificationKind.COLLAB_INVITE, item.kind)
    assertEquals(NotificationTarget.ARCHIVE, item.target)
    assertEquals(3L, item.targetId)
    assertFalse(item.isRead)
  }

  @Test
  fun `모르는 종류 · 갈 곳이 와도 깨지지 않아요`() {
    val item = ApiJson.decodeFromString(
      AppNotification.serializer(),
      """{"notificationId":6,"type":"NEW_THING","title":"새 소식","body":"","targetType":"SOMEWHERE","isRead":true,
         "createdAt":"2026-12-08T10:00:00+09:00"}""",
    )
    assertEquals(NotificationKind.UNKNOWN, item.kind)
    assertEquals(NotificationTarget.UNKNOWN, item.target)
    val bare = item.copy(targetType = null)
    assertNull(bare.target)
  }

  @Test
  fun `설정은 바꾼 종류 하나만 보내요`() {
    val body = NotificationApi.updateSettings(NotificationKind.CAPSULE_UNLOCK, false).body!!.jsonObject
    val items = body["settings"]!!.jsonArray
    assertEquals(1, items.size)
    assertEquals("CAPSULE_UNLOCK", items[0].jsonObject["type"]!!.jsonPrimitive.content)
    assertEquals("false", items[0].jsonObject["enabled"]!!.jsonPrimitive.content)
  }

  @Test
  fun `설정 목록에서 경고는 끌 수 없어요`() {
    val list = ApiJson.decodeFromString(
      ListSerializer(NotificationSetting.serializer()),
      """[{"type":"COLLAB_INVITE","enabled":true,"editable":true},{"type":"WARNING","enabled":true,"editable":false}]""",
    )
    assertTrue(list[0].editable)
    assertEquals(NotificationKind.WARNING, list[1].kind)
    assertFalse(list[1].editable)
  }

  @Test
  fun `배지 글자는 0이면 없고 100부터 99+`() {
    assertNull(NotificationApi.badgeText(0))
    assertEquals("7", NotificationApi.badgeText(7))
    assertEquals("99", NotificationApi.badgeText(99))
    assertEquals("99+", NotificationApi.badgeText(100))
  }
}
