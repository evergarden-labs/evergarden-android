package com.ysj.evergarden.network

import kotlinx.serialization.Serializable

/*
 * 서버 응답 봉투 (evergardenapi.yaml §1, ADR-008 · ADR-009, iOS `APIEnvelope.swift`)
 *
 * 성공: { "data": ..., "meta": ... }   — 본문이 없어도 204 대신 200 + data: null
 * 실패: { "error": { "code", "message", "details" } }   → ApiError.kt
 */

/** 성공 응답 봉투. `meta`가 없는 응답은 `Meta`에 [EmptyMeta]를 써요. */
data class ApiEnvelope<Payload, Meta>(val data: Payload, val meta: Meta?)

/** `meta: null`인 응답 · `data: null`인 응답(삭제, 읽음 처리 등)에 써요. */
@Serializable
object EmptyMeta

/** 번호 방식 목록 — 일정 목록, 좋아요 목록, 알림 목록. `page`는 1부터 (ADR-011) */
@Serializable
data class PageMeta(
  val page: Int,
  val size: Int,
  val totalElements: Int,
  val totalPages: Int,
) {
  val hasNext: Boolean get() = page < totalPages
}

/** 커서 방식 목록 — 아카이브, 타임캡슐, 커뮤니티 피드 (무한 스크롤, ADR-058). `nextCursor`는 해석하지 않고 그대로 돌려보내요. */
@Serializable
data class CursorMeta(
  val nextCursor: String? = null,
  val hasNext: Boolean,
)

/** 번호 방식 목록 한 페이지 */
data class Page<Item>(val items: List<Item>, val meta: PageMeta)

/** 커서 방식 목록 한 묶음 */
data class CursorPage<Item>(val items: List<Item>, val meta: CursorMeta)

object PageSize {
  /** 서버 기본값 */
  const val DEFAULT = 20
  /** 서버 최댓값 */
  const val MAX = 50
}
