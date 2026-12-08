package com.ysj.evergarden.ui.capsule

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.ysj.evergarden.ui.auth.rememberComponentActivity
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.ysj.evergarden.capsule.CapsuleBadge
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.ui.MainTabs
import com.ysj.evergarden.ui.TimeCapsuleDetailKey
import com.ysj.evergarden.ui.tabs.GardenTab
import com.ysj.evergarden.ui.tabs.TabRequests
import kotlinx.coroutines.flow.MutableStateFlow

/** 타임캡슐 화면들이 같이 쓰는 색 (iOS 디자인 캔버스 값 그대로) */
internal object CapsuleColor {
  val sky = Color(0xFF2E4F74)
  val skyText = Color(0xFFFFF6E4)
  val skySubtext = Color(0xFFDCE7F3)
  val starPale = Color(0xFFFFE7A8)
  val starGold = Color(0xFFFFD36E)
  val ink = Color(0xFF3B2A1E)
  val card = Color(0xFFFFFAF2)
  val cardReady = Color(0xFFFFF6DC)
  val cardLine = Color(0xFFE2D3C1)
  val segment = Color(0xFFF1E8DB)
  val pink = Color(0xFFF4A9A3)
  val honey = Color(0xFFF9D58C)
  val amber = Color(0xFFE9A93F)
  val person = Color(0xFFA0521A)
  val softLine = Color(0xFFDCCBB8)
  val wax = Color(0xFFC2554B)
  val waxLine = Color(0xFF8E3B3B)
  val paper = Color(0xFFFFFDF6)
  val paperRule = Color(0xFFEEE3CF)
  val paperLine = Color(0xFFD7C6AF)
  val noticeText = Color(0xFF8C1D18)
  val noticeFill = Color(0xFFFBE1DD)
  val settingsLink = Color(0xFF2F6E55)
  val addLine = Color(0xFFA88E76)
}

/**
 * 밤하늘 위에서는 상태 표시줄 글자를 밝게.
 * 목록 → 상세처럼 겹쳐 있을 때 먼저 떠나는 화면이 어둡게 되돌리지 않도록 요청 수를 세요.
 */
private object LightStatusBar {
  var count = 0
}

@Composable
internal fun LightStatusBarIcons(enabled: Boolean = true) {
  val activity = rememberComponentActivity()
  val view = LocalView.current
  DisposableEffect(activity, enabled) {
    val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
    if (enabled) LightStatusBar.count++
    controller?.isAppearanceLightStatusBars = LightStatusBar.count == 0
    onDispose {
      if (enabled) LightStatusBar.count--
      controller?.isAppearanceLightStatusBars = LightStatusBar.count == 0
    }
  }
}

/** 상태 표시 알약 (열 수 있음 · 봉인 중 · 열어봄) */
@Composable
internal fun CapsuleStatusPill(badge: CapsuleBadge, modifier: Modifier = Modifier, label: String = badge.label) {
  Text(
    label,
    style = EGFont.body(12.sp, FontWeight.Bold),
    color = Color(badge.text),
    maxLines = 1,
    modifier = modifier.background(Color(badge.fill), CircleShape).padding(horizontal = 11.dp, vertical = 5.dp),
  )
}

/** 밤하늘의 네모 별 — (가로 비율 · 위에서 dp · 크기 · 금색) */
internal data class SkyStar(val x: Float, val y: Dp, val size: Dp, val gold: Boolean)

/** 밤하늘 바탕 + 별. 별 자리는 [fromBottom]이면 아래 기준, 아니면 위 기준 */
@Composable
internal fun NightSky(stars: List<SkyStar>, modifier: Modifier = Modifier, fromBottom: Boolean = false) {
  BoxWithConstraints(modifier.background(CapsuleColor.sky)) {
    stars.forEach { star ->
      val x = maxWidth * star.x - star.size / 2
      val y = if (fromBottom) maxHeight - star.y - star.size / 2 else star.y
      Box(
        Modifier
          .offset(x = x, y = y)
          .size(star.size)
          .background(if (star.gold) CapsuleColor.starGold else CapsuleColor.starPale),
      )
    }
  }
}

/** 기호 + 한 줄 (사람 줄 · 조건 줄) */
@Composable
internal fun CapsuleIconLine(icon: Int, text: String, color: Color, iconSize: Dp, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
  androidx.compose.foundation.layout.Row(
    modifier,
    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(5.dp),
  ) {
    EGIcon(icon, tint = color, size = iconSize)
    Text(text, style = style, color = color, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
  }
}

/** 목록 탭 — 화면 밖(상세)에서 탭을 바꿔 달라고 할 때 */
enum class CapsuleListTab(val title: String) {
  SEALED("봉인된 캡슐"),
  OPENED("열어본 기록"),
  SENT("보낸 캡슐"),
}

/** 상세 · 만들기에서 목록 탭을 바꿔 달라고 해요 (목록이 다시 보일 때 받아요) */
object CapsuleListRequests {
  internal val tab = MutableStateFlow<CapsuleListTab?>(null)

  fun select(tab: CapsuleListTab) { this.tab.value = tab }
}

/**
 * 어디서든 캡슐 상세로 — 쌓인 화면을 걷고 타임캡슐 탭 위에 상세 하나만 (iOS `pendingCapsuleId`)
 * 뒤로 가면 타임캡슐 목록이에요
 */
fun openCapsuleDetail(backStack: NavBackStack<NavKey>, capsuleId: Long) {
  TabRequests.select(GardenTab.TIME_CAPSULE)
  while (backStack.size > 1 && backStack.last() != MainTabs) backStack.removeLastOrNull()
  backStack.add(TimeCapsuleDetailKey(capsuleId))
}
