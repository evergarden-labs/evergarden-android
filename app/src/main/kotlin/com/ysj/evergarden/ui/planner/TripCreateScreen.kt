package com.ysj.evergarden.ui.planner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGBanner
import com.ysj.evergarden.designsystem.EGBannerKind
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGConfirmDialog
import com.ysj.evergarden.designsystem.EGFieldMessage
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGTextField
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.planner.PlannerApi
import com.ysj.evergarden.planner.RegionSummary
import com.ysj.evergarden.planner.TripCreateBody
import com.ysj.evergarden.planner.TripFormatting
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.TripDetailKey
import java.time.LocalDate
import kotlinx.coroutines.launch

/** 배너로 보여줄 문제 (굵은 제목 + 설명) */
data class TripProblem(val title: String, val message: String)

/**
 * 새 일정 만들기 · PLAN-01 (디자인 캔버스 '3 플래너 › TripCreate', iOS `TripCreateView.swift`)
 * - 이름(1~60자) · 여행지(여러 곳) · 기간
 * - 끝나는 날이 시작일보다 빠르면 서버(INVALID_DATE_RANGE)까지 가지 않고 앱에서 막아요
 * - 만들면 닫히고 바로 그 일정 상세로 들어가요
 */
@Composable
fun TripCreateScreen(forPlace: Boolean = false) {
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  // 장소를 담다가 왔으면 그 장소 지역을 추천해요
  val suggestions = rememberSaveable(saver = RegionListSaver) {
    if (forPlace) AddToTripFlow.suggestions else PlannerListViewModel.lastSuggestions
  }

  var title by rememberSaveable { mutableStateOf("") }
  var regions by rememberSaveable(stateSaver = RegionListSaver) { mutableStateOf(emptyList<RegionSummary>()) }
  var start by rememberSaveable { mutableStateOf(TripFormatting.today()) }
  var end by rememberSaveable { mutableStateOf(TripFormatting.today().plusDays(1)) }
  var isSaving by rememberSaveable { mutableStateOf(false) }
  var titleProblem by rememberSaveable { mutableStateOf<String?>(null) }
  var serverProblem by remember { mutableStateOf<TripProblem?>(null) }
  var confirmClose by rememberSaveable { mutableStateOf(false) }

  val trimmedTitle = title.trim()
  val periodInvalid = end.isBefore(start)
  val hasInput = trimmedTitle.isNotEmpty() || regions.isNotEmpty()
  val canCreate = trimmedTitle.isNotEmpty() && regions.isNotEmpty() && !periodInvalid
  val close: () -> Unit = { if (hasInput) confirmClose = true else backStack.removeLastOrNull() }

  BackHandler(enabled = !isSaving) { close() }

  fun create() {
    isSaving = true
    scope.launch {
      try {
        val detail = Api.client.data(PlannerApi.createTrip(TripCreateBody(trimmedTitle, start, end, regions.map { it.code })))
        PlannerEvents.changed()
        if (forPlace) {
          // 담던 화면으로 돌아가 그 여행을 골라 둬요
          AddToTripFlow.finished(detail)
          backStack.removeLastOrNull()
        } else {
          PlannerEvents.rememberCreated(detail)
          // 이 화면을 닫고 그 자리에 상세를 쌓아요
          backStack.removeLastOrNull()
          backStack.add(TripDetailKey(detail.tripId))
        }
      } catch (e: ApiError) {
        when (e.code) {
          ApiErrorCode.INVALID_DATE_RANGE -> serverProblem = TripProblem("끝나는 날이 시작일보다 빨라요.", "날짜를 다시 골라 주세요.")
          ApiErrorCode.REGION_NOT_FOUND -> serverProblem = TripProblem("고른 여행지 중 찾을 수 없는 곳이 있어요.", "여행지를 빼고 다시 골라 주세요.")
          else -> {
            val reason = e.fieldErrors["title"]
            if (reason != null) titleProblem = reason else serverProblem = TripProblem("일정을 만들지 못했어요.", e.userMessage)
          }
        }
      } finally {
        isSaving = false
      }
    }
  }

  Column(
    Modifier
      .fillMaxSize()
      .egPixelBackground(EGPattern.PLANNER)
      .windowInsetsPadding(WindowInsets.statusBars)
      .imePadding(),
  ) {
    // 머리
    Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      Box(
        Modifier
          .size(44.dp)
          .clickable(enabled = !isSaving, role = Role.Button, onClick = close)
          .semantics { contentDescription = "닫기" },
        contentAlignment = Alignment.Center,
      ) { EGIcon(R.drawable.ic_close, tint = EG.textBody, size = 18.dp) }
      Text("새 일정", style = EGFont.display(24.sp), color = EG.textBody, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
    }

    // 입력
    Column(
      Modifier
        .weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      EGTextField(
        "이름",
        title,
        { title = it; titleProblem = null },
        placeholder = "예) 제주 겨울 여행",
        message = titleProblem?.let { EGFieldMessage.Error(it) },
        maxLength = 60,
      )

      Text(
        buildAnnotatedString {
          append("여행지 ")
          withStyle(SpanStyle(color = EG.textSecondary, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Normal)) { append("· 여러 곳 고를 수 있어요") }
        },
        style = EGType.label,
        color = EG.textBody,
        modifier = Modifier.padding(top = 6.dp),
      )
      RegionPicker(regions, { regions = it; serverProblem = null }, suggestions = suggestions)

      Text("여행 기간", style = EGType.label, color = EG.textBody, modifier = Modifier.padding(top = 6.dp))
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TripDateField(start, { start = it; serverProblem = null }, Modifier.weight(1f), label = "시작일")
        Text("–", color = EG.textSecondary)
        TripDateField(end, { end = it; serverProblem = null }, Modifier.weight(1f), invalid = periodInvalid, label = "끝나는 날")
      }

      val problem = serverProblem
      when {
        problem != null -> EGBanner(EGBannerKind.ERROR, problem.message, title = problem.title)
        periodInvalid -> EGBanner(EGBannerKind.ERROR, "날짜를 다시 골라 주세요.", title = "끝나는 날이 시작일보다 빨라요.")
        else -> EGBanner(EGBannerKind.SUCCESS, periodGuide(start, end))
      }
    }

    // 아래 버튼
    Column(
      Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp).navigationBarsPadding(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      val missing = when {
        trimmedTitle.isEmpty() && regions.isEmpty() -> "이름과 여행지를 정해 주세요"
        trimmedTitle.isEmpty() -> "이름을 적어 주세요"
        regions.isEmpty() -> "여행지를 한 곳 이상 골라 주세요"
        else -> null
      }
      if (missing != null) Text(missing, style = EGType.captionSmall, color = EG.textSecondary)
      EGButton(::create, Modifier.fillMaxWidth(), size = EGButtonSize.LARGE, enabled = canCreate && !isSaving) {
        if (isSaving) CircularProgressIndicator(color = EG.textTitle, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
        else Text("일정 만들기")
      }
    }
  }

  if (confirmClose) {
    EGConfirmDialog(
      title = "만들던 일정을 닫을까요?",
      message = "적은 내용은 저장되지 않아요.",
      confirmTitle = "닫기",
      onConfirm = { backStack.removeLastOrNull() },
      onDismiss = { confirmClose = false },
    )
  }
}

/** "2박 3일 · 1일차부터 3일차까지 장소를 담을 수 있어요" / "당일 · 1일차에 장소를 담을 수 있어요" */
fun periodGuide(start: LocalDate, end: LocalDate): String {
  val days = TripFormatting.dayCount(start, end)
  val length = TripFormatting.length(start, end)
  return if (days <= 1) "$length · 1일차에 장소를 담을 수 있어요" else "$length · 1일차부터 ${days}일차까지 장소를 담을 수 있어요"
}

/** 고른 여행지를 화면 회전 · 앱 정리 뒤에도 지키려고 글자로 저장 */
val RegionListSaver = androidx.compose.runtime.saveable.Saver<List<RegionSummary>, ArrayList<String>>(
  save = { list -> ArrayList(list.map { "${it.code}|${it.level.name}|${it.name}" }) },
  restore = { saved ->
    saved.map {
      val (code, level, name) = it.split("|", limit = 3)
      RegionSummary(code, name, RegionSummary.Level.valueOf(level))
    }
  },
)
