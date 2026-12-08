package com.ysj.evergarden.archive

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ysj.evergarden.BuildConfig
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.network.ApiJson
import java.io.IOException
import java.net.URI
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/*
 * 아카이브 실시간 공동 편집 연결 (ARCH-12 · ADR-051 · 백엔드 docs/realtime-editing.md, iOS `ArchiveRealtime`)
 * - 저장은 전부 HTTP. 이 연결은 "누가 무엇을 바꿨다"는 알림만 받아요
 * - GET .../collaboration/session → STOMP CONNECT(Authorization: Bearer) → SUBSCRIBE /topic/archives/{id}
 * - 30초마다 /app/archives/{id}/ping (60초 없으면 서버가 나간 것으로 봐요)
 * - 끊기면 1 · 2 · 4 · 8 · … 최대 30초 간격으로 다시 붙고, 붙기 전에 아카이브를 통째로 다시 받아요
 *   (서버는 변경 이력을 남기지 않아요)
 * - 로그인 토큰이 없으면(개발용 devuser) 연결하지 않아요 — 편집은 HTTP로 그대로 돼요
 *
 * STOMP는 글자 프레임이라 라이브러리 없이 OkHttp 웹소켓으로 직접 주고받아요.
 */

/** 서버가 보내는 알림 한 건 — 봉투 `{type, archiveId, actor, occurredAt, payload}` */
data class ArchiveRealtimeEvent(val kind: Kind, val actor: Actor?) {
  sealed interface Kind {
    data class ItemsAdded(val items: List<ArchiveItem>) : Kind
    data class ItemUpdated(val item: ArchiveItem) : Kind
    data class ItemRemoved(val itemId: Long) : Kind
    data class LayoutReplaced(val items: List<ArchiveItem>) : Kind
    data object CoverChanged : Kind
    data object ArchiveUpdated : Kind
    data class DecorationAdded(val decoration: ArchiveDecoration) : Kind
    data class DecorationUpdated(val decoration: ArchiveDecoration) : Kind
    data class DecorationRemoved(val decorationId: Long) : Kind
    data object CollaborationClosed : Kind
    data class EditorJoined(val editor: Collaborator) : Kind
    data class EditorLeft(val userId: Long) : Kind
  }

  @Serializable
  data class Actor(val userId: Long, val nickname: String)

  @Serializable private data class ItemRef(val itemId: Long)
  @Serializable private data class DecorationRef(val decorationId: Long)
  @Serializable private data class UserRef(val userId: Long)

  companion object {
    /** MESSAGE 본문(JSON)을 읽음. 모르는 type이거나 읽지 못하면 null */
    fun decode(text: String): ArchiveRealtimeEvent? = try {
      val root = ApiJson.parseToJsonElement(text).jsonObject
      val type = root["type"]?.jsonPrimitive?.content
      val actor = root["actor"].orNull()?.let { ApiJson.decodeFromJsonElement(Actor.serializer(), it) }
      val payload = root["payload"].orNull()
      fun <T> read(serializer: KSerializer<T>): T? = payload?.let { ApiJson.decodeFromJsonElement(serializer, it) }
      val items = ListSerializer(ArchiveItem.serializer())
      val kind: Kind? = when (type) {
        "item.added" -> read(items)?.let { Kind.ItemsAdded(it) }
        "item.updated" -> read(ArchiveItem.serializer())?.let { Kind.ItemUpdated(it) }
        "item.removed" -> read(ItemRef.serializer())?.let { Kind.ItemRemoved(it.itemId) }
        "layout.replaced" -> read(items)?.let { Kind.LayoutReplaced(it) }
        "cover.changed" -> Kind.CoverChanged
        "archive.updated" -> Kind.ArchiveUpdated
        "decoration.added" -> read(ArchiveDecoration.serializer())?.let { Kind.DecorationAdded(it) }
        "decoration.updated" -> read(ArchiveDecoration.serializer())?.let { Kind.DecorationUpdated(it) }
        "decoration.removed" -> read(DecorationRef.serializer())?.let { Kind.DecorationRemoved(it.decorationId) }
        "collaboration.closed" -> Kind.CollaborationClosed
        "editor.joined" -> read(Collaborator.serializer())?.let { Kind.EditorJoined(it) }
        "editor.left" -> read(UserRef.serializer())?.let { Kind.EditorLeft(it.userId) }
        else -> null
      }
      kind?.let { ArchiveRealtimeEvent(it, actor) }
    } catch (_: Exception) {
      null
    }

    private fun JsonElement?.orNull(): JsonElement? = this?.takeUnless { it is JsonNull }
  }
}

class ArchiveRealtime(
  private val archiveId: Long,
  private val token: suspend () -> String? = { Api.auth.accessToken() },
) {
  enum class State {
    /** 연결 안 함 (함께 편집하지 않거나 화면을 떠남) */
    IDLE,
    CONNECTING,
    LIVE,
    /** 끊겨서 다시 붙는 중 */
    RECONNECTING,
    /** 붙을 수 없음 — 토큰 없음(개발용) · 권한 없음 · 공동 편집 종료 */
    UNAVAILABLE,
  }

  var state by mutableStateOf(State.IDLE)
    private set
  /** 지금 접속한 사람 (userId 기준 한 번씩) */
  var activeEditors by mutableStateOf<List<Collaborator>>(emptyList())
    private set

  /** 알림을 받으면 */
  var onEvent: ((ArchiveRealtimeEvent) -> Unit)? = null
  /** 다시 붙기 직전 — 아카이브를 통째로 다시 받아요 */
  var onResync: (suspend () -> Unit)? = null

  private var job: Job? = null

  // 시작 · 끝

  fun start(scope: CoroutineScope) {
    if (job?.isActive == true) return
    job = scope.launch { run() }
  }

  fun stop() {
    job?.cancel()
    job = null
    state = State.IDLE
    activeEditors = emptyList()
  }

  // 연결 고리

  private suspend fun run() {
    var attempt = 0
    while (currentCoroutineContext().isActive) {
      state = if (attempt == 0) State.CONNECTING else State.RECONNECTING
      try {
        connectAndListen(resync = attempt > 0)
        // 서버가 닫음 → 다시 붙어요
      } catch (_: RealtimeStop) {
        state = State.UNAVAILABLE
        activeEditors = emptyList()
        return
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
      }
      activeEditors = emptyList()
      attempt += 1
      delay(retryDelaySeconds(attempt) * 1_000L)
    }
  }

  /** 다시 시도해도 소용없는 경우 */
  private class RealtimeStop : Exception()

  private suspend fun connectAndListen(resync: Boolean) {
    val session = try {
      Api.client.data(ArchiveApi.collaborationSession(archiveId))
    } catch (e: ApiError) {
      // 참여자 아님 · 공동 편집 종료 같은 건 다시 붙어도 안 돼요
      if (e.code in STOP_CODES) throw RealtimeStop()
      throw e
    }
    // 접속 정보를 받으면서 토큰이 새로 발급됐을 수 있어 그 뒤에 꺼내요
    val token = token() ?: throw RealtimeStop()
    if (resync) onResync?.invoke()

    val url = reachableUrl(session.websocketUrl, BuildConfig.API_HOST)
    val socket = StompSocket.open(url)
    try {
      socket.send(StompFrame.connect(URI(url).host ?: "localhost", token))
      // CONNECTED가 올 때까지 (서버가 거절하면 ERROR 프레임 뒤 끊어요)
      while (true) {
        val frame = socket.receive() ?: continue
        if (frame.command == "CONNECTED") break
        if (frame.command == "ERROR") throw RealtimeStop()
      }
      socket.send(StompFrame.subscribe("sub-0", session.topic))
      activeEditors = session.activeEditors.distinctBy { it.userId }
      state = State.LIVE

      coroutineScope {
        val ping = launch {
          while (isActive) {
            delay(PING_INTERVAL_MILLIS)
            socket.send(StompFrame.send("/app/archives/$archiveId/ping"))
          }
        }
        try {
          while (true) {
            val frame = socket.receive() ?: continue
            when (frame.command) {
              "MESSAGE" -> ArchiveRealtimeEvent.decode(frame.body)?.let(::handle)
              // 구독 거절(권한 없음 등) — 다시 붙어 봐요. 권한이 정말 없으면 session 단계에서 멈춰요
              "ERROR" -> throw IOException("STOMP ERROR")
            }
          }
        } finally {
          ping.cancel()
        }
      }
    } finally {
      socket.close()
    }
  }

  private fun handle(event: ArchiveRealtimeEvent) {
    when (val kind = event.kind) {
      is ArchiveRealtimeEvent.Kind.EditorJoined ->
        activeEditors = activeEditors.filterNot { it.userId == kind.editor.userId } + kind.editor
      is ArchiveRealtimeEvent.Kind.EditorLeft ->
        activeEditors = activeEditors.filterNot { it.userId == kind.userId }
      else -> Unit
    }
    onEvent?.invoke(event)
  }

  companion object {
    private const val PING_INTERVAL_MILLIS = 30_000L

    private val STOP_CODES = setOf(
      ApiErrorCode.COLLABORATION_CLOSED,
      ApiErrorCode.NOT_COLLABORATOR,
      ApiErrorCode.NOT_RESOURCE_OWNER,
      ApiErrorCode.ARCHIVE_NOT_FOUND,
    )

    /** 다시 붙기 전 기다리는 초 — 1 · 2 · 4 · 8 · 16 · 30 · 30 … */
    fun retryDelaySeconds(attempt: Int): Int = min(30, 1 shl min(attempt - 1, 5))

    /**
     * 로컬 백엔드는 `ws://localhost:8080/ws`를 알려 주는데, 에뮬레이터에서 localhost는 에뮬레이터 자신이에요.
     * 그럴 땐 API 주소의 호스트(10.0.2.2)로 바꿔 붙어요. 운영 주소는 그대로
     */
    fun reachableUrl(websocketUrl: String, apiHost: String): String {
      val ws = runCatching { URI(websocketUrl) }.getOrNull() ?: return websocketUrl
      if (ws.host != "localhost" && ws.host != "127.0.0.1") return websocketUrl
      val api = runCatching { URI(apiHost) }.getOrNull()?.host ?: return websocketUrl
      return URI(ws.scheme, ws.userInfo, api, ws.port, ws.path, ws.query, ws.fragment).toString()
    }
  }
}

// STOMP 1.2 프레임

data class StompFrame(val command: String, val headers: Map<String, String>, val body: String) {
  companion object {
    /** "COMMAND\nkey:value\n\nbody\u0000" → 프레임. 하트비트(줄바꿈만)면 null */
    fun parse(raw: String): StompFrame? {
      val lines = raw.replace("\u0000", "").replace("\r\n", "\n").split("\n")
      val first = lines.indexOfFirst { it.isNotBlank() }
      if (first < 0) return null
      val headers = mutableMapOf<String, String>()
      var index = first + 1
      while (index < lines.size && lines[index].isNotEmpty()) {
        val line = lines[index]
        val colon = line.indexOf(':')
        if (colon > 0) headers.putIfAbsent(line.substring(0, colon), line.substring(colon + 1))
        index += 1
      }
      val body = if (index + 1 < lines.size) lines.subList(index + 1, lines.size).joinToString("\n") else ""
      return StompFrame(lines[first].trim(), headers, body)
    }

    fun connect(host: String, token: String) =
      "CONNECT\naccept-version:1.2\nhost:$host\nheart-beat:0,0\nAuthorization:Bearer $token\n\n\u0000"

    fun subscribe(id: String, destination: String) = "SUBSCRIBE\nid:$id\ndestination:$destination\n\n\u0000"

    fun send(destination: String) = "SEND\ndestination:$destination\ncontent-length:0\n\n\u0000"
  }
}

/** OkHttp 웹소켓을 코루틴으로 — 받은 글자는 차례로 꺼내 쓰고, 끊기면 [receive]가 예외를 던져요 */
private class StompSocket private constructor() : WebSocketListener() {
  private val incoming = Channel<String>(Channel.UNLIMITED)
  private lateinit var socket: WebSocket

  suspend fun receive(): StompFrame? = StompFrame.parse(incoming.receive())

  fun send(text: String) {
    if (!socket.send(text)) throw IOException("웹소켓이 닫혔어요")
  }

  fun close() {
    socket.close(1000, null)
    incoming.close()
  }

  override fun onMessage(webSocket: WebSocket, text: String) {
    incoming.trySend(text)
  }

  override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
    incoming.close(IOException("웹소켓 닫힘 $code"))
  }

  override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
    incoming.close(IOException("웹소켓 끊김", t))
  }

  companion object {
    private val client by lazy { OkHttpClient.Builder().readTimeout(java.time.Duration.ZERO).build() }

    fun open(url: String): StompSocket {
      val listener = StompSocket()
      listener.socket = client.newWebSocket(Request.Builder().url(url).build(), listener)
      return listener
    }
  }
}
