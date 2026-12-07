package com.ysj.evergarden.network

import com.ysj.evergarden.network.auth.AuthEvent
import com.ysj.evergarden.network.auth.AuthSession
import com.ysj.evergarden.network.auth.InMemoryTokenStore
import com.ysj.evergarden.network.auth.TokenPair
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class ApiClientTest {
  private lateinit var server: MockWebServer

  @Serializable
  data class Trip(
    val tripId: Long,
    val title: String,
    @Serializable(with = ServerDateSerializer::class) val startDate: LocalDate,
    @Serializable(with = ServerDateTimeSerializer::class) val createdAt: Instant,
  )

  @Serializable
  data class Blocked(val reason: String)

  @Before fun setUp() {
    server = MockWebServer().apply { start() }
  }

  @After fun tearDown() {
    server.shutdown()
  }

  private fun json(code: Int, body: String) = MockResponse().setResponseCode(code).setBody(body)
    .setHeader("Content-Type", "application/json")

  private fun client(auth: AuthSession? = null) = ApiClient(server.url("/").toString(), authenticator = auth)

  @Test fun `성공 봉투에서 data와 날짜를 읽는다`() = runBlocking {
    server.enqueue(json(200, """{"data":{"tripId":7,"title":"부산","startDate":"2026-12-19","createdAt":"2026-12-02T19:44:12.123456","extra":1},"meta":null}"""))

    val trip = client().data(ApiRequest.of<Trip>(HttpMethod.GET, "/trips/7", requiresAuth = false))

    assertEquals(7L, trip.tripId)
    assertEquals(LocalDate.of(2026, 12, 19), trip.startDate)
    // 시간대 없는 값은 KST로 — UTC로는 10:44:12
    assertEquals(Instant.parse("2026-12-02T10:44:12.123456Z"), trip.createdAt)
    assertEquals("/trips/7", server.takeRequest().path)
  }

  @Test fun `번호 방식 목록은 meta까지 읽는다`() = runBlocking {
    server.enqueue(json(200, """{"data":[],"meta":{"page":1,"size":20,"totalElements":0,"totalPages":0}}"""))

    val page = client().page(ApiRequest.page<Trip>("/trips", Query.page(1)))

    assertEquals(0, page.items.size)
    assertEquals(false, page.meta.hasNext)
    assertEquals("/trips?page=1&size=20", server.takeRequest().path)
  }

  @Test fun `data가 null인 응답도 성공으로 본다`() = runBlocking {
    server.enqueue(json(200, """{"data":null,"meta":null}"""))
    client().execute(ApiRequest.execute(HttpMethod.DELETE, "/trips/7", requiresAuth = false))
    assertEquals("DELETE", server.takeRequest().method)
  }

  @Test fun `오류 봉투는 코드 · 문장 · 필드 오류로 바뀐다`() = runBlocking {
    server.enqueue(json(400, """{"error":{"code":"INVALID_REQUEST","message":"요청 값을 확인해 주세요.","details":{"fields":[{"field":"title","reason":"must not be blank"}]}}}"""))
    try {
      client().data(ApiRequest.of<Trip>(HttpMethod.POST, "/trips", requiresAuth = false))
      fail("오류가 나야 해요")
    } catch (error: ApiError) {
      assertEquals(ApiError.Kind.INVALID_INPUT, error.kind)
      assertEquals(ApiErrorCode.INVALID_REQUEST, error.code)
      assertEquals("요청 값을 확인해 주세요.", error.userMessage)
      assertEquals(mapOf("title" to "must not be blank"), error.fieldErrors)
    }
  }

  @Test fun `봉투가 아닌 오류 응답은 InvalidResponse`() = runBlocking {
    server.enqueue(MockResponse().setResponseCode(502).setBody("<html>Bad Gateway</html>"))
    try {
      client().data(ApiRequest.of<Trip>(HttpMethod.GET, "/trips/1", requiresAuth = false))
      fail("오류가 나야 해요")
    } catch (error: ApiError.InvalidResponse) {
      assertEquals(502, error.status)
    }
  }

  @Test fun `쿼리 값의 더하기 기호는 그대로 전달된다`() = runBlocking {
    server.enqueue(json(200, """{"data":[],"meta":{"page":1,"size":20,"totalElements":0,"totalPages":0}}"""))
    client().page(ApiRequest.page<Trip>("/places", Query.optional("keyword" to "a+b 카페")))
    val path = server.takeRequest().requestUrl!!
    assertEquals("a+b 카페", path.queryParameter("keyword"))
  }

  @Test fun `만료된 토큰은 동시에 여러 요청이 와도 한 번만 재발급하고 다시 보낸다`() = runBlocking {
    val refreshCount = AtomicInteger()
    server.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse = when {
        request.path == "/auth/token/refresh" -> {
          refreshCount.incrementAndGet()
          Thread.sleep(200) // 재발급이 걸리는 동안 다른 요청들이 몰려와요
          json(200, """{"data":{"accessToken":"new-access","refreshToken":"new-refresh"},"meta":null}""")
        }
        request.getHeader("Authorization") == "Bearer new-access" ->
          json(200, """{"data":{"tripId":1,"title":"t","startDate":"2026-01-01","createdAt":"2026-01-01T00:00:00"},"meta":null}""")
        else -> json(401, """{"error":{"code":"TOKEN_EXPIRED","message":"만료","details":null}}""")
      }
    }
    val store = InMemoryTokenStore(TokenPair("old-access", "old-refresh"))
    val auth = AuthSession(store, client())
    val api = client(auth)

    val results = (1..5).map { async { api.data(ApiRequest.of<Trip>(HttpMethod.GET, "/trips/1")) } }.awaitAll()

    assertEquals(5, results.size)
    assertEquals(1, refreshCount.get())
    assertEquals(TokenPair("new-access", "new-refresh"), store.load())
  }

  @Test fun `재발급까지 거절되면 토큰을 지우고 세션 만료를 한 번 알린다`() = runBlocking {
    server.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse =
        if (request.path == "/auth/token/refresh") {
          json(401, """{"error":{"code":"REFRESH_TOKEN_EXPIRED","message":"다시 로그인해 주세요.","details":null}}""")
        } else {
          json(401, """{"error":{"code":"TOKEN_EXPIRED","message":"만료","details":null}}""")
        }
    }
    val store = InMemoryTokenStore(TokenPair("old-access", "old-refresh"))
    val auth = AuthSession(store, client())
    val event = async { withTimeout(2_000) { auth.events.first() } }
    delay(50) // 구독이 먼저 걸리게

    try {
      client(auth).data(ApiRequest.of<Trip>(HttpMethod.GET, "/trips/1"))
      fail("오류가 나야 해요")
    } catch (error: ApiError.Server) {
      assertEquals(ApiErrorCode.REFRESH_TOKEN_EXPIRED, error.error.code)
    }
    assertNull(store.load())
    assertTrue(event.await() is AuthEvent.SessionExpired)
  }

  @Test fun `차단된 계정은 토큰을 지우고 계정 제한을 알린다`() = runBlocking {
    server.enqueue(json(403, """{"error":{"code":"USER_BLOCKED","message":"이용이 제한된 계정이에요.","details":{"reason":"신고 누적"}}}"""))
    val store = InMemoryTokenStore(TokenPair("a", "r"))
    val auth = AuthSession(store, client())
    val event = async { withTimeout(2_000) { auth.events.first() } }
    delay(50)

    try {
      client(auth).data(ApiRequest.of<Trip>(HttpMethod.GET, "/trips/1"))
      fail("오류가 나야 해요")
    } catch (error: ApiError) {
      assertEquals(ApiError.Kind.FORBIDDEN, error.kind)
    }
    assertNull(store.load())
    val restricted = event.await() as AuthEvent.AccountRestricted
    assertEquals("신고 누적", restricted.error.detailsAs<Blocked>()?.reason)
  }

  @Test fun `서버에 닿지 못하면 Network 오류`() = runBlocking {
    server.shutdown()
    try {
      client().data(ApiRequest.of<Trip>(HttpMethod.GET, "/trips/1", requiresAuth = false))
      fail("오류가 나야 해요")
    } catch (error: ApiError) {
      assertEquals(ApiError.Kind.NETWORK, error.kind)
    }
  }
}
