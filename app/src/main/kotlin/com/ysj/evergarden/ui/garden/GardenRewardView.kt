package com.ysj.evergarden.ui.garden

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGCapsuleButton
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.garden.GardenArt
import com.ysj.evergarden.garden.GardenObject
import com.ysj.evergarden.garden.RegionVisitResult
import com.ysj.evergarden.garden.RewardStatus
import com.ysj.evergarden.garden.VisitReward
import com.ysj.evergarden.garden.withDirectionParticle
import com.ysj.evergarden.garden.withObjectParticle
import com.ysj.evergarden.garden.withSubjectParticle
import com.ysj.evergarden.ui.capsule.LightStatusBarIcons
import java.time.Duration

/**
 * 지역 인증 보상 (iOS `GardenRewardView`, GARDEN-02) — 디자인 캔버스 '지역 인증 보상'
 * 인증이 정원에 남긴 결과를 크게 보여 줘요. 그 지역에 식물이 없으면(NONE) 띄우지 않아요
 * - 해금: '새 식물을 얻었어요!' · 1단계 새싹
 * - 성장: '○○이 자랐어요!' · 이전 → 지금 단계 (새로 찬 칸은 노랑)
 * - 다 자람(쿨다운인데 다음 성장 없음): '○○가 다 자랐어요'
 * - 쿨다운: '인증 완료!' · 쉬는 중 · 다시 키울 수 있는 날
 * 위: '부산 · 2026.12.05 방문 인증' 도장, 아래: '정원에서 보기' / '정원 보러 가기' · '도감에서 보기' · '지도로 돌아가기'
 */
@Composable
fun GardenRewardView(
  result: RegionVisitResult,
  regionName: String,
  goGarden: () -> Unit,
  goCollection: () -> Unit,
  backToMap: () -> Unit,
) {
  val reward = result.reward ?: return
  val plant = reward.gardenObject ?: return
  val content = remember(result, regionName) { RewardContent.of(result, reward, plant, regionName) }
  // 어두운 밤 정원 위라 시계 · 배터리를 밝게
  LightStatusBarIcons()
  Box(
    Modifier
      .fillMaxSize()
      // 뒤 지도를 누르지 못하게
      .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
  ) {
    Backdrop()
    Column(
      Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp)
        .padding(top = 16.dp, bottom = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      val stamp = Color(0xFFFFF1DC)
      Text(
        "$regionName · ${GardenDates.day(result.verifiedAt)} 방문 인증",
        style = EGFont.body(13.sp, FontWeight.Bold),
        color = stamp,
        modifier = Modifier
          .drawBehind {
            val stroke = 2.dp.toPx()
            drawRoundRect(
              color = stamp.copy(alpha = 0.7f),
              topLeft = Offset(stroke / 2, stroke / 2),
              size = Size(size.width - stroke, size.height - stroke),
              cornerRadius = CornerRadius(size.height / 2),
              style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
            )
          }
          .padding(horizontal = 14.dp, vertical = 6.dp),
      )
      Card(content, plant, regionName, goGarden, goCollection, backToMap)
    }
  }
}

// 배경 (어둡게 깐 정원 + 반짝이)

private data class Sparkle(val x: Float, val y: Float, val size: Float, val gold: Boolean)

private val SPARKLES = listOf(
  Sparkle(56f, 136f, 8f, false), Sparkle(345f, 51f, 6f, true), Sparkle(28f, 44f, 8f, false),
  Sparkle(69f, 249f, 6f, true), Sparkle(33f, 703f, 6f, false), Sparkle(354f, 734f, 8f, true),
)

@Composable
private fun Backdrop() {
  Box(Modifier.fillMaxSize().background(GardenColor.mapTitle).clearAndSetSemantics {}) {
    PixelImage(R.drawable.garden_bg, Modifier.fillMaxSize().alpha(0.35f), contentScale = ContentScale.Crop)
    Box(Modifier.fillMaxSize().background(Color(24, 40, 60).copy(alpha = 0.55f)))
    Canvas(Modifier.fillMaxSize()) {
      val sx = size.width / 390f
      val sy = size.height / 844f
      SPARKLES.forEach { s ->
        val side = s.size.dp.toPx()
        drawRect(
          color = if (s.gold) Color(0xFFFFD36E) else Color(0xFFFFE7A8),
          topLeft = Offset(s.x * sx - side / 2, s.y * sy - side / 2),
          size = Size(side, side),
        )
      }
    }
  }
}

// 카드

@Composable
private fun Card(
  content: RewardContent,
  plant: GardenObject,
  regionName: String,
  goGarden: () -> Unit,
  goCollection: () -> Unit,
  backToMap: () -> Unit,
) {
  val shape = RoundedCornerShape(26.dp)
  Column(
    Modifier
      .fillMaxWidth()
      .shadow(10.dp, shape, ambientColor = GardenColor.shadow, spotColor = GardenColor.shadow)
      .background(EG.surface, shape)
      .border(3.dp, EG.outline, shape)
      .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // 식물 그림 (노란 빛 + 초록 받침)
    Box(Modifier.padding(8.dp).size(176.dp), contentAlignment = Alignment.Center) {
      Box(Modifier.fillMaxSize().background(GardenColor.honey.copy(alpha = 0.28f), RoundedCornerShape(36.dp)))
      Box(Modifier.size(160.dp).offset(y = 5.dp).background(GardenColor.grassDeep, RoundedCornerShape(28.dp)))
      Box(
        Modifier
          .size(160.dp)
          .background(GardenColor.leaf, RoundedCornerShape(28.dp))
          .border(3.dp, EG.outline, RoundedCornerShape(28.dp))
          .semantics { contentDescription = content.imageLabel },
        contentAlignment = Alignment.Center,
      ) { PixelImage(content.image, Modifier.size(128.dp)) }
    }

    Text(
      content.title,
      style = EGFont.display(28.sp),
      color = EG.textTitle,
      textAlign = TextAlign.Center,
      modifier = Modifier.semantics { heading() },
    )
    Text(
      "$regionName 전용 · ${plant.name}",
      style = EGFont.body(13.sp, FontWeight.Bold),
      color = EG.textTitle,
      modifier = Modifier
        .background(if (content.isResting) GardenColor.restTag else GardenColor.regionTag, CircleShape)
        .padding(horizontal = 12.dp, vertical = 4.dp),
    )

    Column(
      Modifier.clearAndSetSemantics { contentDescription = content.stageText },
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(Modifier.width((content.maxStage * 52).dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(content.maxStage) { index ->
          val fill = when {
            index < content.fromStage -> GardenColor.grass
            index < content.stage -> GardenColor.honey
            else -> GardenColor.segment
          }
          Box(
            Modifier
              .weight(1f)
              .height(14.dp)
              .background(fill, RoundedCornerShape(3.dp))
              .border(2.dp, EG.outline, RoundedCornerShape(3.dp)),
          )
        }
      }
      Text(content.stageText, style = EGFont.body(13.sp, FontWeight.Bold), color = EG.textBody)
    }

    Text(
      content.body,
      style = EGFont.body(14.sp).copy(lineHeight = 21.sp),
      color = GardenColor.brownText,
      textAlign = TextAlign.Center,
    )

    Column(Modifier.padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
      EGCapsuleButton(
        onClick = goGarden,
        fill = EG.buttonPrimary,
        contentColor = EG.textTitle,
        modifier = Modifier.fillMaxWidth(),
        height = 54.dp,
        textStyle = EGFont.display(19.sp),
      ) { Text(content.primaryTitle) }
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextLink("도감에서 보기", goCollection)
        Box(Modifier.size(1.5.dp, 14.dp).background(GardenColor.chipLine))
        TextLink("지도로 돌아가기", backToMap)
      }
    }
  }
}

@Composable
private fun TextLink(title: String, onClick: () -> Unit) {
  Text(
    title,
    style = EGFont.body(14.sp, FontWeight.Bold),
    color = GardenColor.link,
    modifier = Modifier.clickable(role = Role.Button, onClick = onClick).padding(10.dp),
  )
}

// 종류별 문구

internal data class RewardContent(
  val title: String,
  val body: String,
  val image: Int,
  val imageLabel: String,
  val stageText: String,
  val primaryTitle: String,
  /** 이미 차 있던 칸 (초록) */
  val fromStage: Int,
  /** 지금 단계까지 (새로 찬 칸은 노랑) */
  val stage: Int,
  val maxStage: Int,
  /** 쿨다운 — 태그를 노랑으로 */
  val isResting: Boolean,
) {
  companion object {
    fun of(result: RegionVisitResult, reward: VisitReward, plant: GardenObject, region: String): RewardContent {
      val name = plant.name
      val maxStage = plant.maxStage
      val stage = reward.currentStage ?: 1
      val image = GardenArt.image(name, stage)
      val primary = if (result.rewardStatus == RewardStatus.UNLOCKED) "정원에서 보기" else "정원 보러 가기"
      fun make(title: String, body: String, label: String, stageText: String, from: Int, resting: Boolean) =
        RewardContent(title, body, image, label, stageText, primary, from, stage, maxStage, resting)

      return when {
        result.rewardStatus == RewardStatus.UNLOCKED -> make(
          "새 식물을 얻었어요!",
          "정원에 자동으로 심었어요. ${region.withObjectParticle} 다시 방문하면 ${name.withDirectionParticle} 자라요.",
          "$name 새싹",
          "${stage}단계 / $maxStage · 새싹",
          0,
          false,
        )
        result.rewardStatus == RewardStatus.GROWN -> {
          val previous = reward.previousStage ?: maxOf(stage - 1, 0)
          val body = if (stage >= maxStage) {
            "다 자랐어요! 이제 더 자라지 않아요. 방문 기록은 지도에 계속 남아요."
          } else {
            "다음 성장은 7일 뒤(${GardenDates.monthDay(result.verifiedAt.plus(Duration.ofDays(7)))})부터 가능해요."
          }
          make("${name.withSubjectParticle} 자랐어요!", body, "${stage}단계 $name", "${previous}단계 → ${stage}단계", previous, false)
        }
        result.rewardStatus == RewardStatus.COOLDOWN && reward.nextAvailableAt == null -> make(
          "${name.withSubjectParticle} 다 자랐어요",
          "이제 더 자라지 않아요. 방문 기록은 지도에 계속 남아요.",
          "다 자란 $name",
          "${stage}단계 / $maxStage · 최대",
          stage,
          false,
        )
        else -> {
          val next = reward.nextAvailableAt?.let { "${GardenDates.monthDay(it)}부터 다시 키울 수 있어요. " }.orEmpty()
          make(
            "인증 완료!",
            "같은 지역은 7일에 한 번만 자라요. ${next}방문 기록은 남았어요.",
            "쉬는 중인 $name",
            "${stage}단계 / $maxStage · 쉬는 중",
            stage,
            true,
          )
        }
      }
    }
  }
}
