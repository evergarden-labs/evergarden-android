package com.ysj.evergarden.ui.planner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGCardStyle
import com.ysj.evergarden.designsystem.EGChip
import com.ysj.evergarden.designsystem.EGChipStyle
import com.ysj.evergarden.designsystem.EGFlowRow
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGSearchField
import com.ysj.evergarden.designsystem.EGTag
import com.ysj.evergarden.designsystem.EGTagTone
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egCard
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.planner.RegionListItem
import com.ysj.evergarden.planner.RegionSummary
import com.ysj.evergarden.planner.TripFormatting
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.launch

/**
 * 여행지 고르기 · PLAN-01 / PLAN-04 (iOS `RegionPicker.swift`)
 * - 검색칸에 시·도나 시·군·구 이름을 치면 아래에 결과. 누르면 담기/빼기 (✓ 표시)
 * - 고른 곳은 초록 칩(✕로 빼기), 그 아래 '자주 가는 곳' 점선 칩
 *
 * @param keepsLast 일정 수정에서는 여행지가 1곳 이상 남아 있어야 해서 마지막 하나는 못 빼요
 */
@Composable
fun RegionPicker(
  selection: List<RegionSummary>,
  onChange: (List<RegionSummary>) -> Unit,
  modifier: Modifier = Modifier,
  suggestions: List<RegionSummary> = emptyList(),
  keepsLast: Boolean = false,
  catalog: RegionCatalog = RegionCatalog.shared,
) {
  var query by rememberSaveable { mutableStateOf("") }
  val phase by catalog.phase.collectAsState()
  // 목록을 받으면 칩 이름("제주 제주시")이 다시 그려지도록 구독
  val items by catalog.items.collectAsState()
  val scope = rememberCoroutineScope()

  LaunchedEffect(catalog) { catalog.loadIfNeeded() }

  Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    EGSearchField(query, { query = it }, placeholder = "시·도나 시·군·구로 찾기")

    if (query.isNotBlank()) {
      Box(Modifier.fillMaxWidth().egCard(EGCardStyle.STANDARD, padding = 0.dp, radius = 16.dp)) {
        when (phase) {
          RegionCatalog.Phase.IDLE, RegionCatalog.Phase.LOADING ->
            Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(color = EG.textSecondary, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
            }
          RegionCatalog.Phase.FAILED -> Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("지역 목록을 불러오지 못했어요.", style = EGType.caption, color = EG.textSecondary, modifier = Modifier.weight(1f))
            EGButton("다시 시도", { scope.launch { catalog.loadIfNeeded() } }, role = EGButtonRole.SECONDARY, size = EGButtonSize.SMALL)
          }
          RegionCatalog.Phase.LOADED -> {
            val found = remember(query, items) { catalog.search(query) }
            if (found.isEmpty()) {
              val word = query.trim()
              val shown = if (word.length > 12) word.take(12) + "…" else word
              Text(
                "'$shown'에 맞는 지역이 없어요.",
                style = EGType.caption,
                color = EG.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 18.dp),
              )
            } else {
              Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                found.forEachIndexed { index, item ->
                  ResultRow(item, catalog, picked = selection.any { it.code == item.code }) {
                    val picked = selection.any { it.code == item.code }
                    if (picked) {
                      if (!(keepsLast && selection.size == 1)) onChange(selection.filterNot { it.code == item.code })
                    } else {
                      // 검색 결과는 그대로 둬서 이어서 더 고를 수 있게 (✕로 검색어 지우면 닫혀요)
                      onChange(selection + item.summary)
                    }
                  }
                  if (index != found.lastIndex) HorizontalDivider(color = EG.lineSoft)
                }
              }
            }
          }
        }
      }
    }

    if (selection.isNotEmpty()) {
      EGFlowRow {
        selection.forEach { region ->
          val name = catalog.displayName(region)
          if (keepsLast && selection.size == 1) EGChip(name)
          else EGChip(name, onRemove = { onChange(selection.filterNot { it.code == region.code }) })
        }
      }
    }

    val picks = suggestions.filter { s -> selection.none { it.code == s.code } }
    if (picks.isNotEmpty()) {
      EGFlowRow {
        Text("자주 가는 곳", style = EGType.captionSmall, color = EG.textSecondary, modifier = Modifier.heightIn(min = 34.dp).padding(top = 9.dp))
        picks.forEach { region ->
          EGChip(catalog.displayName(region), style = EGChipStyle.SUGGESTION, onClick = { onChange(selection + region) })
        }
      }
    }
  }
}

@Composable
private fun ResultRow(item: RegionListItem, catalog: RegionCatalog, picked: Boolean, onClick: () -> Unit) {
  Row(
    Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clickable(role = Role.Checkbox, onClick = onClick)
      .semantics { selected = picked }
      .padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(catalog.displayName(item.summary), style = EGFont.body(15.sp, FontWeight.Medium), color = EG.textTitle)
    EGTag(if (item.level == RegionSummary.Level.SIDO) "시·도" else "시·군·구", tone = EGTagTone.NEUTRAL)
    Box(Modifier.weight(1f))
    if (picked) EGIcon(R.drawable.ic_check, tint = EG.green, size = 16.dp)
  }
}

/** 날짜 칸 (새 일정 · 일정 수정 같이 써요). 누르면 달력이 떠요 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDateField(date: LocalDate, onChange: (LocalDate) -> Unit, modifier: Modifier = Modifier, invalid: Boolean = false, label: String) {
  var open by remember { mutableStateOf(false) }
  val shape = RoundedCornerShape(14.dp)
  Box(
    modifier
      .heightIn(min = 48.dp)
      .background(if (invalid) EG.errorInput else EG.surfaceInput, shape)
      .border(2.dp, if (invalid) EG.errorLine else EG.outline, shape)
      .clickable(role = Role.Button) { open = true }
      .semantics { contentDescription = "$label ${TripFormatting.dotted(date)}" },
    contentAlignment = Alignment.Center,
  ) {
    Text(TripFormatting.dayLabel(date).let { "${date.year}.$it" }, style = EGFont.body(15.sp, FontWeight.Medium), color = EG.textTitle)
  }

  if (open) {
    // 달력은 UTC 자정 기준 밀리초로 주고받아요 (시간대가 끼면 하루 밀림)
    val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    val colors = DatePickerDefaults.colors(
      containerColor = EG.background,
      selectedDayContainerColor = EG.green,
      todayDateBorderColor = EG.green,
      todayContentColor = EG.green,
    )
    DatePickerDialog(
      onDismissRequest = { open = false },
      confirmButton = {
        TextButton(onClick = {
          state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
          open = false
        }) { Text("확인", style = EGFont.body(15.sp, FontWeight.Bold), color = EG.green) }
      },
      dismissButton = {
        TextButton(onClick = { open = false }) { Text("취소", style = EGFont.body(15.sp), color = EG.textSecondary) }
      },
      colors = colors,
    ) {
      DatePicker(state = state, colors = colors, showModeToggle = false, title = null)
    }
  }
}
