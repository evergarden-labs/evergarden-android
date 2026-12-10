package com.ysj.evergarden.ui.tabs

import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGFont

/**
 * 지금 하단 탭 바가 차지하는 높이 (시스템 내비게이션 줄 포함). 휴대폰마다 달라서 그려진 뒤에 재요
 * 탭 화면의 떠 있는 버튼 · 목록 아래 여백은 이 값 위로 띄워요. 탭 밖 화면에선 null
 */
val LocalTabBarHeight = compositionLocalOf<Dp?> { null }

/** 탭 바 높이를 아직 못 쟀을 때 (제스처 내비게이션 폰 기준) */
val DefaultTabBarHeight = 116.dp

/** 탭 화면에서 탭 바 위로 띄울 거리 */
@Composable
fun tabBarInset(extra: Dp): Dp = (LocalTabBarHeight.current ?: DefaultTabBarHeight) + extra

/**
 * 공통 하단 탭 — 화면 위에 떠 있는 '게임 메뉴 창' (iOS `CustomBottombar.swift`)
 * - 크림 바탕 + 두꺼운 진갈색 픽셀 테두리 + 안쪽 베이지 띠, 모서리는 계단처럼 깎아요
 * - 6칸 균등 배치, 16×16 픽셀 아이콘 32 + 영문 라벨
 * - 고른 탭: 연두 칸 + 초록 테두리 + 라벨 앞 ▶ 커서
 */
@Composable
fun EGBottomBar(
  selected: GardenTab,
  onSelect: (GardenTab) -> Unit,
  modifier: Modifier = Modifier,
  /** 탭 아이콘 오른쪽 위 빨간 숫자 (MY MENU ← 안 읽은 알림) */
  badges: Map<GardenTab, String> = emptyMap(),
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      // 시스템 내비게이션 바(제스처 막대) 위로 띄워요
      .windowInsetsPadding(WindowInsets.navigationBars)
      .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(EG.navBorder, PixelCornerShape(4.dp))
        .padding(4.dp)
        .background(EG.navInnerBorder, PixelCornerShape(4.dp))
        .padding(4.dp)
        .background(EG.navBackground, PixelCornerShape(3.dp))
        .padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      GardenTab.entries.forEach { tab ->
        BottomBarItem(
          tab = tab,
          isSelected = tab == selected,
          badge = badges[tab],
          onClick = { onSelect(tab) },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

/** 네 모서리를 두 칸 계단으로 깎은 네모 (픽셀 창 모양) */
class PixelCornerShape(private val step: Dp) : Shape {
  override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
    val s = with(density) { step.toPx() }
    val w = size.width
    val h = size.height
    val path = Path().apply {
      moveTo(2 * s, 0f)
      lineTo(w - 2 * s, 0f); lineTo(w - 2 * s, s); lineTo(w - s, s); lineTo(w - s, 2 * s); lineTo(w, 2 * s)
      lineTo(w, h - 2 * s); lineTo(w - s, h - 2 * s); lineTo(w - s, h - s); lineTo(w - 2 * s, h - s); lineTo(w - 2 * s, h)
      lineTo(2 * s, h); lineTo(2 * s, h - s); lineTo(s, h - s); lineTo(s, h - 2 * s); lineTo(0f, h - 2 * s)
      lineTo(0f, 2 * s); lineTo(s, 2 * s); lineTo(s, s); lineTo(2 * s, s)
      close()
    }
    return Outline.Generic(path)
  }
}

@Composable
private fun BottomBarItem(
  tab: GardenTab,
  isSelected: Boolean,
  badge: String?,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  // 픽셀 그림이 뭉개지지 않게 '최근접'으로 키워요
  val icon = ImageBitmap.imageResource(tab.icon)
  val painter = remember(icon) { BitmapPainter(icon, filterQuality = FilterQuality.None) }

  Column(
    modifier = modifier
      .then(
        if (isSelected) {
          Modifier
            .background(EG.navActiveBorder, PixelCornerShape(3.dp))
            .padding(3.dp)
            .background(EG.navActiveHighlight, PixelCornerShape(2.dp))
        } else {
          Modifier.padding(3.dp)
        },
      )
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onClick,
      )
      .semantics(mergeDescendants = true) {
        role = Role.Tab
        selected = isSelected
        contentDescription = tab.accessibilityName
        if (badge != null) stateDescription = "안 읽은 알림 ${badge}개"
      }
      .padding(top = 4.dp, bottom = 2.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(modifier = Modifier.height(32.dp), contentAlignment = Alignment.Center) {
      Image(
        painter = painter,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
          .size(32.dp),
      )
      if (badge != null) {
        CountBadge(badge, Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-6).dp))
      }
    }
    // 좁은 폰 · 큰 글씨에서 'COMMUNITY'가 잘리지 않게, 칸에 안 들어가면 글자를 조금씩 줄여요
    val labelColor = if (isSelected) EG.navActive else EG.navInactive
    Row(
      modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(1.dp),
    ) {
      // 게임 메뉴의 선택 커서
      if (isSelected) Text("▶", style = EGFont.body(6.sp, FontWeight.Black), color = labelColor)
      Text(
        text = tab.label,
        style = EGFont.body(9.5.sp, FontWeight.Bold),
        letterSpacing = 0.2.sp,
        color = labelColor,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 9.5.sp, stepSize = 0.25.sp),
        textAlign = TextAlign.Center,
      )
    }
  }
}

/** 빨간 숫자 배지 (iOS `EGCountBadge`) */
@Composable
private fun CountBadge(text: String, modifier: Modifier = Modifier) {
  Box(
    modifier = modifier
      .sizeIn(minWidth = 18.dp, minHeight = 18.dp)
      .clip(RoundedCornerShape(9.dp))
      .background(EG.badge)
      .padding(horizontal = 5.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(text, style = EGFont.body(10.sp, FontWeight.Bold), color = EG.textOnDark)
  }
}

@Preview(widthDp = 390)
@Composable
private fun EGBottomBarPreview() {
  EGBottomBar(selected = GardenTab.PLANNER, onSelect = {}, badges = mapOf(GardenTab.MY_MENU to "3"))
}
