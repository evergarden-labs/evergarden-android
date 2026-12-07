package com.ysj.evergarden.network

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * 서버와 주고받는 날짜 형식 (iOS `APIDateCoding.swift`와 같은 규칙).
 *
 * 백엔드(Spring, 서버 시간대 Asia/Seoul)는 시간대 표시 없이 보내요.
 * - date-time (LocalDateTime): "2026-12-02T19:44:12" 또는 소수 초가 붙은 값 → [Instant] (KST로 해석)
 * - date      (LocalDate):     "2026-12-19"                               → [LocalDate]
 *
 * 날짜만 있는 값(여행 시작일, 타임캡슐 여는 날 등)은 시각 · 시간대가 끼면 하루가 밀리는 사고가 나서
 * [Instant]가 아니라 [LocalDate]로 받아요.
 */
object ApiDateCoding {
  /** 서버 기준 시간대 */
  val zone: ZoneId = ZoneId.of("Asia/Seoul")

  private val localFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
  private val zoneSuffix = Regex("""(Z|[+-]\d{2}:?\d{2})$""")

  /** "2026-12-02T19:44:12", 소수 초, 초가 빠진 값("…T14:20"), 시간대가 붙은 ISO 8601을 모두 읽어요. */
  fun parseDateTime(text: String): Instant? = runCatching {
    if (zoneSuffix.containsMatchIn(text)) {
      OffsetDateTime.parse(text).toInstant()
    } else {
      // ISO_LOCAL_DATE_TIME은 초 생략 · 소수 초 자릿수가 들쭉날쭉한 값도 읽어요
      LocalDateTime.parse(text).atZone(zone).toInstant()
    }
  }.getOrNull()

  /** 보낼 때는 시간대 없이 KST 벽시계 값으로 (서버가 LocalDateTime으로 받아요) */
  fun formatDateTime(instant: Instant): String = localFormatter.format(instant.atZone(zone))

  /** 한국 시간 기준으로 그 순간이 속한 날짜 */
  fun dateOf(instant: Instant): LocalDate = instant.atZone(zone).toLocalDate()
}

/** date-time 필드에 붙여요: `@Serializable(with = ServerDateTimeSerializer::class) val createdAt: Instant` */
object ServerDateTimeSerializer : KSerializer<Instant> {
  override val descriptor = PrimitiveSerialDescriptor("ServerDateTime", PrimitiveKind.STRING)

  override fun deserialize(decoder: Decoder): Instant {
    val text = decoder.decodeString()
    return ApiDateCoding.parseDateTime(text) ?: throw SerializationException("날짜 형식을 읽을 수 없어요: $text")
  }

  override fun serialize(encoder: Encoder, value: Instant) {
    encoder.encodeString(ApiDateCoding.formatDateTime(value))
  }
}

/** date 필드에 붙여요: `@Serializable(with = ServerDateSerializer::class) val startDate: LocalDate` */
object ServerDateSerializer : KSerializer<LocalDate> {
  override val descriptor = PrimitiveSerialDescriptor("ServerDate", PrimitiveKind.STRING)

  override fun deserialize(decoder: Decoder): LocalDate {
    val text = decoder.decodeString()
    return runCatching { LocalDate.parse(text) }.getOrElse {
      throw SerializationException("날짜 형식을 읽을 수 없어요: $text")
    }
  }

  override fun serialize(encoder: Encoder, value: LocalDate) {
    encoder.encodeString(value.toString())
  }
}
