package com.ysj.evergarden.network

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApiDateCodingTest {
  @Test fun `시간대 없는 값은 KST로 읽는다`() {
    assertEquals(Instant.parse("2026-12-02T10:44:12Z"), ApiDateCoding.parseDateTime("2026-12-02T19:44:12"))
  }

  @Test fun `초가 빠진 값도 읽는다`() {
    // Java LocalDateTime.toString()은 초가 0이면 초를 빼요 (오류 details 등)
    assertEquals(Instant.parse("2026-11-20T05:20:00Z"), ApiDateCoding.parseDateTime("2026-11-20T14:20"))
  }

  @Test fun `소수 초 자릿수가 달라도 읽는다`() {
    assertEquals(Instant.parse("2026-12-02T10:44:12.5Z"), ApiDateCoding.parseDateTime("2026-12-02T19:44:12.5"))
    assertEquals(Instant.parse("2026-12-02T10:44:12.123456Z"), ApiDateCoding.parseDateTime("2026-12-02T19:44:12.123456"))
  }

  @Test fun `시간대가 붙어 있으면 그대로 따른다`() {
    assertEquals(Instant.parse("2026-12-02T19:44:12Z"), ApiDateCoding.parseDateTime("2026-12-02T19:44:12Z"))
    assertEquals(Instant.parse("2026-12-02T10:44:12Z"), ApiDateCoding.parseDateTime("2026-12-02T19:44:12+09:00"))
  }

  @Test fun `못 읽는 값은 null`() {
    assertNull(ApiDateCoding.parseDateTime("어제"))
  }

  @Test fun `보낼 때는 시간대 없이 KST 벽시계 값`() {
    assertEquals("2026-12-02T19:44:12", ApiDateCoding.formatDateTime(Instant.parse("2026-12-02T10:44:12.9Z")))
  }

  @Test fun `자정 직전 UTC 순간도 한국 날짜로 센다`() {
    // UTC 12-01 15:30 = KST 12-02 00:30 → 날짜는 12-02
    assertEquals(LocalDate.of(2026, 12, 2), ApiDateCoding.dateOf(Instant.parse("2026-12-01T15:30:00Z")))
  }
}
