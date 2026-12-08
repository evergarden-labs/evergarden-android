package com.ysj.evergarden.ui.capsule

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.provider.Settings
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGFont

private const val CYCLE_MS = 2400

/**
 * 캡슐을 여는 연출 (iOS `CapsuleOpeningView`) — 병이 흔들리고, 뚜껑이 날아가고, 편지가 올라와요.
 * 열기 요청을 보내는 동안 화면 전체를 덮어요 (최소 2.4초)
 * @param span "1년" — "1년 동안 묻혀 있던 편지를 꺼내고 있어요"
 */
@Composable
fun CapsuleOpeningView(span: String) {
  val context = LocalContext.current
  // 접근성 '애니메이션 삭제'를 켰으면 멈춘 장면으로
  val reduceMotion = remember(context) {
    runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE) == 0f }.getOrDefault(false)
  }
  val transition = rememberInfiniteTransition(label = "opening")
  val looping by transition.animateFloat(
    0f, 1f, infiniteRepeatable(tween(CYCLE_MS, easing = LinearEasing), RepeatMode.Restart), label = "t",
  )
  val t = if (reduceMotion) 0.8 else looping.toDouble()

  Box(
    Modifier
      .fillMaxSize()
      .background(CapsuleColor.sky)
      // 뒤 화면을 못 누르게
      .clickable(remember { MutableInteractionSource() }, indication = null) {},
    contentAlignment = Alignment.Center,
  ) {
    Column(
      Modifier.padding(bottom = 60.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(40.dp),
    ) {
      Box(Modifier.size(200.dp, 220.dp).clearAndSetSemantics {}) { Scene(t) }
      Column(
        Modifier.semantics(mergeDescendants = true) { contentDescription = "캡슐을 여는 중, $span 동안 묻혀 있던 편지를 꺼내고 있어요" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("캡슐을 여는 중…", style = EGFont.display(26.sp), color = CapsuleColor.skyText)
        Text(
          "$span 동안 묻혀 있던 편지를 꺼내고 있어요",
          style = EGFont.body(14.sp),
          color = CapsuleColor.skySubtext,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

/** 200 × 220, 디자인 좌표 그대로 */
@Composable
private fun Scene(t: Double) {
  Box(Modifier.size(200.dp, 220.dp)) {
    Sparkle(t, 0.0, 30.dp, 0.dp, 14.dp, Color(0xFFFFE7A8))
    Sparkle(t, 0.15, 164.dp, 20.dp, 10.dp, Color(0xFFFFD36E))
    Sparkle(t, 0.3, 10.dp, 70.dp, 8.dp, Color(0xFFFFF6E4))
    Sparkle(t, 0.2, 180.dp, 92.dp, 12.dp, Color(0xFFFFE7A8))
    val shake = curve(t, listOf(0.0 to 0.0, 0.1 to -6.0, 0.2 to 6.0, 0.3 to -5.0, 0.4 to 5.0, 0.5 to 0.0, 1.0 to 0.0))
    Box(
      Modifier
        .offset(40.dp, 70.dp)
        .size(120.dp, 150.dp)
        .graphicsLayer {
          rotationZ = shake.toFloat()
          transformOrigin = TransformOrigin(0.5f, 1f)
        },
    ) { Jar(t) }
  }
}

@Composable
private fun Jar(t: Double) {
  // 편지 — 병 안에서 위로
  val letterY = curve(t, listOf(0.0 to 40.0, 0.5 to 40.0, 0.75 to -96.0, 1.0 to -96.0))
  Box(
    Modifier
      .offset(18.dp, (20 + letterY).dp)
      .size(84.dp, 100.dp)
      .graphicsLayer { alpha = curve(t, listOf(0.0 to 0.0, 0.5 to 0.0, 0.75 to 1.0, 1.0 to 1.0)).toFloat() }
      .clip(RoundedCornerShape(4.dp))
      .background(CapsuleColor.paper)
      .border(2.dp, CapsuleColor.paperLine, RoundedCornerShape(4.dp)),
  ) {
    Canvas(Modifier.fillMaxSize()) {
      var y = 13.dp.toPx()
      while (y < size.height) {
        drawRect(CapsuleColor.paperRule, Offset(0f, y), Size(size.width, 1.dp.toPx()))
        y += 14.dp.toPx()
      }
    }
  }
  // 병 몸통 · 봉랍
  val body = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
  Box(
    Modifier
      .offset(y = 34.dp)
      .size(120.dp, 116.dp)
      .clip(body)
      .background(CapsuleColor.honey)
      .border(3.dp, EG.outline, body),
  ) {
    Box(Modifier.align(Alignment.CenterEnd).width(12.dp).fillMaxHeight().background(Color.Black.copy(alpha = 0.08f)))
    Box(
      Modifier
        .align(Alignment.TopCenter)
        .padding(top = 30.dp)
        .size(28.dp)
        .background(CapsuleColor.wax, CircleShape)
        .border(2.dp, CapsuleColor.waxLine, CircleShape),
    )
  }
  // 뚜껑 — 왼쪽 아래를 축으로 날아가요
  val lidY = curve(t, listOf(0.0 to 0.0, 0.45 to 0.0, 0.7 to -70.0, 1.0 to -70.0))
  Box(
    Modifier
      .offset((-8).dp, (14 + lidY).dp)
      .size(136.dp, 28.dp)
      .graphicsLayer {
        rotationZ = curve(t, listOf(0.0 to 0.0, 0.45 to 0.0, 0.7 to -24.0, 1.0 to -24.0)).toFloat()
        transformOrigin = TransformOrigin(0.1f, 1f)
        alpha = curve(t, listOf(0.0 to 1.0, 0.45 to 1.0, 0.7 to 0.0, 1.0 to 0.0)).toFloat()
      }
      .background(CapsuleColor.amber, RoundedCornerShape(10.dp))
      .border(3.dp, EG.outline, RoundedCornerShape(10.dp)),
  )
}

@Composable
private fun Sparkle(t: Double, delay: Double, x: Dp, y: Dp, size: Dp, color: Color) {
  val local = (t - delay * 1000 / CYCLE_MS + 1) % 1.0
  Box(
    Modifier
      .offset(x, y)
      .size(size)
      .graphicsLayer {
        val scale = curve(local, listOf(0.0 to 0.4, 0.5 to 0.4, 0.7 to 1.2, 1.0 to 1.0)).toFloat()
        scaleX = scale
        scaleY = scale
        alpha = curve(local, listOf(0.0 to 0.0, 0.5 to 0.0, 0.7 to 1.0, 1.0 to 0.0)).toFloat()
      }
      .background(color),
  )
}

/** 키프레임 사이를 부드럽게 이어요 (ease-in-out) */
internal fun curve(t: Double, frames: List<Pair<Double, Double>>): Double {
  val first = frames.firstOrNull() ?: return 0.0
  if (t <= first.first) return first.second
  for ((a, b) in frames.zipWithNext()) {
    if (t <= b.first) {
      val span = b.first - a.first
      if (span <= 0) return b.second
      val p = (t - a.first) / span
      val eased = p * p * (3 - 2 * p)
      return a.second + (b.second - a.second) * eased
    }
  }
  return frames.last().second
}
