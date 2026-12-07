package com.ysj.evergarden.ui

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.ysj.evergarden.ui.tabs.MainTabsScreen
import kotlinx.serialization.Serializable

/** 화면 주소. 상세 화면이 생기면 여기에 키를 더해요 (예: `data class TripDetail(val tripId: Long) : NavKey`) */
@Serializable
data object MainTabs : NavKey

/**
 * 앱의 화면 쌓기. 하단 탭은 [MainTabs] 한 화면 안에서 바뀌고, 상세 화면은 그 위로 쌓여요.
 * 로그인 · 온보딩 분기는 그 앞의 [com.ysj.evergarden.app.RootScreen]이 해요.
 */
@Composable
fun MainNavigation() {
  val backStack = rememberNavBackStack(MainTabs)

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider = entryProvider {
      entry<MainTabs> { MainTabsScreen() }
    },
  )
}
