package com.ysj.evergarden.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * 토스트 (디자인 '모달 · 시트 · 토스트 틀' ⑤, iOS `EGToast.swift`)
 * 짧은 결과 알림. 화면 아래에 3초 동안 보였다가 사라져요.
 *
 * ```
 * val toast = rememberEGToastState()
 * Box { ...; EGToastHost(toast, bottomInset = 24.dp) }
 * toast.show("일정에 추가했어요")
 * ```
 */
@Stable
class EGToastState {
  /** 지금 보이는 문구 (같은 문구를 연달아 보여도 다시 3초 세도록 번호를 같이 둬요) */
  internal var current by mutableStateOf<Pair<Long, String>?>(null)
  private var serial = 0L

  fun show(message: String) {
    current = (++serial) to message
  }
}

@Composable
fun rememberEGToastState() = remember { EGToastState() }

/** 화면 맨 위 Box 안 마지막에 두세요. 키보드가 올라오면 그 위로 떠요 */
@Composable
fun BoxScope.EGToastHost(state: EGToastState, bottomInset: Dp = 108.dp, durationMillis: Long = 3_000) {
  val current = state.current
  var visible by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(current?.first) {
    val shown = current ?: return@LaunchedEffect
    visible = shown.second
    delay(durationMillis)
    // 그사이 새 토스트가 왔으면 그건 지우지 않음
    if (state.current?.first == shown.first) state.current = null
  }

  AnimatedVisibility(
    visible = current != null,
    enter = slideInVertically { it } + fadeIn(),
    exit = slideOutVertically { it } + fadeOut(),
    modifier = Modifier
      .align(Alignment.BottomCenter)
      .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
      .padding(start = 16.dp, end = 16.dp, bottom = bottomInset),
  ) {
    Box(
      Modifier
        .fillMaxWidth()
        .shadow(10.dp, RoundedCornerShape(16.dp), ambientColor = EG.softShadow, spotColor = EG.softShadow)
        .background(EG.toast, RoundedCornerShape(16.dp))
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
      Text(visible.orEmpty(), style = EGType.bodyRegular, color = EG.textOnDark)
    }
  }
}
