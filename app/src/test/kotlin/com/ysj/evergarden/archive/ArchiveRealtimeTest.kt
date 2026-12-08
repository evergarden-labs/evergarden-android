package com.ysj.evergarden.archive

import com.ysj.evergarden.network.ApiJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveRealtimeTest {
  private val item = """{"itemId":4,"media":{"mediaId":9,"type":"IMAGE","url":"https://a/9.jpg"},"sortOrder":2,
    "layout":{"x":0.1,"y":0.2,"width":0.5,"height":0.3,"rotation":3,"page":1},"caption":"바다","isCover":false}"""

  private fun envelope(type: String, payload: String) =
    """{"type":"$type","archiveId":12,"actor":{"userId":7,"nickname":"민지"},"occurredAt":"2026-12-08T10:00:00","payload":$payload}"""

  // STOMP 프레임

  @Test
  fun `프레임 읽기 — 명령 · 머리 · 본문, 끝의 NUL은 빼요`() {
    val frame = StompFrame.parse("MESSAGE\ndestination:/topic/archives/12\nsubscription:sub-0\n\n{\"a\":1}\u0000")!!
    assertEquals("MESSAGE", frame.command)
    assertEquals("/topic/archives/12", frame.headers["destination"])
    assertEquals("{\"a\":1}", frame.body)
  }

  @Test
  fun `프레임 읽기 — 본문 없는 CONNECTED, 하트비트 줄바꿈은 null`() {
    val frame = StompFrame.parse("CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\u0000")!!
    assertEquals("CONNECTED", frame.command)
    assertEquals("1.2", frame.headers["version"])
    assertEquals("", frame.body)
    assertNull(StompFrame.parse("\n"))
  }

  @Test
  fun `프레임 만들기 — 토큰은 CONNECT 머리에, 끝에 NUL`() {
    val connect = StompFrame.connect("10.0.2.2", "abc")
    assertTrue(connect.startsWith("CONNECT\naccept-version:1.2\nhost:10.0.2.2\n"))
    assertTrue(connect.contains("\nAuthorization:Bearer abc\n\n"))
    assertTrue(connect.endsWith("\u0000"))
    assertEquals("SUBSCRIBE\nid:sub-0\ndestination:/topic/archives/12\n\n\u0000", StompFrame.subscribe("sub-0", "/topic/archives/12"))
    assertEquals("SEND\ndestination:/app/archives/12/ping\ncontent-length:0\n\n\u0000", StompFrame.send("/app/archives/12/ping"))
  }

  // 알림 읽기

  @Test
  fun `사진 · 스티커 알림`() {
    val added = ArchiveRealtimeEvent.decode(envelope("item.added", "[$item]"))!!
    assertEquals(7L, added.actor?.userId)
    assertEquals(4L, (added.kind as ArchiveRealtimeEvent.Kind.ItemsAdded).items.single().itemId)

    val updated = ArchiveRealtimeEvent.decode(envelope("item.updated", item))!!.kind
    assertEquals("바다", (updated as ArchiveRealtimeEvent.Kind.ItemUpdated).item.caption)

    val removed = ArchiveRealtimeEvent.decode(envelope("item.removed", """{"itemId":4}"""))!!.kind
    assertEquals(ArchiveRealtimeEvent.Kind.ItemRemoved(4), removed)

    val layout = ArchiveRealtimeEvent.decode(envelope("layout.replaced", "[$item]"))!!.kind
    assertEquals(1, (layout as ArchiveRealtimeEvent.Kind.LayoutReplaced).items.size)

    val sticker = """{"decorationId":3,"stickerKey":"st_heart","layout":{"x":0.5,"y":0.5,"width":0.1,"height":0.1,"page":0},"zOrder":2,"createdByUserId":7}"""
    val decoration = ArchiveRealtimeEvent.decode(envelope("decoration.updated", sticker))!!.kind
    assertEquals(2, (decoration as ArchiveRealtimeEvent.Kind.DecorationUpdated).decoration.zOrder)
    assertEquals(
      ArchiveRealtimeEvent.Kind.DecorationRemoved(3),
      ArchiveRealtimeEvent.decode(envelope("decoration.removed", """{"decorationId":3}"""))!!.kind,
    )
  }

  @Test
  fun `아카이브 · 접속 알림 — payload가 null이어도 돼요`() {
    assertEquals(ArchiveRealtimeEvent.Kind.CoverChanged, ArchiveRealtimeEvent.decode(envelope("cover.changed", "null"))!!.kind)
    assertEquals(ArchiveRealtimeEvent.Kind.CollaborationClosed, ArchiveRealtimeEvent.decode(envelope("collaboration.closed", "{}"))!!.kind)

    val joined = ArchiveRealtimeEvent.decode(
      envelope("editor.joined", """{"userId":7,"nickname":"민지","profileImageUrl":"","role":"EDITOR","status":"JOINED","invitedAt":"2026-12-01T09:00:00","joinedAt":"2026-12-02T09:00:00"}"""),
    )!!.kind as ArchiveRealtimeEvent.Kind.EditorJoined
    assertEquals("민지", joined.editor.nickname)
    assertNull(joined.editor.profileImageUrl)
    assertNotNull(joined.editor.joinedAt)

    assertEquals(ArchiveRealtimeEvent.Kind.EditorLeft(7), ArchiveRealtimeEvent.decode(envelope("editor.left", """{"userId":7}"""))!!.kind)
  }

  @Test
  fun `모르는 종류 · 깨진 본문은 건너뛰어요`() {
    assertNull(ArchiveRealtimeEvent.decode(envelope("comment.added", "{}")))
    assertNull(ArchiveRealtimeEvent.decode("not json"))
    assertNull(ArchiveRealtimeEvent.decode(envelope("item.updated", """{"itemId":"x"}""")))
  }

  @Test
  fun `접속 정보 디코딩`() {
    val session = ApiJson.decodeFromString<CollaborationSession>(
      """{"websocketUrl":"ws://localhost:8080/ws","topic":"/topic/archives/12","activeEditors":[{"userId":2,"nickname":"나","role":"OWNER","status":"JOINED"}]}""",
    )
    assertEquals("/topic/archives/12", session.topic)
    assertEquals(CollaboratorRole.OWNER, session.activeEditors.single().role)
  }

  // 연결 도우미

  @Test
  fun `다시 붙는 간격 — 1 2 4 8 16 30 30`() {
    assertEquals(listOf(1, 2, 4, 8, 16, 30, 30, 30), (1..8).map { ArchiveRealtime.retryDelaySeconds(it) })
  }

  @Test
  fun `에뮬레이터는 localhost 대신 API 호스트로 붙어요`() {
    assertEquals("ws://10.0.2.2:8080/ws", ArchiveRealtime.reachableUrl("ws://localhost:8080/ws", "http://10.0.2.2:8080"))
    assertEquals("ws://10.0.2.2:8080/ws", ArchiveRealtime.reachableUrl("ws://127.0.0.1:8080/ws", "http://10.0.2.2:8080"))
    assertEquals("wss://api.example.com/ws", ArchiveRealtime.reachableUrl("wss://api.example.com/ws", "http://10.0.2.2:8080"))
  }
}
