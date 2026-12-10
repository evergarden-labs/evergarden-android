package com.ysj.evergarden.ui.tabs

import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import com.ysj.evergarden.ui.archive.ArchiveListScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ysj.evergarden.notification.NotificationApi
import com.ysj.evergarden.notification.UnreadNotifications
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import com.ysj.evergarden.capsule.CapsuleUnlockWatcher
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.garden.GardenScreen
import com.ysj.evergarden.ui.capsule.TimeCapsuleListScreen
import com.ysj.evergarden.ui.capsule.openCapsuleDetail
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.ysj.evergarden.designsystem.EverGardenTheme
import com.ysj.evergarden.ui.community.CommunityFeedScreen
import com.ysj.evergarden.ui.my.MyMenuScreen
import kotlinx.coroutines.flow.MutableStateFlow
import com.ysj.evergarden.ui.planner.PlannerListScreen

/**
 * 하단 탭 6칸과 각 탭 화면 (iOS `ContentView.swift`).
 * 1차에서 플래너 · 지도 · 정원 · 커뮤니티 화면이 하나씩 이 자리를 채워요.
 */
@Composable
fun MainTabsScreen() {
  // 탭 선택은 화면을 돌리거나 앱이 잠깐 정리됐다 돌아와도 유지돼요
  var selected by rememberSaveable { mutableStateOf(GardenTab.GARDEN) }
  // 쌓인 화면에서 탭을 바꿔 달라고 하면 (좋아요한 게시물 → '커뮤니티 둘러보기')
  // (탭 화면이 잠깐 가려져 있어도 잃지 않게, 다시 보일 때 받아요)
  LaunchedEffect(Unit) {
    TabRequests.pending.collect { tab ->
      if (tab != null) {
        selected = tab
        TabRequests.pending.value = null
      }
    }
  }

  // 탭 화면이 보일 때마다 (앱이 다시 앞으로 오거나 쌓인 화면에서 돌아올 때) 안 읽은 알림 개수를 새로 받아요
  // 지금 자리에서 열린 위치 캡슐이 있으면 알려 줘요 (서버가 알림도 만들어요, 5분에 한 번까지)
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()
  LifecycleResumeEffect(Unit) {
    val job = scope.launch {
      UnreadNotifications.refresh()
      val unlocked = CapsuleUnlockWatcher.checkNearby(context)
      val first = unlocked.firstOrNull() ?: return@launch
      UnreadNotifications.refresh()
      val message = if (unlocked.size == 1) "'${first.title}' 캡슐을 열 수 있어요" else "캡슐 ${unlocked.size}개를 열 수 있어요"
      toast.show(message, actionTitle = "보러 가기", durationMillis = 5_000) {
        if (unlocked.size == 1) openCapsuleDetail(backStack, first.capsuleId) else selected = GardenTab.TIME_CAPSULE
      }
    }
    onPauseOrDispose { job.cancel() }
  }
  val unread by UnreadNotifications.count.collectAsState()
  val badges = NotificationApi.badgeText(unread)?.let { mapOf(GardenTab.MY_MENU to it) } ?: emptyMap()

  // 탭 바 실제 높이 — 시스템 내비게이션(버튼 3개 · 제스처)에 따라 폰마다 달라요
  val density = LocalDensity.current
  var tabBarHeight by remember { mutableStateOf<Dp?>(null) }
  Box(modifier = Modifier.fillMaxSize()) {
    CompositionLocalProvider(LocalTabBarHeight provides (tabBarHeight ?: DefaultTabBarHeight)) {
    when (selected) {
      GardenTab.GARDEN -> GardenScreen()
      GardenTab.ARCHIVE -> ArchiveListScreen()
      GardenTab.PLANNER -> PlannerListScreen()
      GardenTab.TIME_CAPSULE -> TimeCapsuleListScreen()
      GardenTab.COMMUNITY -> CommunityFeedScreen()
      GardenTab.MY_MENU -> MyMenuScreen(onSelectTab = { selected = it })
    }
    }

    EGBottomBar(
      selected = selected,
      onSelect = { selected = it },
      badges = badges,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .onSizeChanged { tabBarHeight = with(density) { it.height.toDp() } },
    )
    EGToastHost(toast)
  }
}

/**
 * 탭 화면 위에 쌓인 화면이 탭을 바꿀 때 (iOS `selectTab` 환경값). 쌓인 화면을 닫는 건 부르는 쪽이 해요
 */
object TabRequests {
  internal val pending = MutableStateFlow<GardenTab?>(null)

  fun select(tab: GardenTab) { pending.value = tab }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun MainTabsPreview() {
  EverGardenTheme { MainTabsScreen() }
}
