package com.ysj.evergarden.ui.garden

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGCapsuleButton
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.garden.GardenApi
import com.ysj.evergarden.garden.GardenArt
import com.ysj.evergarden.garden.UserGardenObject
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.tabs.GardenTab
import java.time.Duration
import java.time.Instant
import kotlin.math.ceil

/**
 * 식물 상세 (iOS `GardenObjectDetailView`, GARDEN-01) — 디자인 캔버스 '식물 상세'
 * - 위: 정원 배경 위에 지금 단계 그림을 크게
 * - 이름 · '부산 전용', 단계 칸(지금 단계는 빨간 테두리, 아직인 단계는 실루엣)
 * - 처음 해금 · 그 지역 인증 기록(GET /users/me/regions) · 마지막 성장 · 다음 성장 가능(쉬는 중이면 막대)
 * - 아래: '정원에서 보기'(정원으로 돌아가 그 식물을 골라 둬요) · '○○ 여행 계획하기'(플래너 탭)
 */
@Composable
fun GardenObjectDetailScreen(plant: UserGardenObject) {
  val backStack = LocalBackStack.current
  val info = plant.gardenObject
  val regionName = info.region?.let { RegionCatalog.shortName(it.name) }
  /** 그 지역 인증 횟수 (받는 중 · 실패면 null) */
  var visitCount by remember { mutableStateOf<Int?>(null) }

  LaunchedEffect(info.region?.code) {
    val code = info.region?.code ?: return@LaunchedEffect
    try {
      visitCount = Api.client.data(GardenApi.myRegions()).firstOrNull { it.region.code == code }?.visitCount ?: 0
    } catch (_: ApiError) {
    }
  }

  Column(Modifier.fillMaxSize().background(EG.background)) {
    Box(Modifier.weight(1f)) {
      Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Hero(plant)
        Column(
          Modifier
            .fillMaxWidth()
            .offset(y = (-26).dp)
            .background(EG.background, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 0.dp),
          verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(info.name, style = EGFont.display(30.sp), color = EG.textTitle, modifier = Modifier.semantics { heading() })
            regionName?.let {
              Text(
                "$it 전용",
                style = EGFont.body(13.sp, FontWeight.Bold),
                color = EG.textTitle,
                modifier = Modifier.background(GardenColor.regionTag, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
              )
            }
          }
          Stages(plant)
          InfoList(plant, regionName, visitCount)
        }
      }
      EGIconButton(
        R.drawable.ic_back,
        "뒤로",
        { backStack.removeLastOrNull() },
        Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 16.dp, top = 8.dp),
      )
    }

    Row(
      Modifier
        .fillMaxWidth()
        .background(EG.background)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(horizontal = 20.dp)
        .padding(top = 12.dp, bottom = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      EGCapsuleButton(
        onClick = { GardenRequests.showInGarden(backStack, plant.userGardenObjectId) },
        fill = EG.surface,
        contentColor = EG.textBody,
        modifier = Modifier.weight(1f),
        height = 54.dp,
        textStyle = EGFont.display(17.sp),
      ) { Text("정원에서 보기", maxLines = 1) }
      EGCapsuleButton(
        onClick = { GardenRequests.showTab(backStack, GardenTab.PLANNER) },
        fill = EG.buttonPrimary,
        contentColor = EG.textTitle,
        modifier = Modifier.weight(1f),
        height = 54.dp,
        horizontalPadding = 12.dp,
        textStyle = EGFont.display(17.sp),
      ) { Text(regionName?.let { "$it 여행 계획하기" } ?: "여행 계획하기", maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
  }
}

// 위 그림

private val HERO_HEIGHT = 330.dp

@Composable
private fun Hero(plant: UserGardenObject) {
  BoxWithConstraints(Modifier.fillMaxWidth().height(HERO_HEIGHT).clipToBounds()) {
    val scale = maxWidth.value / 390f
    PixelImage(
      R.drawable.garden_bg,
      // 칸(330dp)보다 큰 그림은 requiredSize만 쓰면 가운데 정렬돼서 270dp쯤 더 올라가요 —
      // 위쪽에 붙인 다음 150만큼 올려야 iOS처럼 하늘·산·잔디 경계가 보여요
      Modifier
        .align(Alignment.TopStart)
        .wrapContentHeight(Alignment.Top, unbounded = true)
        .offset(y = (-150 * scale).dp)
        .requiredSize(maxWidth, (844 * scale).dp),
      contentScale = ContentScale.FillBounds,
    )
    Box(
      Modifier
        .align(Alignment.BottomCenter)
        .padding(bottom = 44.dp)
        .clearAndSetSemantics { contentDescription = "${plant.stage}단계 ${plant.gardenObject.name}" },
      contentAlignment = Alignment.BottomCenter,
    ) {
      Box(
        Modifier
          .offset(y = 4.dp)
          .size(130.dp, 22.dp)
          .background(GardenColor.grassDeep.copy(alpha = 0.35f), GenericShape { size, _ -> addOval(Rect(0f, 0f, size.width, size.height)) }),
      )
      PixelImage(GardenArt.image(plant.gardenObject.name, plant.stage), Modifier.size(192.dp))
    }
  }
}

// 단계

@Composable
private fun Stages(plant: UserGardenObject) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
    (1..maxOf(plant.gardenObject.maxStage, 1)).forEach { stage -> StageTile(plant, stage) }
  }
}

@Composable
private fun StageTile(plant: UserGardenObject, stage: Int) {
  val reached = stage <= plant.stage
  val current = stage == plant.stage
  val label = when {
    current -> "${stage}단계 · 지금"
    stage == 1 -> "1단계 · 새싹"
    else -> "${stage}단계"
  }
  val shape = RoundedCornerShape(16.dp)
  Column(
    Modifier.clearAndSetSemantics { contentDescription = if (reached) label else "${stage}단계, 아직이에요" },
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(
      Modifier
        .size(76.dp)
        .background(if (reached) GardenColor.leaf else GardenColor.soil, shape)
        .border(
          if (current) 3.dp else 2.dp,
          when {
            current -> GardenColor.current
            reached -> EG.outline
            else -> GardenColor.chipLine
          },
          shape,
        ),
      contentAlignment = Alignment.Center,
    ) {
      PixelImage(GardenArt.image(plant.gardenObject.name, stage), Modifier.size(56.dp), silhouette = !reached)
    }
    Text(
      label,
      style = EGFont.body(12.sp, FontWeight.Bold),
      color = if (current) GardenColor.amberText else EG.textSecondary,
      maxLines = 1,
      softWrap = false,
    )
  }
}

// 기록

@Composable
private fun InfoList(plant: UserGardenObject, regionName: String?, visitCount: Int?) {
  val shape = RoundedCornerShape(18.dp)
  Column(
    Modifier
      .fillMaxWidth()
      .background(EG.surface, shape)
      .border(2.dp, EG.outline, shape)
      .padding(horizontal = 16.dp),
  ) {
    InfoRow("처음 해금", GardenDates.day(plant.unlockedAt))
    if (regionName != null) {
      InfoDivider()
      InfoRow("$regionName 인증 기록", visitCount?.let { "${it}회" } ?: "—")
    }
    InfoDivider()
    InfoRow("마지막 성장", plant.lastGrownAt?.let { GardenDates.day(it) } ?: "아직 없어요")
    InfoDivider()
    NextGrowth(plant)
  }
}

@Composable
private fun InfoDivider() {
  Box(Modifier.fillMaxWidth().height(1.dp).background(GardenColor.dotOff))
}

@Composable
private fun InfoRow(label: String, value: String, valueColor: Color = EG.textTitle) {
  Row(
    Modifier.fillMaxWidth().padding(vertical = 13.dp).semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = EGFont.body(14.sp), color = EG.textSecondary, modifier = Modifier.weight(1f).padding(end = 8.dp))
    Text(value, style = EGFont.body(14.sp, FontWeight.Bold), color = valueColor)
  }
}

@Composable
private fun NextGrowth(plant: UserGardenObject) {
  val next = plant.nextGrowableAt
  if (next == null) {
    InfoRow("다음 성장 가능", "다 자랐어요", EG.greenText)
    return
  }
  val now = Instant.now()
  if (!next.isAfter(now)) {
    InfoRow("다음 성장 가능", "지금 인증하면 자라요", EG.greenText)
    return
  }
  val left = Duration.between(now, next).seconds.toDouble()
  val total = Duration.ofDays(UserGardenObject.COOLDOWN_DAYS).seconds.toDouble()
  val progress = (1 - left / total).coerceIn(0.0, 1.0).toFloat()
  val daysLeft = maxOf(ceil(left / 86_400).toInt(), 1)
  Column {
    InfoRow("다음 성장 가능", "${GardenDates.monthDay(next)}부터 · ${daysLeft}일 남음", GardenColor.amberText)
    Box(
      Modifier
        .padding(bottom = 14.dp)
        .fillMaxWidth()
        .height(8.dp)
        .background(GardenColor.segment, CircleShape)
        .clearAndSetSemantics {},
    ) {
      Box(Modifier.fillMaxWidth(progress).height(8.dp).background(GardenColor.honey, CircleShape))
    }
  }
}
