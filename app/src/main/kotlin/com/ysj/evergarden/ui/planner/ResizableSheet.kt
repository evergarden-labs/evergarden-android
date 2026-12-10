package com.ysj.evergarden.ui.planner

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ysj.evergarden.designsystem.EG
import kotlinx.coroutines.launch

/**
 * 지도 위로 끌어올렸다 내렸다 하는 시트 (일정 상세 · 주변 추천).
 * 시트 위쪽 [handle] 부분(손잡이 · 제목)을 끌면 원하는 높이에서 멈춰요. 손잡이를 누르면 펼침 ↔ 처음 높이.
 *
 * @param defaultTop 처음 시트 윗변 위치 (화면 맨 위부터)
 * @param minTop 가장 펼쳤을 때 윗변 (위 버튼 바로 아래)
 * @param minSheetHeight 가장 접었을 때도 남기는 시트 높이 (손잡이 · 제목이 보이게)
 * @param contentMinHeight 시트 내용이 이보다 작아지지 않게 — 더 줄이면 찌그러지지 않고 아래쪽이 화면 밖으로 가려져요
 * @param background 뒤에 깔리는 지도. 받는 값은 처음 높이에서 시트가 가리는 아래쪽 높이 (지도 카메라 여백용)
 * @param sheet 시트 내용. 받은 handle Modifier를 끌 수 있는 부분(손잡이 · 제목)에 붙여요
 */
@Composable
internal fun ResizableSheetLayout(
  defaultTop: Dp,
  minTop: Dp,
  minSheetHeight: Dp,
  contentMinHeight: Dp = 0.dp,
  background: @Composable (coveredBottom: Dp) -> Unit,
  sheet: @Composable (handle: Modifier, top: Dp) -> Unit,
) {
  BoxWithConstraints(Modifier.fillMaxSize()) {
    val density = LocalDensity.current
    val maxTop = (maxHeight - minSheetHeight).coerceAtLeast(minTop)
    // 짧은 폰에서도 목록이 조금은 보이게 — 처음 높이가 너무 아래면 올려요
    val startTop = defaultTop.coerceIn(minTop, maxOf(minTop, minOf(maxTop, maxHeight - 300.dp)))
    val minPx = with(density) { minTop.toPx() }
    val maxPx = with(density) { maxTop.toPx() }
    val startPx = with(density) { startTop.toPx() }

    var saved by rememberSaveable { mutableFloatStateOf(Float.NaN) }
    val top = remember { Animatable(if (saved.isNaN()) startPx else saved.coerceIn(minPx, maxPx)) }
    LaunchedEffect(minPx, maxPx) { top.updateBounds(minPx, maxPx) }
    LaunchedEffect(top.value) { saved = top.value }
    val scope = rememberCoroutineScope()

    val dragState = rememberDraggableState { delta -> scope.launch { top.snapTo(top.value + delta) } }
    val handle = Modifier.draggable(dragState, Orientation.Vertical)

    fun toggle() {
      // 많이 펼쳐져 있으면 처음 높이로, 아니면 끝까지 펼쳐요
      val target = if (top.value <= (minPx + startPx) / 2) startPx else minPx
      scope.launch { top.animateTo(target, spring(stiffness = 500f)) }
    }

    background(maxHeight - startTop)

    val topDp = with(density) { top.value.toDp() }
    Column(Modifier.fillMaxSize()) {
      Box(Modifier.fillMaxWidth().height(topDp))
      // 빈 pointerInput: 시트의 빈 곳을 눌러도 뒤의 지도로 터치가 새지 않게 막아요
      Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().pointerInput(Unit) {}) {
        val minContentPx = with(density) { contentMinHeight.roundToPx() }
        Box(
          Modifier.layout { measurable, constraints ->
            // 남은 높이가 contentMinHeight보다 작으면 내용은 그 높이로 그리고 위에 맞춰요 (아래가 잘려 보여요)
            val height = maxOf(constraints.maxHeight, minContentPx)
            val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
            layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
          },
        ) {
          sheet(handle, topDp)
        }
        // 손잡이 — 시트 맨 위 (가로 전체를 끌 수 있게, 막대는 가운데)
        Box(
          handle
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(24.dp)
            .clickable(role = Role.Button, onClickLabel = "목록 펼치기 또는 줄이기") { toggle() }
            .semantics { contentDescription = "끌어서 목록 크기 조절" },
          contentAlignment = Alignment.Center,
        ) {
          Box(
            Modifier
              .padding(top = 4.dp)
              .size(width = 44.dp, height = 5.dp)
              .background(EG.outline.copy(alpha = 0.45f), RoundedCornerShape(50)),
          )
        }
      }
    }
  }
}
