package com.ysj.evergarden.ui.planner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.label.LabelOptions
import com.kakao.vectormap.label.LabelStyle
import com.kakao.vectormap.label.LabelStyles
import com.kakao.vectormap.shape.MapPoints
import com.kakao.vectormap.shape.PolylineOptions
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGEmptyStateView
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGLineText
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.planner.AutoArrangePlan
import com.ysj.evergarden.planner.GeoDistance
import com.ysj.evergarden.planner.PlaceCategory
import com.ysj.evergarden.planner.PlaceSummary
import com.ysj.evergarden.planner.PlannerApi
import com.ysj.evergarden.planner.TripDetail
import com.ysj.evergarden.planner.TripFormatting
import com.ysj.evergarden.planner.TripPlaceOrderBody
import com.ysj.evergarden.planner.arrangingDay
import com.ysj.evergarden.ui.LocalBackStack
import kotlinx.coroutines.launch

/**
 * AI 순서 정리 미리보기 상태 (PLAN-09, iOS `AutoArrangeModel.swift`)
 * - 미리보기는 저장되지 않아요 (ADR-031). 날마다 '이 순서로 적용'을 눌러야 그날만 바뀌어요
 *   (서버의 auto-arrange/apply는 모든 날을 한꺼번에 바꿔서, 순서 저장 API로 그날만 적용 — 되돌리기도 같은 길)
 */
class AutoArrangeViewModel(val tripId: Long, day: Int, initialTrip: TripDetail?) : ViewModel() {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
  }

  /** 적용 결과 */
  sealed interface ApplyResult {
    data class Applied(val snapshot: TripDetail) : ApplyResult
    /** 그사이 그날 장소가 바뀜 — 다시 계산했어요 */
    data object Stale : ApplyResult
  }

  var trip by mutableStateOf(initialTrip)
    private set
  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  var plans by mutableStateOf<List<AutoArrangePlan>>(emptyList())
    private set
  var selectedDay by mutableIntStateOf(day)
  var isApplying by mutableStateOf(false)
    private set

  val currentPlan: AutoArrangePlan? get() = plans.firstOrNull { it.dayNumber == selectedDay } ?: plans.firstOrNull()

  init {
    viewModelScope.launch { load() }
  }

  suspend fun load() {
    phase = Phase.Loading
    try {
      // 계산과 같은 기준이 되도록 일정도 새로 받아요
      val fresh = Api.client.data(PlannerApi.trip(tripId))
      val result = Api.client.data(PlannerApi.autoArrange(tripId))
      trip = fresh
      plans = AutoArrangePlan.from(fresh, result)
      // 보던 날에 장소가 두 곳 안 되면 바꿀 게 있는 날로
      if (plans.none { it.dayNumber == selectedDay }) {
        selectedDay = (plans.firstOrNull { it.isBetter } ?: plans.firstOrNull())?.dayNumber ?: selectedDay
      }
      phase = Phase.Loaded
    } catch (e: ApiError) {
      phase = Phase.Failed(e)
    }
  }

  fun retry() { viewModelScope.launch { load() } }

  /** 그날만 추천 순서로 저장. 실패하면 오류를 던져요 */
  suspend fun apply(plan: AutoArrangePlan): ApplyResult? {
    val before = trip ?: return null
    if (isApplying) return null
    val edited = before.arrangingDay(plan.dayNumber, plan.proposedIds)
    if (edited == null) {
      load()
      return ApplyResult.Stale
    }
    isApplying = true
    try {
      // 서버는 담긴 장소 전부를 받아야 해요
      val items = edited.days.flatMap { day ->
        day.places.mapIndexed { index, stop -> TripPlaceOrderBody.Item(stop.tripPlaceId, day.dayNumber, index + 1) }
      }
      trip = Api.client.data(PlannerApi.reorderTripPlaces(tripId, TripPlaceOrderBody(items)))
      return ApplyResult.Applied(before)
    } finally {
      isApplying = false
    }
  }
}

/**
 * AI 순서 정리 미리보기 · PLAN-09 (디자인 캔버스 '3 플래너 › AiRoute', iOS `AutoArrangeView.swift`)
 * - 위: 지금 순서(회색)와 추천 순서(초록)를 겹쳐 그린 지도 + 두 거리 비교
 * - 아래 시트: 일자 탭 · 줄어드는 거리 · 추천 순서(원래 몇 번이었는지) · '그대로 둘게요' / '이 순서로 적용'
 * 적용은 보고 있는 날만. 일정 상세로 돌아가 '되돌리기' 토스트를 보여줘요
 */
@Composable
fun AutoArrangeScreen(tripId: Long, dayNumber: Int) {
  val viewModel = viewModel(key = "arrange-$tripId") { AutoArrangeViewModel(tripId, dayNumber, PlannerEvents.stashed(tripId)) }
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()
  val scope = rememberCoroutineScope()
  val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

  fun apply(plan: AutoArrangePlan) {
    scope.launch {
      try {
        when (val result = viewModel.apply(plan)) {
          is AutoArrangeViewModel.ApplyResult.Applied -> {
            PlannerEvents.changed()
            PlannerEvents.arranged(PlannerEvents.Arranged(tripId, plan.dayNumber, result.snapshot, plan.currentMeters, plan.proposedMeters))
            backStack.removeLastOrNull()
          }
          AutoArrangeViewModel.ApplyResult.Stale -> toast.show("그사이 장소가 바뀌어서 다시 계산했어요")
          null -> Unit
        }
      } catch (e: ApiError) {
        toast.show("순서를 바꾸지 못했어요. ${e.userMessage}")
      }
    }
  }

  Box(Modifier.fillMaxSize().background(EG.background)) {
    when (val phase = viewModel.phase) {
      AutoArrangeViewModel.Phase.Loading -> EGLoadingView(Modifier.egPixelBackground(EGPattern.PLANNER))
      is AutoArrangeViewModel.Phase.Failed -> EGErrorStateView(
        phase.error,
        Modifier.egPixelBackground(EGPattern.PLANNER),
        retry = viewModel::retry,
        back = { backStack.removeLastOrNull() },
      )
      AutoArrangeViewModel.Phase.Loaded -> {
        val plan = viewModel.currentPlan
        if (plan == null) {
          EGEmptyStateView(
            "순서를 정리할 날이 없어요",
            "장소가 두 곳 이상 담긴 날에 쓸 수 있어요.",
            Modifier.egPixelBackground(EGPattern.PLANNER),
          ) {
            EGButton("일정으로 돌아가기", { backStack.removeLastOrNull() }, role = EGButtonRole.SECONDARY, size = EGButtonSize.SMALL)
          }
        } else {
          // 시트는 손잡이 · 제목을 끌어 지도 위로 펼치거나 내릴 수 있어요 (일정 상세와 같아요)
          ResizableSheetLayout(
            defaultTop = statusTop + 320.dp,
            // 끝까지 펼쳐도 위 거리 비교 카드는 가리지 않게
            minTop = statusTop + 80.dp,
            // 접어도 제목 · 일자 탭 · 결과 · 버튼은 남아요 (목록만 줄어요)
            minSheetHeight = 340.dp,
            contentMinHeight = 340.dp,
            background = { coveredBottom ->
              ArrangeMap(plan, Modifier.fillMaxSize(), topInset = statusTop + 110.dp, bottomInset = coveredBottom + 10.dp)
            },
          ) { handle, _ ->
            ArrangeSheet(
              viewModel,
              plan,
              keep = { backStack.removeLastOrNull() },
              apply = { apply(plan) },
              modifier = Modifier.fillMaxSize(),
              handle = handle,
            )
          }
        }
      }
    }

    Row(
      Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp),
      verticalAlignment = Alignment.Top,
    ) {
      EGIconButton(R.drawable.ic_back, "일정으로 돌아가기", { backStack.removeLastOrNull() })
      Spacer(Modifier.weight(1f))
      val plan = viewModel.currentPlan
      if (viewModel.phase == AutoArrangeViewModel.Phase.Loaded && plan != null) Legend(plan)
    }
    EGToastHost(toast, bottomInset = 110.dp)
  }
}

/** 지금 순서 · AI 추천 거리 비교 */
@Composable
private fun Legend(plan: AutoArrangePlan) {
  val shape = RoundedCornerShape(14.dp)
  Column(
    Modifier
      .width(190.dp)
      .background(EG.surface.copy(alpha = 0.94f), shape)
      .border(1.5.dp, EG.lineSoft, shape)
      .padding(horizontal = 12.dp, vertical = 8.dp)
      .clearAndSetSemantics {
        contentDescription = "지금 순서 ${GeoDistance.text(plan.currentMeters)}, AI 추천 ${GeoDistance.text(plan.proposedMeters)}"
      },
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(Modifier.size(width = 22.dp, height = 3.dp).background(EG.lineDashed))
      Text("지금 순서", style = EGFont.body(12.sp), color = EG.textBody, modifier = Modifier.weight(1f))
      Text(
        GeoDistance.text(plan.currentMeters),
        style = EGFont.body(12.sp, FontWeight.Bold).copy(textDecoration = if (plan.isBetter) TextDecoration.LineThrough else null),
        color = EG.textPlaceholder,
      )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(Modifier.size(width = 22.dp, height = 4.dp).background(EG.green))
      Text("AI 추천", style = EGFont.body(12.sp, FontWeight.Bold), color = EG.greenText, modifier = Modifier.weight(1f))
      Text(GeoDistance.text(plan.proposedMeters), style = EGFont.display(18.sp), color = EG.greenText)
    }
  }
}

@Composable
private fun ArrangeMap(
  plan: AutoArrangePlan,
  modifier: Modifier,
  topInset: androidx.compose.ui.unit.Dp,
  bottomInset: androidx.compose.ui.unit.Dp,
) {
  val context = LocalContext.current
  val density = LocalDensity.current.density
  val bitmaps = remember(context) { MapBitmaps(context, density) }
  KakaoMapBox(
    modifier.semantics {
      contentDescription = "${plan.dayNumber}일차 AI 추천 순서 지도. 지금 ${GeoDistance.text(plan.currentMeters)}, 추천 ${GeoDistance.text(plan.proposedMeters)}"
    },
    topInset = topInset,
    bottomInset = bottomInset,
  ) { map ->
    LaunchedEffect(map, plan) {
      if (map != null) drawArrangement(map, plan, bitmaps, density)
    }
  }
}

private fun drawArrangement(map: KakaoMap, plan: AutoArrangePlan, bitmaps: MapBitmaps, density: Float) {
  fun points(places: List<PlaceSummary>) = MapPoints.fromLatLng(places.map { LatLng.from(it.lat, it.lng) })
  map.shapeManager?.layer?.let { shapes ->
    shapes.removeAll()
    // 지금 순서는 흐린 선, 추천은 그림자 위에 초록 선
    shapes.addPolyline(PolylineOptions.from(points(plan.current.map { it.place }), 3f * density, EG.lineDashed.toArgb()))
    shapes.addPolyline(PolylineOptions.from(points(plan.proposed), 8f * density, EG.greenDeep.copy(alpha = 0.22f).toArgb()))
    shapes.addPolyline(PolylineOptions.from(points(plan.proposed), 4f * density, EG.green.toArgb()))
  }
  map.labelManager?.layer?.let { layer ->
    layer.removeAll()
    plan.proposed.forEachIndexed { index, place ->
      val pin = bitmaps.numberPin(index + 1, 30f, EG.buttonConfirm.toArgb(), EG.outline.toArgb(), EG.onButtonConfirm.toArgb(), 2.5f)
      layer.addLabel(
        LabelOptions.from(LatLng.from(place.lat, place.lng))
          .setStyles(LabelStyles.from(LabelStyle.from(pin).setAnchorPoint(0.5f, 0.5f)))
          .setRank(1000L + index),
      )
    }
  }
  map.fit(plan.proposed.map { LatLng.from(it.lat, it.lng) }, (28 * density).toInt())
}

@Composable
private fun ArrangeSheet(
  viewModel: AutoArrangeViewModel,
  plan: AutoArrangePlan,
  keep: () -> Unit,
  apply: () -> Unit,
  modifier: Modifier,
  handle: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
  Column(
    modifier
      .fillMaxWidth()
      .background(EG.background, shape)
      .border(3.dp, EG.outline, shape)
      .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)
      .navigationBarsPadding(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(handle, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      val badge = RoundedCornerShape(10.dp)
      Box(
        Modifier.size(34.dp).background(EG.greenTint, badge).border(2.dp, EG.green, badge).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
      ) { Text("✦", style = EGFont.body(16.sp, FontWeight.Bold), color = EG.green) }
      Text("AI 순서 정리", style = EGFont.display(24.sp), color = EG.textBody, modifier = Modifier.weight(1f).semantics { heading() })
      Text("미리보기", style = EGType.captionSmall, color = EG.textSecondary)
    }

    if (viewModel.plans.size > 1) DayTabs(viewModel)

    ResultCard(plan)

    LazyColumn(Modifier.weight(1f)) {
      itemsIndexed(plan.proposed, key = { index, _ -> plan.proposedIds.getOrElse(index) { index.toLong() } }) { index, place ->
        ProposedRow(plan, index, place)
      }
    }

    Text(
      "장소 좌표 사이의 직선 거리로 계산했어요. 실제 길 이동 거리와는 달라요.",
      style = EGType.captionSmall,
      color = EG.textPlaceholder,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth(),
    )

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      EGButton("그대로 둘게요", keep, Modifier.weight(1f), role = EGButtonRole.SECONDARY, size = EGButtonSize.LARGE)
      EGButton(
        apply,
        Modifier.weight(1f),
        role = EGButtonRole.CONFIRM,
        size = EGButtonSize.LARGE,
        enabled = plan.isBetter && !viewModel.isApplying,
      ) {
        if (viewModel.isApplying) CircularProgressIndicator(color = EG.onButtonConfirm, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
        else Text("이 순서로 적용", maxLines = 1)
      }
    }
  }
}

@Composable
private fun DayTabs(viewModel: AutoArrangeViewModel) {
  LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
    items(viewModel.plans, key = { it.dayNumber }) { plan ->
      val selected = plan.dayNumber == viewModel.currentPlan?.dayNumber
      Text(
        "${plan.dayNumber}일차 ${TripFormatting.monthDay(plan.day.date)}",
        style = EGFont.display(15.sp),
        color = EG.textTitle,
        modifier = Modifier
          .height(38.dp)
          .background(if (selected) EG.buttonConfirm else EG.surface, CircleShape)
          .border(2.dp, EG.outline, CircleShape)
          .clip(CircleShape)
          .clickable(role = Role.Tab) { viewModel.selectedDay = plan.dayNumber }
          .semantics { this.selected = selected }
          .padding(horizontal = 14.dp, vertical = 8.dp),
      )
    }
  }
}

@Composable
private fun ResultCard(plan: AutoArrangePlan) {
  val shape = RoundedCornerShape(16.dp)
  val saved = plan.currentMeters - plan.proposedMeters
  Row(
    Modifier
      .fillMaxWidth()
      .background(if (plan.isBetter) EG.greenTint else EG.surfaceSunken, shape)
      .border(2.dp, if (plan.isBetter) EG.green else EG.lineSoft, shape)
      .padding(horizontal = 14.dp, vertical = 12.dp)
      .semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      if (plan.isBetter) "-${GeoDistance.text(saved)}" else "0m",
      style = EGFont.display(26.sp),
      color = if (plan.isBetter) EG.green else EG.textPlaceholder,
      maxLines = 1,
    )
    Text(
      if (plan.isBetter) {
        "이 순서로 바꾸면 총 이동이 ${GeoDistance.text(plan.currentMeters)}에서 ${GeoDistance.text(plan.proposedMeters)}로 ${plan.percentSaved}% 줄어요."
      } else {
        "지금 순서가 이미 가장 짧아요. 바꿀 필요 없어요."
      },
      style = EGFont.body(13.sp),
      color = EG.textBody,
    )
  }
}

@Composable
private fun ProposedRow(plan: AutoArrangePlan, index: Int, place: PlaceSummary) {
  val original = plan.originalNumber(index)
  val same = original == index + 1
  Column {
    if (index > 0) {
      Row(Modifier.padding(start = 15.dp).height(24.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).height(24.dp).background(EG.buttonConfirm))
        Text(
          "직선 ${GeoDistance.text(GeoDistance.meters(plan.proposed[index - 1], place))}",
          style = EGFont.body(12.sp, FontWeight.Bold),
          color = EG.greenText,
          modifier = Modifier.padding(start = 19.dp).clearAndSetSemantics {},
        )
      }
    }
    Row(
      Modifier.padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        Modifier.size(32.dp).background(EG.buttonConfirm, CircleShape).border(2.dp, EG.outline, CircleShape),
        contentAlignment = Alignment.Center,
      ) { Text("${index + 1}", style = EGFont.display(16.sp), color = EG.onButtonConfirm) }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        EGLineText(place.title, EGFont.body(15.sp, FontWeight.Bold), EG.textTitle)
        PlaceCategory.name(place.contentTypeId)?.let { Text(it, style = EGType.captionSmall, color = EG.textSecondary) }
      }
      if (original != null) {
        Text(
          if (same) "그대로" else "원래 ${original}번",
          style = EGFont.body(11.sp, FontWeight.Bold),
          color = if (same) EG.textPlaceholder else EG.warningText,
          modifier = Modifier
            .background(if (same) EG.surfaceSunken else EG.warningTint, CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }
  }
}
