package com.ysj.evergarden.network

import java.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * 서버가 보낸 오류 본문 (`error` 안쪽, docs/error-codes.md §1, iOS `APIError.swift`)
 * - `message`는 사용자에게 그대로 보여줘도 되는 한국어 문장이에요.
 * - `413` · `415`는 쓰지 않고 `400`으로 와요. 원인은 `code`로 구분해요 (ADR-014).
 */
@Serializable
data class ServerError(
  val code: ApiErrorCode,
  val message: String,
  val details: JsonElement? = null,
) {
  /** 검증 실패(`INVALID_REQUEST`)의 필드별 사유 */
  @Serializable
  data class FieldError(val field: String, val reason: String)

  /** `details.fields[]` — 형태가 고정된 유일한 details */
  val fieldErrors: List<FieldError>
    get() {
      val fields = (details as? JsonObject)?.get("fields") ?: return emptyList()
      return runCatching { ApiJson.decodeFromJsonElement<List<FieldError>>(fields) }.getOrDefault(emptyList())
    }

  /** 코드별 details를 원하는 모양으로 꺼내요. 예) `USER_BLOCKED` → `details.reason` */
  inline fun <reified T> detailsAs(): T? {
    val value = details ?: return null
    if (value is JsonNull) return null
    return runCatching { ApiJson.decodeFromJsonElement<T>(value) }.getOrNull()
  }
}

/** 오류 봉투 전체 `{ "error": ... }` */
@Serializable
data class ServerErrorEnvelope(val error: ServerError)

/** API 요청이 실패하면 항상 이걸 던져요. */
sealed class ApiError(message: String? = null, cause: Throwable? = null) : Exception(message, cause) {
  /** 서버가 오류 봉투로 답함 (400 · 401 · 403 · 404 · 409 · 500 · 503) */
  class Server(val status: Int, val error: ServerError) : ApiError("$status ${error.code}: ${error.message}")

  /** 서버에 닿지 못함 — 오프라인, 시간 초과, 연결 실패 (COMMON-07, 앱에서 판단) */
  class Network(cause: IOException) : ApiError(cause.message, cause)

  /** 성공 응답이었지만 모양이 예상과 달라 해석하지 못함 */
  class Decoding(detail: String) : ApiError(detail)

  /** 봉투 형식이 아닌 응답 (게이트웨이 HTML 오류 등) */
  class InvalidResponse(val status: Int) : ApiError("invalid response $status")

  /** 화면을 어떻게 바꿀지 고르는 분류 (디자인 '공통 오류 · 빈 화면') */
  enum class Kind {
    /** 인터넷 연결 끊김 → 전체 화면 '다시 시도', 작성 중인 글은 지우지 않음 */
    NETWORK,
    /** 401 → TOKEN_EXPIRED는 조용히 재발급, 그 외는 '세션 만료' 안내 */
    UNAUTHORIZED,
    /** 403 → '볼 수 없는 페이지예요'. 차단 · 탈퇴는 계정 안내 화면 */
    FORBIDDEN,
    /** 404 → '찾을 수 없어요' */
    NOT_FOUND,
    /** 400 → 입력칸 아래 빨간 문구 (화면 전체를 바꾸지 않음) */
    INVALID_INPUT,
    /** 409 → 짧게 토스트, 화면은 최신 상태로 */
    CONFLICT,
    /** 503 TOUR_API_UNAVAILABLE → '관광 정보를 잠깐 못 불러와요' */
    EXTERNAL_UNAVAILABLE,
    /** 500, 해석 실패 등 → '잠시 문제가 생겼어요' */
    SERVER,
  }

  val kind: Kind
    get() = when (this) {
      is Network -> Kind.NETWORK
      is Decoding, is InvalidResponse -> Kind.SERVER
      is Server -> when (status) {
        400 -> Kind.INVALID_INPUT
        401 -> Kind.UNAUTHORIZED
        403 -> Kind.FORBIDDEN
        404 -> Kind.NOT_FOUND
        409 -> Kind.CONFLICT
        503 -> if (error.code == ApiErrorCode.TOUR_API_UNAVAILABLE) Kind.EXTERNAL_UNAVAILABLE else Kind.SERVER
        else -> Kind.SERVER
      }
    }

  /** 서버 오류 코드. 서버에 닿지 못했거나 봉투가 아니면 null */
  val code: ApiErrorCode? get() = (this as? Server)?.error?.code

  /** 입력칸별 오류 문구 `필드 이름 → 사유` */
  val fieldErrors: Map<String, String>
    get() = (this as? Server)?.error?.fieldErrors
      ?.distinctBy { it.field }
      ?.associate { it.field to it.reason }
      .orEmpty()

  /** 사용자에게 보여줄 문장. 서버 문장이 있으면 그대로, 없으면 디자인의 공통 문구 */
  val userMessage: String
    get() = when (this) {
      is Server -> error.message
      is Network -> "인터넷 연결이 끊겼어요. 와이파이나 데이터를 확인하고 다시 시도해 주세요."
      is Decoding, is InvalidResponse -> "잠시 문제가 생겼어요. 잠시 후 다시 시도해 주세요."
    }
}
