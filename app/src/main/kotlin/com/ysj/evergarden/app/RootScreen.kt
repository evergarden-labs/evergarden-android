package com.ysj.evergarden.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.ui.MainNavigation
import com.ysj.evergarden.ui.auth.AccountNoticeScreen
import com.ysj.evergarden.ui.auth.LoginScreen
import com.ysj.evergarden.ui.auth.OnboardingScreen

/**
 * 로그인 상태에 따라 첫 화면을 고르는 뿌리 화면 (iOS `RootView.swift`).
 * 확인 중 → 바탕색만 / 로그아웃 → 로그인 / 계정 안내 / 온보딩 / 탭 화면
 */
@Composable
fun RootScreen(debugScreen: String? = null) {
  val phase by AppSession.phase.collectAsStateWithLifecycle()

  LaunchedEffect(Unit) { AppSession.bootstrap(debugScreen) }

  AnimatedContent(
    targetState = phase,
    transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(250)) },
    // 같은 종류의 화면끼리는(예: 안내 → 다른 안내) 화면을 새로 만들지 않고 내용만 바뀌게
    contentKey = { it.screenKey },
    label = "root",
  ) { current ->
    when (current) {
      AppSession.Phase.Launching -> Box(Modifier.fillMaxSize().background(EG.background))
      AppSession.Phase.SignedOut -> LoginScreen()
      is AppSession.Phase.Notice -> AccountNoticeScreen(current.notice)
      is AppSession.Phase.SignedIn ->
        if (current.needsOnboarding) OnboardingScreen() else MainNavigation()
    }
  }
}

private val AppSession.Phase.screenKey: String
  get() = when (this) {
    AppSession.Phase.Launching -> "launching"
    AppSession.Phase.SignedOut -> "login"
    is AppSession.Phase.Notice -> "notice"
    is AppSession.Phase.SignedIn -> if (needsOnboarding) "onboarding" else "main"
  }
