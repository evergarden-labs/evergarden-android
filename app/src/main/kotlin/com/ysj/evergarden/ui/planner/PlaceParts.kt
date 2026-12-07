package com.ysj.evergarden.ui.planner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGLineText
import com.ysj.evergarden.designsystem.EGMenu
import com.ysj.evergarden.designsystem.EGMenuItem
import com.ysj.evergarden.designsystem.EGTag
import com.ysj.evergarden.designsystem.EGTagTone
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.planner.PlaceCategory
import com.ysj.evergarden.planner.PlaceSummary
import com.ysj.evergarden.planner.TripDay
import com.ysj.evergarden.planner.TripFormatting

/*
 * 장소 검색 · 장소 상세 · 주변 추천이 같이 쓰는 조각 (iOS `PlaceSearchView.swift` 아래쪽)
 */

/** 분류 태그 색 (시안: 관광지 초록 · 음식점 노랑 · 그 밖 흐림) */
fun categoryTone(contentTypeId: String?): EGTagTone = when (contentTypeId) {
  "12" -> EGTagTone.GREEN
  "39" -> EGTagTone.WARNING
  else -> EGTagTone.NEUTRAL
}

/** 장소 사진. 없거나 못 불러오면 그림 아이콘 */
@Composable
fun PlaceThumbnail(url: String?, size: Dp, radius: Dp, modifier: Modifier = Modifier) {
  val fallback = @Composable {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      EGIcon(R.drawable.ic_photo, tint = EG.lineDashed, size = size * 0.4f)
    }
  }
  Box(modifier.size(size).clip(RoundedCornerShape(radius)).background(EG.surfaceMuted)) {
    if (url == null) fallback() else SubcomposeAsyncImage(
      model = url,
      contentDescription = null,
      contentScale = ContentScale.Crop,
      loading = { fallback() },
      error = { fallback() },
      modifier = Modifier.fillMaxSize(),
    )
  }
}

/**
 * 장소 한 줄 — 사진 · 이름 · 분류 · 지역, 오른쪽에 '+ 추가' / '✓ 담음'.
 * [toggle]이 없으면 추가 버튼을 숨겨요
 */
@Composable
fun PlaceResultRow(
  place: PlaceSummary,
  regionName: String,
  open: () -> Unit,
  modifier: Modifier = Modifier,
  picked: Boolean = false,
  busy: Boolean = false,
  toggle: (() -> Unit)? = null,
) {
  val shape = RoundedCornerShape(18.dp)
  val category = PlaceCategory.name(place.contentTypeId)
  Row(
    modifier
      .fillMaxWidth()
      .background(EG.surface, shape)
      .border(2.dp, if (picked) EG.green else EG.lineSoft, shape)
      .padding(10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(
      Modifier
        .weight(1f)
        .clickable(onClickLabel = "장소 정보 보기", onClick = open)
        .semantics(mergeDescendants = true) {},
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      PlaceThumbnail(place.thumbnailUrl, 64.dp, 12.dp)
      Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        EGLineText(place.title, EGFont.body(15.sp, FontWeight.Bold), EG.textTitle)
        if (category != null) EGTag(category, tone = categoryTone(place.contentTypeId))
        EGLineText(regionName, EGType.captionSmall, EG.textSecondary)
      }
    }
    if (toggle != null) {
      EGButton(
        toggle,
        Modifier.semantics { contentDescription = if (picked) "${place.title} 빼기" else "${place.title} 일정에 추가" },
        role = if (picked) EGButtonRole.SECONDARY else EGButtonRole.PRIMARY,
        size = EGButtonSize.SMALL,
        enabled = !busy,
      ) {
        Box(Modifier.widthIn(min = 52.dp), contentAlignment = Alignment.Center) {
          if (busy) CircularProgressIndicator(color = EG.textTitle, strokeWidth = 2.5.dp, modifier = Modifier.size(18.dp))
          else Text(if (picked) "✓ 담음" else "+ 추가")
        }
      }
    }
  }
}

/** 담을 날 고르기 ("1일차 ▾") */
@Composable
fun TripDayMenu(days: List<TripDay>, selection: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
  var open by remember { mutableStateOf(false) }
  Box(modifier) {
    Row(
      Modifier
        .height(56.dp)
        .background(EG.surface, CircleShape)
        .border(2.dp, EG.outline, CircleShape)
        .clip(CircleShape)
        .clickable(role = Role.DropdownList) { open = true }
        .semantics { contentDescription = "담을 날: ${selection}일차" }
        .padding(horizontal = 18.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text("${selection}일차", style = EGFont.display(17.sp), color = EG.textTitle)
      EGIcon(R.drawable.ic_chevron_down, tint = EG.textTitle, size = 14.dp)
    }
    EGMenu(
      expanded = open,
      onDismiss = { open = false },
      header = "담을 날",
      items = days.map { day ->
        EGMenuItem((if (day.dayNumber == selection) "✓ " else "") + "${day.dayNumber}일차 · ${TripFormatting.monthDay(day.date)}") {
          onSelect(day.dayNumber)
        }
      },
    )
  }
}

/** 화면 아래 고정 줄 (위에 얇은 선) */
@Composable
fun PlannerBottomBar(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  Column(modifier.fillMaxWidth().background(EG.background)) {
    Box(Modifier.fillMaxWidth().height(2.dp).background(EG.lineSoft))
    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) { content() }
  }
}
