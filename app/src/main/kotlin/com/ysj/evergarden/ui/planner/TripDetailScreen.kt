package com.ysj.evergarden.ui.planner

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.ui.PostComposeKey
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGConfirmDialog
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGLineText
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGMenu
import com.ysj.evergarden.designsystem.EGMenuItem
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGSheet
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGToastState
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.planner.GeoDistance
import com.ysj.evergarden.planner.PlaceCategory
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.planner.TripDay
import com.ysj.evergarden.planner.TripDetail
import com.ysj.evergarden.planner.TripFormatting
import com.ysj.evergarden.planner.TripPlace
import com.ysj.evergarden.ui.AutoArrangeKey
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.NearbyPlacesKey
import com.ysj.evergarden.ui.PlaceDetailKey
import com.ysj.evergarden.ui.PlaceSearchKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 일정 상세 · PLAN-03 (디자인 캔버스 '3 플래너 › PlannerDetail', iOS `TripDetailView.swift`)
 * - 위: 코스 지도 (PLAN-10) — 그날 동선 · 구간 직선거리 · 이동 반경 · 총 이동 요약
 * - 아래 시트: 제목 · 일자 탭 · 장소 목록 · 장소 검색 · 주변 추천 · AI 순서 정리
 * - 연필 버튼: 일정 수정 시트 (이름 · 기간 · 여행지 · 삭제)
 *
 * iOS의 끌어서 순서 바꾸기 · 밀어서 빼기 대신, 장소 줄의 '더 보기' 메뉴(위로 · 아래로 · 다른 날로 · 빼기)를 써요.
 * 일자 탭을 꾹 누르면 그날 장소를 통째로 바꾸거나 옮겨요.
 */
@Composable
fun TripDetailScreen(tripId: Long) {
  val viewModel = viewModel(key = "trip-$tripId") { TripDetailViewModel(tripId, PlannerEvents.takeCreated(tripId)) }
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()
  val scope = rememberCoroutineScope()
  var showEdit by remember { mutableStateOf(false) }
  var askDelete by remember { mutableStateOf(false) }

  val actions = remember(viewModel, toast, scope) { DetailActions(viewModel, toast, scope) }

  // 방금 만든 일정이어도 서버 기준으로 한 번 더 받아요. 부제의 "제주 제주시"에는 지역 목록이 필요해요
  LaunchedEffect(viewModel) {
    viewModel.load()
    // AI 순서를 적용하고 돌아왔으면 새로 받은 뒤에 '되돌리기'를 붙여요 (되돌리기는 지금 일정 기준이라)
    PlannerEvents.takeArranged(tripId)?.let { outcome ->
      viewModel.selectedDay = outcome.dayNumber
      actions.arranged(outcome)
    }
  }
  // 장소 검색 · 주변 추천에서 담고 돌아왔으면 알려줘요
  LaunchedEffect(Unit) { PlannerEvents.takeDetailMessage()?.let { toast.show(it) } }
  LaunchedEffect(Unit) { RegionCatalog.shared.loadIfNeeded() }

  Box(Modifier.fillMaxSize().background(EG.background)) {
    when (val phase = viewModel.phase) {
      TripDetailViewModel.Phase.Loading -> EGLoadingView(Modifier.egPixelBackground(EGPattern.PLANNER))
      is TripDetailViewModel.Phase.Failed -> EGErrorStateView(
        phase.error,
        Modifier.egPixelBackground(EGPattern.PLANNER),
        retry = { scope.launch { viewModel.load() } },
        back = { backStack.removeLastOrNull() },
      )
      TripDetailViewModel.Phase.Loaded -> viewModel.trip?.let { trip ->
        DetailContent(trip, viewModel, actions, onEdit = { showEdit = true })
      }
    }

    // 위 버튼
    Row(
      Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
      EGIconButton(R.drawable.ic_back, "뒤로", { backStack.removeLastOrNull() })
      Spacer(Modifier.weight(1f))
      if (viewModel.trip != null) {
        EGIconButton(R.drawable.ic_share, "커뮤니티에 코스 공유", {
          viewModel.trip?.let { backStack.add(PostComposeKey(it.toSummary())) }
        })
      }
    }

    EGToastHost(toast, bottomInset = 24.dp)
  }

  val trip = viewModel.trip
  if (showEdit && trip != null) {
    EGSheet("일정 수정", onDismiss = { showEdit = false }) {
      TripEditForm(
        trip,
        viewModel,
        onSaved = {
          showEdit = false
          PlannerEvents.changed()
          toast.show("일정을 수정했어요")
        },
        onRequestDelete = {
          // 시트 위에 확인창을 겹치지 않아요: 시트를 닫고 나서 확인창
          showEdit = false
          scope.launch {
            delay(350)
            askDelete = true
          }
        },
      )
    }
  }

  if (askDelete) {
    EGConfirmDialog(
      title = "일정을 삭제할까요?",
      message = "담아 둔 장소도 함께 사라지고\n되돌릴 수 없어요.",
      confirmTitle = "삭제",
      onDismiss = { askDelete = false },
      onConfirm = {
        scope.launch {
          try {
            viewModel.delete()
            PlannerEvents.deleted(viewModel.tripId)
            backStack.removeLastOrNull()
          } catch (e: ApiError) {
            toast.show(e.userMessage)
          }
        }
      },
    )
  }
}

/** 장소 편집 — 결과를 토스트로 알리고, 되돌릴 수 있으면 '되돌리기'를 붙여요 */
private class DetailActions(val viewModel: TripDetailViewModel, val toast: EGToastState, val scope: CoroutineScope) {
  private fun run(failure: String, block: suspend () -> Unit) {
    scope.launch {
      try {
        block()
      } catch (e: ApiError) {
        toast.show("$failure ${e.userMessage}".trim())
      }
    }
  }

  fun moveInDay(day: Int, from: Int, to: Int) = run("순서를 바꾸지 못했어요.") {
    viewModel.move(day, from, to)
    PlannerEvents.changed()
  }

  fun swapDays(first: Int, second: Int) = run("날을 바꾸지 못했어요.") {
    val before = viewModel.swapDays(first, second) ?: return@run
    PlannerEvents.changed()
    toast.show("${first}일차와 ${second}일차를 바꿨어요", "되돌리기", 6_000) { revert(before) }
  }

  fun appendDay(source: Int, target: Int) = run("장소를 옮기지 못했어요.") {
    val before = viewModel.appendDay(source, target) ?: return@run
    PlannerEvents.changed()
    toast.show("${source}일차 장소를 ${target}일차 뒤로 옮겼어요", "되돌리기", 6_000) { revert(before) }
  }

  private fun revert(snapshot: TripDetail) = run("되돌리지 못했어요.") {
    if (viewModel.revertOrder(snapshot)) {
      PlannerEvents.changed()
      toast.show("되돌렸어요")
    } else {
      toast.show("그사이 장소가 바뀌어서 되돌릴 수 없어요")
    }
  }

  fun arranged(outcome: PlannerEvents.Arranged) {
    toast.show(
      "${outcome.dayNumber}일차 순서를 바꿨어요 · ${GeoDistance.text(outcome.beforeMeters)} → ${GeoDistance.text(outcome.afterMeters)}",
      "되돌리기",
      6_000,
    ) { revert(outcome.snapshot) }
  }

  fun moveToDay(stop: TripPlace, day: Int) = run("") {
    viewModel.move(stop, day)
    PlannerEvents.changed()
    toast.show("${day}일차로 옮겼어요 · ${stop.place.title}", "보기") { viewModel.selectedDay = day }
  }

  fun remove(stop: TripPlace) = run("장소를 빼지 못했어요.") {
    viewModel.remove(stop)
    PlannerEvents.changed()
    toast.show("${stop.dayNumber}일차에서 뺐어요 · ${stop.place.title}", "되돌리기", 6_000) {
      run("") {
        viewModel.restore(stop)
        PlannerEvents.changed()
      }
    }
  }
}

// 본문

@Composable
private fun DetailContent(trip: TripDetail, viewModel: TripDetailViewModel, actions: DetailActions, onEdit: () -> Unit) {
  val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val day = viewModel.currentDay
  // 시트는 손잡이 · 제목을 끌어 지도 위로 펼치거나 내릴 수 있어요 (ResizableSheetLayout)
  ResizableSheetLayout(
    defaultTop = statusTop + 310.dp,
    minTop = statusTop + 60.dp,
    // 접으면 제목 · 날 탭까지 보이고, 버튼 · AI 카드는 아래로 가려져요
    minSheetHeight = 170.dp,
    contentMinHeight = 420.dp,
    background = { coveredBottom ->
      Box(Modifier.fillMaxSize()) {
        TripDayMap(
          day,
          Modifier.fillMaxSize(),
          topInset = statusTop + 120.dp,
          bottomInset = coveredBottom + 10.dp,
        )
        CourseSummary(
          day?.places?.map { it.place }.orEmpty(),
          Modifier.align(Alignment.TopCenter).padding(top = statusTop + 6.dp),
        )
      }
    },
  ) { handle, _ ->
    DetailSheet(trip, viewModel, actions, onEdit, Modifier.fillMaxSize(), handle)
  }
}

@Composable
private fun DetailSheet(
  trip: TripDetail,
  viewModel: TripDetailViewModel,
  actions: DetailActions,
  onEdit: () -> Unit,
  modifier: Modifier,
  handle: Modifier,
) {
  val shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
  Column(
    modifier
      .fillMaxWidth()
      .background(EG.background, shape)
      .border(3.dp, EG.outline, shape)
      .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 12.dp)
      .navigationBarsPadding(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // 제목 · 부제 · 연필 — 여기를 끌어 시트 높이를 바꿔요
    Row(handle, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(trip.title, style = EGFont.display(26.sp), color = EG.textBody, maxLines = 2, modifier = Modifier.semantics { heading() })
        Text(subtitle(trip), style = EGType.caption, color = EG.textSecondary)
      }
      EGIconButton(R.drawable.ic_pencil, "일정 이름·날짜·여행지 수정", onEdit, diameter = 40.dp)
    }

    DayTabs(viewModel, actions)

    Box(Modifier.weight(1f)) { StopList(viewModel, actions) }

    val backStack = LocalBackStack.current
    val dayNumber = viewModel.currentDay?.dayNumber ?: 1
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      EGButton(
        "+ 장소 검색",
        {
          PlannerEvents.stash(trip)
          backStack.add(PlaceSearchKey(trip.tripId, dayNumber))
        },
        Modifier.weight(1f),
        role = EGButtonRole.SECONDARY,
        size = EGButtonSize.SMALL,
      )
      EGButton(
        "주변 5km 추천",
        {
          PlannerEvents.stash(trip)
          backStack.add(NearbyPlacesKey(trip.tripId, dayNumber))
        },
        Modifier.weight(1f),
        role = EGButtonRole.SECONDARY,
        size = EGButtonSize.SMALL,
        enabled = viewModel.currentDay?.places?.isNotEmpty() == true,
      )
    }
    AiCard(viewModel.hasAnyPlace) {
      PlannerEvents.stash(trip)
      backStack.add(AutoArrangeKey(trip.tripId, dayNumber))
    }
  }
}

private fun subtitle(trip: TripDetail): String {
  val regions = trip.regions.joinToString(", ") { RegionCatalog.shared.displayName(it) }
  val period = TripFormatting.period(trip.startDate, trip.endDate)
  return if (regions.isEmpty()) period else "$period · $regions"
}

/** 일자 탭. 꾹 누르면 그날 장소를 통째로 다른 날과 바꾸거나 옮겨요 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DayTabs(viewModel: TripDetailViewModel, actions: DetailActions) {
  val days = viewModel.days
  var menuFor by remember { mutableStateOf<Int?>(null) }
  LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
    items(days, key = { it.dayNumber }) { day ->
      val selected = day.dayNumber == viewModel.currentDay?.dayNumber
      val label = "${day.dayNumber}일차 ${TripFormatting.monthDay(day.date)}"
      val others = days.filter { it.dayNumber != day.dayNumber }
      Box {
        Text(
          label,
          style = EGFont.display(16.sp),
          color = EG.textTitle,
          modifier = Modifier
            .height(40.dp)
            .background(if (selected) EG.buttonPrimary else EG.surface, CircleShape)
            .border(2.dp, EG.outline, CircleShape)
            .combinedClickable(
              role = Role.Tab,
              onLongClickLabel = "다른 날과 바꾸거나 옮기기",
              onLongClick = { if (others.isNotEmpty()) menuFor = day.dayNumber },
              onClick = { viewModel.selectedDay = day.dayNumber },
            )
            .semantics { this.selected = selected }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        )
        EGMenu(
          expanded = menuFor == day.dayNumber,
          onDismiss = { menuFor = null },
          header = "${day.dayNumber}일차 장소를…",
          items = others.flatMap { other ->
            listOf(
              EGMenuItem("${other.dayNumber}일차와 바꾸기", enabled = day.places.isNotEmpty() || other.places.isNotEmpty()) {
                actions.swapDays(day.dayNumber, other.dayNumber)
              },
              EGMenuItem("${other.dayNumber}일차 뒤로 모두 옮기기", enabled = day.places.isNotEmpty()) {
                actions.appendDay(day.dayNumber, other.dayNumber)
              },
            )
          },
        )
      }
    }
  }
}

@Composable
private fun StopList(viewModel: TripDetailViewModel, actions: DetailActions) {
  val day = viewModel.currentDay ?: return
  val places = day.places
  if (places.isEmpty()) {
    Text(
      "이 날은 아직 담은 장소가 없어요.\n장소를 검색하거나 주변 추천에서 담아 보세요.",
      style = EGType.caption.copy(lineHeight = 20.sp),
      color = EG.textSecondary,
      modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
    )
    return
  }
  LazyColumn(Modifier.fillMaxSize()) {
    itemsIndexed(places, key = { _, stop -> stop.tripPlaceId }) { index, stop ->
      Column {
        if (index > 0) LegDistance(GeoDistance.meters(places[index - 1].place, stop.place))
        StopRow(index, stop, day, viewModel, actions)
      }
    }
  }
}

/** 앞 장소에서 직선거리 — 점선 위에 빨간 글자 */
@Composable
internal fun LegDistance(meters: Double) {
  Text(
    "직선 ${GeoDistance.text(meters)}",
    style = EGFont.body(12.sp, FontWeight.Bold),
    color = EG.errorLine,
    modifier = Modifier
      .padding(start = 15.dp)
      .drawBehind {
        drawLine(
          EG.buttonDanger,
          Offset(0f, 0f),
          Offset(0f, size.height),
          strokeWidth = 3.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
        )
      }
      .padding(start = 22.dp, top = 2.dp, bottom = 2.dp)
      .clearAndSetSemantics {},
  )
}

@Composable
private fun StopRow(index: Int, stop: TripPlace, day: TripDay, viewModel: TripDetailViewModel, actions: DetailActions) {
  val places = day.places
  val otherDays = viewModel.days.filter { it.dayNumber != day.dayNumber }
  var menu by remember { mutableStateOf(false) }
  var dayMenu by remember { mutableStateOf(false) }
  val backStack = LocalBackStack.current
  val number = index + 1
  val category = PlaceCategory.name(stop.place.contentTypeId)

  fun moveToOtherDay() {
    // 날이 둘뿐이면 바로 옮기고, 더 많으면 고르게 해요
    if (otherDays.size == 1) actions.moveToDay(stop, otherDays.first().dayNumber) else if (otherDays.isNotEmpty()) dayMenu = true
  }

  val menuItems = listOf(
    EGMenuItem("위로 옮기기", enabled = index > 0) { actions.moveInDay(day.dayNumber, index, index - 1) },
    EGMenuItem("아래로 옮기기", enabled = index < places.lastIndex) { actions.moveInDay(day.dayNumber, index, index + 1) },
    EGMenuItem("다른 날로 옮기기", enabled = otherDays.isNotEmpty()) { moveToOtherDay() },
    EGMenuItem("일정에서 빼기", destructive = true) { actions.remove(stop) },
  )

  Box {
    Row(
      Modifier
        .fillMaxWidth()
        .clickable(onClickLabel = "장소 정보 보기") { backStack.add(PlaceDetailKey(stop.place)) }
        .semantics(mergeDescendants = true) {
          contentDescription = "${number}번째, ${stop.place.title}" + (category?.let { ", $it" } ?: "")
          // 화면 읽기에서도 메뉴를 열지 않고 바로 고를 수 있게
          customActions = menuItems.filter { it.enabled }.map { item ->
            CustomAccessibilityAction(item.title) { item.onClick(); true }
          }
        }
        .padding(vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        Modifier
          .size(32.dp)
          .background(EG.buttonPrimary, CircleShape)
          .border(2.dp, EG.outline, CircleShape),
        contentAlignment = Alignment.Center,
      ) { Text("$number", style = EGFont.display(16.sp), color = EG.textTitle) }

      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        EGLineText(stop.place.title, EGFont.body(15.sp, FontWeight.Bold), EG.textBody)
        if (category != null) Text(category, style = EGType.captionSmall, color = EG.textSecondary)
      }
      Box(
        Modifier
          .size(40.dp)
          .clip(CircleShape)
          .clickable(enabled = !viewModel.isEditingPlaces, role = Role.Button, onClickLabel = "편집 메뉴 열기") { menu = true },
        contentAlignment = Alignment.Center,
      ) {
        EGIcon(R.drawable.ic_more, tint = EG.lineDashed, size = 20.dp)
      }
    }
    Box(Modifier.align(Alignment.TopEnd)) {
      EGMenu(expanded = menu, onDismiss = { menu = false }, items = menuItems, header = stop.place.title)
      EGMenu(
        expanded = dayMenu,
        onDismiss = { dayMenu = false },
        header = "어느 날로 옮길까요?",
        items = otherDays.map { other ->
          EGMenuItem("${other.dayNumber}일차 ${TripFormatting.monthDay(other.date)}") { actions.moveToDay(stop, other.dayNumber) }
        },
      )
    }
  }
}

@Composable
private fun AiCard(hasAnyPlace: Boolean, onPreview: () -> Unit) {
  val shape = RoundedCornerShape(18.dp)
  Row(
    Modifier
      .fillMaxWidth()
      .background(EG.greenTint, shape)
      .border(2.dp, EG.outline, shape)
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text("AI 순서 정리", style = EGFont.body(14.sp, FontWeight.Bold), color = EG.textBody)
      Text(
        if (hasAnyPlace) "이동이 짧은 순서를 미리 볼 수 있어요" else "장소를 담으면 쓸 수 있어요",
        style = EGType.captionSmall,
        color = EG.greenText,
      )
    }
    // 장소가 하나도 없으면 서버가 400으로 거부해요
    EGButton("미리보기", onPreview, role = EGButtonRole.CONFIRM, size = EGButtonSize.SMALL, enabled = hasAnyPlace)
  }
}
