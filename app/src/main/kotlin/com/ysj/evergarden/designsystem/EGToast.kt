package com.ysj.evergarden.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.sp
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
 * toast.show("1일차에서 뺐어요", actionTitle = "되돌리기", durationMillis = 6_000) { undo() }
 * ```
 */
@Stable
class EGToastState {
  /** 토스트 한 장. 같은 문구를 연달아 보여도 다시 세도록 [id]를 따로 둬요 */
  class Toast(
    val id: Long,
    val message: String,
    val actionTitle: String?,
    val durationMillis: Long,
    val action: (() -> Unit)?,
  )

  internal var current by mutableStateOf<Toast?>(null)
  private var serial = 0L

  /** 되돌릴 수 있으면 [actionTitle] · [action]을 함께 (예: '되돌리기') */
  fun show(message: String, actionTitle: String? = null, durationMillis: Long = 3_000, action: (() -> Unit)? = null) {
    current = Toast(++serial, message, actionTitle, durationMillis, action)
  }

  internal fun dismiss(id: Long) {
    if (current?.id == id) current = null
  }
}

@Composable
fun rememberEGToastState() = remember { EGToastState() }

/** 화면 맨 위 Box 안 마지막에 두세요. 키보드가 올라오면 그 위로 떠요 */
@Composable
fun BoxScope.EGToastHost(state: EGToastState, bottomInset: Dp = (com.ysj.evergarden.ui.tabs.LocalTabBarHeight.current?.plus(4.dp)) ?: 108.dp) {
  val current = state.current
  // 사라지는 동안에도 글자가 남아 있게 마지막 토스트를 기억
  var visible by remember { mutableStateOf<EGToastState.Toast?>(null) }

  LaunchedEffect(current?.id) {
    val shown = current ?: return@LaunchedEffect
    visible = shown
    delay(shown.durationMillis)
    // 그사이 새 토스트가 왔으면 그건 지우지 않음
    state.dismiss(shown.id)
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
    val toast = visible
    Row(
      Modifier
        .fillMaxWidth()
        .shadow(10.dp, RoundedCornerShape(16.dp), ambientColor = EG.softShadow, spotColor = EG.softShadow)
        .background(EG.toast, RoundedCornerShape(16.dp))
        .padding(start = 16.dp, end = if (toast?.actionTitle == null) 16.dp else 12.dp, top = 12.dp, bottom = 12.dp)
        .semantics { liveRegion = LiveRegionMode.Polite },
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(toast?.message.orEmpty(), style = EGType.bodyRegular, color = EG.textOnDark, modifier = Modifier.weight(1f))
      val actionTitle = toast?.actionTitle
      if (toast != null && actionTitle != null) {
        Text(
          actionTitle,
          style = EGFont.display(14.sp),
          color = EG.textTitle,
          modifier = Modifier
            .heightIn(min = 34.dp)
            .background(EG.buttonPrimary, CircleShape)
            .clickable(role = Role.Button) {
              toast.action?.invoke()
              state.dismiss(toast.id)
            }
            .padding(horizontal = 13.dp, vertical = 7.dp),
        )
      }
    }
  }
}
