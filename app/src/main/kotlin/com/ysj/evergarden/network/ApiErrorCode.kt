package com.ysj.evergarden.network

import kotlinx.serialization.Serializable

/**
 * 서버 오류 코드 (docs/error-codes.md, 총 57개, iOS `APIErrorCode.swift`)
 * 문서에 없는 코드가 와도 앱이 죽지 않도록 enum이 아니라 문자열을 감싼 값으로 둬요.
 * 화면에서는 `if (error.code == ApiErrorCode.TRIP_NOT_FOUND)`처럼 써요.
 */
@Serializable
@JvmInline
value class ApiErrorCode(val raw: String) {
  override fun toString(): String = raw

  companion object {
    // 400 — 잘못된 요청
    val INVALID_REQUEST = ApiErrorCode("INVALID_REQUEST")
    val INVALID_DATE_RANGE = ApiErrorCode("INVALID_DATE_RANGE")
    val INVALID_SHARE_TARGET = ApiErrorCode("INVALID_SHARE_TARGET")
    val REGION_REQUIRED = ApiErrorCode("REGION_REQUIRED")
    val INVALID_UNLOCK_CONDITION = ApiErrorCode("INVALID_UNLOCK_CONDITION")
    val RESTORE_PERIOD_EXPIRED = ApiErrorCode("RESTORE_PERIOD_EXPIRED")
    val INVALID_MEDIA_FORMAT = ApiErrorCode("INVALID_MEDIA_FORMAT")
    val MEDIA_TOO_LARGE = ApiErrorCode("MEDIA_TOO_LARGE")
    val MEDIA_UPLOAD_INCOMPLETE = ApiErrorCode("MEDIA_UPLOAD_INCOMPLETE")
    val LOCATION_MISMATCH = ApiErrorCode("LOCATION_MISMATCH")
    val LOCATION_ACCURACY_TOO_LOW = ApiErrorCode("LOCATION_ACCURACY_TOO_LOW")
    val REGION_NOT_DETERMINED = ApiErrorCode("REGION_NOT_DETERMINED")

    // 401 — 인증 오류
    val UNAUTHENTICATED = ApiErrorCode("UNAUTHENTICATED")
    val TOKEN_EXPIRED = ApiErrorCode("TOKEN_EXPIRED")
    val TOKEN_INVALID = ApiErrorCode("TOKEN_INVALID")
    val REFRESH_TOKEN_EXPIRED = ApiErrorCode("REFRESH_TOKEN_EXPIRED")
    val SOCIAL_AUTH_FAILED = ApiErrorCode("SOCIAL_AUTH_FAILED")
    val ADMIN_CREDENTIALS_INVALID = ApiErrorCode("ADMIN_CREDENTIALS_INVALID")

    // 403 — 권한 오류
    val FORBIDDEN = ApiErrorCode("FORBIDDEN")
    val NOT_RESOURCE_OWNER = ApiErrorCode("NOT_RESOURCE_OWNER")
    val NOT_COLLABORATOR = ApiErrorCode("NOT_COLLABORATOR")
    val COLLABORATION_CLOSED = ApiErrorCode("COLLABORATION_CLOSED")
    val USER_BLOCKED = ApiErrorCode("USER_BLOCKED")
    val USER_WITHDRAWN = ApiErrorCode("USER_WITHDRAWN")
    val ADMIN_ONLY = ApiErrorCode("ADMIN_ONLY")

    // 404 — 리소스 없음
    val USER_NOT_FOUND = ApiErrorCode("USER_NOT_FOUND")
    val TRIP_NOT_FOUND = ApiErrorCode("TRIP_NOT_FOUND")
    val TRIP_PLACE_NOT_FOUND = ApiErrorCode("TRIP_PLACE_NOT_FOUND")
    val PLACE_NOT_FOUND = ApiErrorCode("PLACE_NOT_FOUND")
    val REGION_NOT_FOUND = ApiErrorCode("REGION_NOT_FOUND")
    val ARCHIVE_NOT_FOUND = ApiErrorCode("ARCHIVE_NOT_FOUND")
    val ARCHIVE_ITEM_NOT_FOUND = ApiErrorCode("ARCHIVE_ITEM_NOT_FOUND")
    val ARCHIVE_DECORATION_NOT_FOUND = ApiErrorCode("ARCHIVE_DECORATION_NOT_FOUND")
    val MEDIA_NOT_FOUND = ApiErrorCode("MEDIA_NOT_FOUND")
    val TIME_CAPSULE_NOT_FOUND = ApiErrorCode("TIME_CAPSULE_NOT_FOUND")
    val POST_NOT_FOUND = ApiErrorCode("POST_NOT_FOUND")
    val COMMENT_NOT_FOUND = ApiErrorCode("COMMENT_NOT_FOUND")
    val REPORT_NOT_FOUND = ApiErrorCode("REPORT_NOT_FOUND")
    val REGION_VISIT_NOT_FOUND = ApiErrorCode("REGION_VISIT_NOT_FOUND")
    val NOTIFICATION_NOT_FOUND = ApiErrorCode("NOTIFICATION_NOT_FOUND")
    val NOT_FOUND = ApiErrorCode("NOT_FOUND")

    // 409 — 중복 요청 · 상태 충돌
    val DUPLICATE_REQUEST = ApiErrorCode("DUPLICATE_REQUEST")
    val ALREADY_LIKED = ApiErrorCode("ALREADY_LIKED")
    val NOT_LIKED = ApiErrorCode("NOT_LIKED")
    val ALREADY_REPORTED = ApiErrorCode("ALREADY_REPORTED")
    val ALREADY_INVITED = ApiErrorCode("ALREADY_INVITED")
    val ALREADY_COLLABORATOR = ApiErrorCode("ALREADY_COLLABORATOR")
    val TRIP_ARCHIVE_ALREADY_LINKED = ApiErrorCode("TRIP_ARCHIVE_ALREADY_LINKED")
    val TRIP_DAYS_HAVE_PLACES = ApiErrorCode("TRIP_DAYS_HAVE_PLACES")
    val SOCIAL_ACCOUNT_ALREADY_LINKED = ApiErrorCode("SOCIAL_ACCOUNT_ALREADY_LINKED")
    val ONBOARDING_ALREADY_COMPLETED = ApiErrorCode("ONBOARDING_ALREADY_COMPLETED")
    val NICKNAME_DUPLICATED = ApiErrorCode("NICKNAME_DUPLICATED")
    val CAPSULE_NOT_UNLOCKABLE = ApiErrorCode("CAPSULE_NOT_UNLOCKABLE")
    val CAPSULE_ALREADY_OPENED = ApiErrorCode("CAPSULE_ALREADY_OPENED")
    val REPORT_ALREADY_REVIEWED = ApiErrorCode("REPORT_ALREADY_REVIEWED")

    // 500 · 503 — 서버 오류
    val INTERNAL_ERROR = ApiErrorCode("INTERNAL_ERROR")
    val TOUR_API_UNAVAILABLE = ApiErrorCode("TOUR_API_UNAVAILABLE")
    /** 캡슐 장소 찾기 — 카카오 로컬이 응답하지 않음 */
    val PLACE_SEARCH_UNAVAILABLE = ApiErrorCode("PLACE_SEARCH_UNAVAILABLE")
  }
}
