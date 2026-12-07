package com.ysj.evergarden.network

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.serializer

/** 앱 전체가 쓰는 JSON 설정. 서버가 필드를 새로 붙여도 앱이 깨지지 않게 모르는 키는 무시해요. */
val ApiJson: Json = Json {
  ignoreUnknownKeys = true
  explicitNulls = false
  coerceInputValues = true
}

enum class HttpMethod { GET, POST, PUT, PATCH, DELETE }

/**
 * 요청 하나의 정의 (iOS `APIRequest.swift`). "어디로, 무엇을 보내고, 무엇을 받는가"만 담고 보내는 건 [ApiClient]가 해요.
 *
 * 도메인별 파일에서 이렇게 정의해 두고 써요:
 * ```
 * object TripApi {
 *   fun trips(page: Int) = ApiRequest.page<TripSummary>("/trips", query = Query.page(page))
 *   fun deleteTrip(id: Long) = ApiRequest.execute(HttpMethod.DELETE, "/trips/$id")
 * }
 * val page = ApiClient.shared.page(TripApi.trips(1))
 * ```
 *
 * @property requiresAuth false면 Authorization 헤더를 붙이지 않아요 (로그인, 토큰 재발급 등 `security: []` 오퍼레이션)
 */
class ApiRequest<Payload, Meta>(
  val method: HttpMethod,
  /** baseUrl 뒤에 붙는 경로. 예) "/trips/12/places" */
  val path: String,
  val payloadSerializer: KSerializer<Payload>,
  val metaSerializer: KSerializer<Meta>,
  val query: List<Pair<String, String>> = emptyList(),
  /** JSON으로 보낼 본문 */
  val body: JsonElement? = null,
  val requiresAuth: Boolean = true,
) {
  companion object {
    /** `data`가 [T] 하나인 요청 */
    inline fun <reified T> of(
      method: HttpMethod,
      path: String,
      query: List<Pair<String, String>> = emptyList(),
      body: JsonElement? = null,
      requiresAuth: Boolean = true,
    ) = ApiRequest(method, path, serializer<T>(), EmptyMeta.serializer(), query, body, requiresAuth)

    /** 번호 방식 목록 (`data` 배열 + [PageMeta]) */
    inline fun <reified T> page(path: String, query: List<Pair<String, String>> = emptyList()) =
      ApiRequest(HttpMethod.GET, path, ListSerializer(serializer<T>()), PageMeta.serializer(), query)

    /** 커서 방식 목록 (`data` 배열 + [CursorMeta]) */
    inline fun <reified T> cursor(path: String, query: List<Pair<String, String>> = emptyList()) =
      ApiRequest(HttpMethod.GET, path, ListSerializer(serializer<T>()), CursorMeta.serializer(), query)

    /** 본문이 없는 응답 (`data: null`) — 삭제, 읽음 처리 등 */
    fun execute(
      method: HttpMethod,
      path: String,
      body: JsonElement? = null,
      requiresAuth: Boolean = true,
    ) = ApiRequest(method, path, EmptyMeta.serializer().nullable, EmptyMeta.serializer(), body = body, requiresAuth = requiresAuth)

    /** 보낼 객체를 JSON 본문으로 바꿔요 */
    inline fun <reified B> body(value: B): JsonElement = ApiJson.encodeToJsonElement(value)
  }
}

/** 쿼리 도우미 */
object Query {
  /** 번호 방식 목록 (`page`는 1부터) */
  fun page(page: Int, size: Int = PageSize.DEFAULT) =
    listOf("page" to page.toString(), "size" to minOf(size, PageSize.MAX).toString())

  /** 커서 방식 목록 (첫 페이지는 cursor 없이) */
  fun cursor(cursor: String?, size: Int = PageSize.DEFAULT) = buildList {
    add("size" to minOf(size, PageSize.MAX).toString())
    if (cursor != null) add("cursor" to cursor)
  }

  /** 값이 null이면 빼고 넣어요. 예) `Query.optional("keyword" to keyword, "regionCode" to code)` */
  fun optional(vararg pairs: Pair<String, String?>) =
    pairs.mapNotNull { (name, value) -> value?.let { name to it } }
}
