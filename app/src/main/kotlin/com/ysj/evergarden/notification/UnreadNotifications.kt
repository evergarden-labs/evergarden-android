package com.ysj.evergarden.notification

import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 안 읽은 알림 개수 (NOTI-06, iOS `UnreadNotifications.swift`). 마이 메뉴 종 버튼 · MY MENU 탭 배지가 같이 봐요.
 * - 탭 화면이 보일 때 (앱이 켜지거나 다시 앞으로 올 때, 쌓인 화면에서 돌아올 때) 서버에서 새로 받아요 — 푸시가 없어서
 * - 알림 화면에서 읽으면 바로 줄여서, 서버를 다시 부르지 않아도 배지가 맞아요
 */
object UnreadNotifications {
  private val _count = MutableStateFlow(0)
  val count: StateFlow<Int> = _count.asStateFlow()

  /** 서버에서 다시 받기. 실패하면 이전 숫자를 그대로 둬요 (배지 하나 때문에 오류를 띄우지 않아요) */
  suspend fun refresh() {
    try {
      set(Api.client.data(NotificationApi.unreadCount()).unreadCount)
    } catch (_: ApiError) {
    }
  }

  /** 서버가 알려 준 숫자로 맞추기 (모두 읽음 뒤 등) */
  fun set(value: Int) {
    _count.value = maxOf(0, value)
  }

  /** 하나 읽음 */
  fun decrement() {
    _count.value = maxOf(0, _count.value - 1)
  }

  /** 로그아웃 · 탈퇴 때 비워요 */
  fun clear() {
    _count.value = 0
  }
}
