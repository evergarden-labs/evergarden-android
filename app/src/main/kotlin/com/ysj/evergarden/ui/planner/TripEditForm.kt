package com.ysj.evergarden.ui.planner

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGBanner
import com.ysj.evergarden.designsystem.EGBannerKind
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGFieldMessage
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGTextField
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.planner.DisplacedDays
import com.ysj.evergarden.planner.TripDetail
import com.ysj.evergarden.planner.TripUpdateBody
import kotlinx.coroutines.launch

/**
 * 일정 수정 시트 내용 · PLAN-04 / PLAN-05 (iOS `TripEditForm.swift`)
 * - 이름(1~60자) · 기간 · 여행지(찾아서 더하기 · 빼기, 1곳 이상) · 저장 · 일정 삭제
 * - 기간을 줄여 장소가 담긴 날이 빠지면 앱에서 미리 막고 이유를 보여줘요 (ADR-041)
 *   그래도 서버가 409 TRIP_DAYS_HAVE_PLACES를 주면 같은 방식으로 안내
 */
@Composable
fun TripEditForm(trip: TripDetail, viewModel: TripDetailViewModel, onSaved: () -> Unit, onRequestDelete: () -> Unit) {
  val scope = rememberCoroutineScope()
  var title by remember { mutableStateOf(trip.title) }
  var start by remember { mutableStateOf(trip.startDate) }
  var end by remember { mutableStateOf(trip.endDate) }
  var regions by remember { mutableStateOf(trip.regions) }
  var isSaving by remember { mutableStateOf(false) }
  var serverProblem by remember { mutableStateOf<TripProblem?>(null) }
  var titleProblem by remember { mutableStateOf<String?>(null) }

  val trimmedTitle = title.trim()
  // 앱에서 미리 알 수 있는 기간 문제
  val periodProblem = when {
    end.isBefore(start) -> TripProblem("끝나는 날이 시작일보다 빨라요.", "날짜를 다시 골라 주세요.")
    else -> trip.displacedDays(start, end).takeIf { it.isNotEmpty() }?.let(::displacedProblem)
  }
  val regionsChanged = regions.map { it.code } != trip.regions.map { it.code }
  val hasChanges = trimmedTitle != trip.title || start != trip.startDate || end != trip.endDate || regionsChanged
  val canSave = trimmedTitle.isNotEmpty() && periodProblem == null && regions.isNotEmpty() && hasChanges

  fun save() {
    val body = TripUpdateBody(
      title = trimmedTitle.takeIf { it != trip.title },
      startDate = start.takeIf { it != trip.startDate },
      endDate = end.takeIf { it != trip.endDate },
      regionCodes = regions.map { it.code }.takeIf { regionsChanged },
    )
    isSaving = true
    scope.launch {
      try {
        viewModel.update(body)
        onSaved()
      } catch (e: ApiError) {
        when (e.code) {
          ApiErrorCode.TRIP_DAYS_HAVE_PLACES -> {
            val days = (e as? ApiError.Server)?.error?.detailsAs<DisplacedDays>()?.displacedDays.orEmpty()
            serverProblem = if (days.isEmpty()) TripProblem("장소가 담긴 날이 있어서 기간을 줄일 수 없어요.", "먼저 그날 장소를 옮기거나 빼 주세요.")
            else displacedProblem(days)
          }
          ApiErrorCode.INVALID_DATE_RANGE -> serverProblem = TripProblem("끝나는 날이 시작일보다 빨라요.", "날짜를 다시 골라 주세요.")
          ApiErrorCode.REGION_NOT_FOUND -> serverProblem = TripProblem("고른 여행지 중 찾을 수 없는 곳이 있어요.", "여행지를 빼고 다시 골라 주세요.")
          else -> {
            val reason = e.fieldErrors["title"]
            if (reason != null) titleProblem = reason else serverProblem = TripProblem("저장하지 못했어요.", e.userMessage)
          }
        }
      } finally {
        isSaving = false
      }
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    EGTextField(
      "이름",
      title,
      { title = it; titleProblem = null },
      placeholder = "여행 이름",
      message = titleProblem?.let { EGFieldMessage.Error(it) },
      maxLength = 60,
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("여행 기간", style = EGType.label, color = EG.textBody)
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TripDateField(start, { start = it; serverProblem = null }, Modifier.weight(1f), label = "시작일")
        Text("–", color = EG.textSecondary)
        TripDateField(end, { end = it; serverProblem = null }, Modifier.weight(1f), invalid = periodProblem != null, label = "끝나는 날")
      }
    }

    val problem = periodProblem ?: serverProblem
    if (problem != null) EGBanner(EGBannerKind.ERROR, problem.message, title = problem.title)
    else Text("장소가 담긴 날은 기간에서 뺄 수 없어요.", style = EGType.captionSmall, color = EG.textSecondary)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("여행지", style = EGType.label, color = EG.textBody)
      RegionPicker(regions, { regions = it; serverProblem = null }, keepsLast = true)
    }

    EGButton(::save, Modifier.fillMaxWidth().padding(top = 4.dp), size = EGButtonSize.LARGE, enabled = canSave && !isSaving) {
      if (isSaving) CircularProgressIndicator(color = EG.textTitle, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
      else Text("저장")
    }

    Box(
      Modifier
        .fillMaxWidth()
        .heightIn(min = 40.dp)
        .clickable(enabled = !isSaving, role = Role.Button, onClick = onRequestDelete),
      contentAlignment = Alignment.Center,
    ) {
      Text("이 일정 삭제", style = EGFont.body(14.sp, FontWeight.Bold), color = EG.errorEmphasis)
    }
  }
}

private fun displacedProblem(days: List<DisplacedDays.Day>): TripProblem {
  val list = days.joinToString(", ") { "${it.dayNumber}일차에 장소 ${it.placeCount}곳" }
  val dayNames = days.joinToString("·") { "${it.dayNumber}일차" }
  return TripProblem("${list}이 있어서 기간을 줄일 수 없어요.", "먼저 $dayNames 장소를 다른 날로 옮기거나 빼 주세요.")
}
