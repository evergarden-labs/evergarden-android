package com.ysj.evergarden.capsule

import android.content.Context
import com.ysj.evergarden.network.Api
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 앱을 켤 때 · 다시 앞으로 올 때 위치 캡슐이 열렸는지 봐요 (iOS `CapsuleUnlockWatcher`, TC-04 · ADR-026)
 * - 백그라운드 위치는 쓰지 않아요. 앱을 연 그 자리에서 한 번만 확인해요
 * - 봉인 중인 위치 캡슐이 있을 때만, 위치 권한을 이미 받았을 때만 (켜자마자 권한을 묻지 않아요)
 * - 너무 자주 묻지 않게 5분에 한 번까지
 * - 새로 열린 캡슐이 있으면 서버가 CAPSULE_UNLOCK 알림을 만들어요
 */
object CapsuleUnlockWatcher {
  private const val MIN_INTERVAL_MS = 5 * 60 * 1000L
  private const val MAX_PAGES = 5

  private val _revision = MutableStateFlow(0)
  /** 확인해서 새로 열린 캡슐이 있을 때마다 올라가요 — 목록이 보고 다시 불러와요 */
  val revision: StateFlow<Int> = _revision.asStateFlow()

  private var lastCheck: Long? = null
  private var checking = false

  /** 새로 열 수 있게 된 캡슐 (없거나 확인을 건너뛰면 빈 목록) */
  suspend fun checkNearby(context: Context, now: Long = System.currentTimeMillis()): List<TimeCapsuleSummary> {
    if (checking) return emptyList()
    lastCheck?.let { if (now - it < MIN_INTERVAL_MS) return emptyList() }
    // 켜자마자 권한 창을 띄우지 않아요. 허용해 둔 사람만
    if (!CurrentLocation.hasPermission(context)) return emptyList()
    checking = true
    lastCheck = now
    return try {
      if (!hasSealedLocationCapsule()) return emptyList()
      val here = CurrentLocation.fetch(context)
      val unlocked = Api.client.data(TimeCapsuleApi.unlockCheck(here.latitude, here.longitude))
      if (unlocked.isNotEmpty()) _revision.value += 1
      unlocked
    } catch (e: CancellationException) {
      lastCheck = null
      throw e
    } catch (e: Exception) {
      // 조용히 넘어가요. 다음에 앱을 열 때 다시 봐요
      lastCheck = null
      emptyList()
    } finally {
      checking = false
    }
  }

  /** 로그아웃 · 탈퇴하면 다음 사람을 위해 처음부터 */
  fun clear() {
    lastCheck = null
  }

  private suspend fun hasSealedLocationCapsule(): Boolean {
    var cursor: String? = null
    repeat(MAX_PAGES) {
      val page = Api.client.cursorPage(TimeCapsuleApi.capsules(cursor))
      if (page.items.any { it.unlockType == CapsuleUnlockType.LOCATION && it.status == TimeCapsuleStatus.SEALED }) return true
      val next = page.meta.nextCursor
      if (!page.meta.hasNext || next == null) return false
      cursor = next
    }
    return false
  }
}
