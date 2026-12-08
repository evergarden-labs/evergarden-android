package com.ysj.evergarden.ui.garden

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.ysj.evergarden.network.ApiDateCoding
import com.ysj.evergarden.ui.MainTabs
import com.ysj.evergarden.ui.tabs.GardenTab
import com.ysj.evergarden.ui.tabs.TabRequests
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow

/** 정원 화면들이 같이 쓰는 색 (iOS 디자인 캔버스 값 그대로) */
internal object GardenColor {
  val grass = Color(0xFF5FA640)
  val grassDeep = Color(0xFF2F5A27)
  val leaf = Color(0xFF8CC47E)
  val soil = Color(0xFFEADCCB)
  val sunken = Color(0xFFF3EADD)
  val cardPaper = Color(0xFFFFFAF2)
  val brownText = Color(0xFF5E4636)
  val mutedText = Color(0xFF8C7360)
  val link = Color(0xFF2F6E55)
  val regionTag = Color(0xFFF6C9C4)
  val restTag = Color(0xFFFFF1C9)
  val honey = Color(0xFFE9A93F)
  val segment = Color(0xFFF1E8DB)
  val dotOff = Color(0xFFE2D3C1)
  val chipLine = Color(0xFFDCCBB8)
  val chipOn = Color(0xFF8CC47E)
  val current = Color(0xFFC2554B)
  val amberText = Color(0xFFA0521A)
  val mapTitle = Color(0xFF1F3A55)
  val failTint = Color(0xFFF6E0DC)
  val cream = Color(0xFFFFF6E4)
  val shadow = Color(0xFF281C14)
}

/** 픽셀 그림 — 흐리지 않게 가장 가까운 점으로 키워요. [silhouette]면 그림자 실루엣 */
@Composable
internal fun PixelImage(
  @DrawableRes id: Int,
  modifier: Modifier = Modifier,
  silhouette: Boolean = false,
  contentScale: ContentScale = ContentScale.Fit,
) {
  Image(
    bitmap = ImageBitmap.imageResource(id),
    contentDescription = null,
    filterQuality = FilterQuality.None,
    contentScale = contentScale,
    colorFilter = if (silhouette) ColorFilter.tint(Color.Black.copy(alpha = 0.18f), BlendMode.SrcIn) else null,
    modifier = modifier,
  )
}

/** 성장 단계 점 (초록 = 다다른 단계) */
@Composable
internal fun StageDots(stage: Int, max: Int, modifier: Modifier = Modifier) {
  Row(modifier.width((max * 16).dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
    repeat(max) { index ->
      Box(
        Modifier
          .weight(1f)
          .height(6.dp)
          .background(if (index < stage) GardenColor.grass else GardenColor.dotOff, CircleShape),
      )
    }
  }
}

/** 날짜 표기 (한국 시간) */
internal object GardenDates {
  private val day = DateTimeFormatter.ofPattern("yyyy.MM.dd").withZone(ApiDateCoding.zone)
  private val monthDay = DateTimeFormatter.ofPattern("MM.dd").withZone(ApiDateCoding.zone)

  fun day(instant: Instant): String = day.format(instant)

  fun monthDay(instant: Instant): String = monthDay.format(instant)
}

/** 식물 상세 '정원에서 보기' — 정원 탭이 다시 보일 때 그 식물을 골라 둬요 */
object GardenRequests {
  internal val select = MutableStateFlow<Long?>(null)

  /** 쌓인 화면을 걷고 정원 탭으로 가서 [userGardenObjectId]를 골라 둬요 */
  fun showInGarden(backStack: NavBackStack<NavKey>, userGardenObjectId: Long) {
    select.value = userGardenObjectId
    TabRequests.select(GardenTab.GARDEN)
    while (backStack.size > 1 && backStack.last() != MainTabs) backStack.removeLastOrNull()
  }

  /** 쌓인 화면을 걷고 [tab] 탭으로 */
  fun showTab(backStack: NavBackStack<NavKey>, tab: GardenTab) {
    TabRequests.select(tab)
    while (backStack.size > 1 && backStack.last() != MainTabs) backStack.removeLastOrNull()
  }
}
