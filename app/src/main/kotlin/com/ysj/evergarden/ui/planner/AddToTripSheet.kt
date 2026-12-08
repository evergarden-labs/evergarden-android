package com.ysj.evergarden.ui.planner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGChip
import com.ysj.evergarden.designsystem.EGChipStyle
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFlowRow
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGSheet
import com.ysj.evergarden.designsystem.EGTag
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.PageSize
import com.ysj.evergarden.planner.PlaceSummary
import com.ysj.evergarden.planner.PlannerApi
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.planner.RegionSummary
import com.ysj.evergarden.planner.TripDay
import com.ysj.evergarden.planner.TripDetail
import com.ysj.evergarden.planner.TripFormatting
import com.ysj.evergarden.planner.TripPlaceCreateBody
import com.ysj.evergarden.planner.TripStatus
import com.ysj.evergarden.planner.TripSummary
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.TripCreateForPlaceKey
import kotlinx.coroutines.launch

/**
 * 장소 하나를 내 일정에 담기 (MAP-03 · PLAN-02, iOS `AddToTripModel.swift`) — 지역 상세 '+ 추가' · 장소 상세 '일정에 담기'
 * - 다가오는 · 진행 중 여행만 골라요(지난 여행은 빼요). 이 장소 지역을 지나는 여행이 위로
 * - 여행을 고르면 그 일정 상세를 받아 날짜 칸을 보여 줘요. 이미 그날 담긴 장소면 '담음'
 * - 처음 고르는 날: 여행 중이면 오늘, 아니면 1일차 (이미 담긴 날은 건너뛰어요)
 * - 담으면 POST /trips/{id}/places, 플래너 목록에 알려요
 * - 마지막으로 담은 여행을 기억해 다음에 먼저 골라 둬요 (앱을 켜 둔 동안만)
 */
class AddToTripViewModel(val place: PlaceSummary) : ViewModel() {
  enum class Phase { LOADING, LOADED, FAILED }

  var phase by mutableStateOf(Phase.LOADING)
    private set
  var trips by mutableStateOf<List<TripSummary>>(emptyList())
    private set
  var error by mutableStateOf<ApiError?>(null)
    private set
  var selectedTripId by mutableStateOf<Long?>(null)
    private set
  /** 고른 여행의 날짜들 (받는 중이면 null) */
  var detail by mutableStateOf<TripDetail?>(null)
    private set
  var loadingDetail by mutableStateOf(false)
    private set
  var selectedDay by mutableStateOf<Int?>(null)
  var isSaving by mutableStateOf(false)
    private set
  /** 담기 실패 등 잠깐 보여 줄 말 */
  var message by mutableStateOf<String?>(null)

  private var loaded = false

  /** 이 장소 지역을 지나는 여행인지 — 시군구 코드는 시/도 코드로 시작해요(ADR-004) */
  fun passesHere(trip: TripSummary) =
    trip.regions.any { place.region.code.startsWith(it.code) || it.code.startsWith(place.region.code) }

  /** 이 장소가 이미 담긴 날 */
  fun alreadyIn(day: TripDay) = day.places.any { it.place.placeId == place.placeId }

  val canSave: Boolean
    get() {
      val day = detail?.days?.firstOrNull { it.dayNumber == selectedDay } ?: return false
      return !isSaving && !alreadyIn(day)
    }

  /** 처음 열 때 한 번만 받아요 (새 여행을 만들고 돌아와도 고른 것을 그대로 둬요) */
  fun loadOnce() {
    if (loaded) return
    loaded = true
    viewModelScope.launch { load() }
  }

  fun retry() { viewModelScope.launch { load() } }

  private suspend fun load() {
    phase = Phase.LOADING
    try {
      val page = Api.client.page(PlannerApi.trips(1, PageSize.MAX))
      val open = page.items.filter { it.status != TripStatus.PAST }
      // 이 지역 여행 먼저, 그 안에서는 서버 순서(가까운 여행 먼저) 그대로
      trips = open.filter(::passesHere) + open.filterNot(::passesHere)
      error = null
      phase = Phase.LOADED
      val preferred = trips.firstOrNull { it.tripId == lastTripId } ?: trips.firstOrNull(::passesHere)
      if (selectedTripId == null && preferred != null) select(preferred.tripId)
    } catch (e: ApiError) {
      error = e
      phase = Phase.FAILED
    }
  }

  fun pick(tripId: Long) { viewModelScope.launch { select(tripId) } }

  private suspend fun select(tripId: Long) {
    if (tripId == selectedTripId && detail != null) return
    selectedTripId = tripId
    detail = null
    selectedDay = null
    loadingDetail = true
    try {
      val fetched = Api.client.data(PlannerApi.trip(tripId))
      if (selectedTripId == tripId) use(fetched)
    } catch (e: ApiError) {
      if (selectedTripId == tripId) {
        message = e.userMessage
        selectedTripId = null
      }
    } finally {
      if (selectedTripId == tripId) loadingDetail = false
    }
  }

  /** 방금 만든 여행 — 목록 맨 위에 넣고 바로 골라요 */
  fun created(detail: TripDetail) {
    val summary = detail.toSummary()
    trips = listOf(summary) + trips.filterNot { it.tripId == summary.tripId }
    phase = Phase.LOADED
    selectedTripId = detail.tripId
    use(detail)
  }

  private fun use(detail: TripDetail) {
    this.detail = detail
    loadingDetail = false
    val todayNumber = detail.days.firstOrNull { it.date == TripFormatting.today() }?.dayNumber
    val candidates = listOfNotNull(todayNumber) + detail.days.map { it.dayNumber }
    selectedDay = candidates.firstOrNull { number -> detail.days.firstOrNull { it.dayNumber == number }?.let { !alreadyIn(it) } == true }
      ?: detail.days.firstOrNull()?.dayNumber
  }

  /** 담았으면 안내 문구, 못 담았으면 null ([message]에 이유) */
  suspend fun save(): String? {
    val detail = detail ?: return null
    val day = selectedDay ?: return null
    if (!canSave) return null
    isSaving = true
    return try {
      Api.client.data(PlannerApi.addTripPlace(detail.tripId, TripPlaceCreateBody(place.placeId, day)))
      lastTripId = detail.tripId
      PlannerEvents.changed()
      "‘${detail.title}’ ${day}일차에 담았어요"
    } catch (e: ApiError) {
      message = e.userMessage
      null
    } finally {
      isSaving = false
    }
  }

  private companion object {
    var lastTripId: Long? = null
  }
}

/**
 * '새 여행 만들기'로 갔다가 돌아오는 길 — 시트는 새 화면 위에 남지 않도록 닫고 가고,
 * 여행을 만들면 부른 화면이 같은 장소로 시트를 다시 열어 그 여행을 골라 둬요
 */
object AddToTripFlow {
  /** 새 여행 화면 여행지 추천 (이 장소의 시/도 · 시군구) */
  var suggestions: List<RegionSummary> = emptyList()
    private set
  private var waiting: PlaceSummary? = null
  private var created: TripDetail? = null

  fun startCreating(place: PlaceSummary) {
    waiting = place
    created = null
    val regions = mutableListOf(place.region)
    RegionCatalog.shared.parent(of = place.region)?.let { regions.add(0, it) }
    suggestions = regions
  }

  fun finished(detail: TripDetail) { created = detail }

  /** 돌아온 화면이 한 번만 꺼내요. 만들지 않고 닫았으면 null */
  fun takeReturn(): Pair<PlaceSummary, TripDetail>? {
    val place = waiting ?: return null
    val detail = created ?: return null
    waiting = null
    created = null
    return place to detail
  }
}

/**
 * 일정에 담기 시트를 띄우는 화면이 쓰는 도우미. [addingPlace]가 있으면 시트를 열어요.
 * 새 여행을 만들고 돌아오면 같은 장소로 시트를 다시 열어요
 */
@Composable
fun AddToTripHost(addingPlace: PlaceSummary?, onChange: (PlaceSummary?) -> Unit, onAdded: (String) -> Unit) {
  LaunchedEffect(Unit) {
    val (place, detail) = AddToTripFlow.takeReturn() ?: return@LaunchedEffect
    onChange(place)
    pendingCreated = detail
  }
  if (addingPlace != null) {
    AddToTripSheet(addingPlace, onDismiss = { onChange(null) }, onAdded = { onAdded(it); onChange(null) })
  }
}

/** 새 여행을 만들고 돌아왔을 때 시트의 뷰모델에 한 번 넘겨요 */
private var pendingCreated: TripDetail? = null

@Composable
private fun AddToTripSheet(place: PlaceSummary, onDismiss: () -> Unit, onAdded: (String) -> Unit) {
  val viewModel = viewModel(key = "add-to-trip-${place.placeId}") { AddToTripViewModel(place) }
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()

  LaunchedEffect(viewModel) {
    pendingCreated?.let {
      pendingCreated = null
      viewModel.created(it)
    }
    viewModel.loadOnce()
  }

  EGSheet("일정에 담기", onDismiss) {
    Text(place.title, style = EGFont.body(13.sp), color = EG.textSecondary, maxLines = 1, modifier = Modifier.padding(bottom = 16.dp))
    when (viewModel.phase) {
      AddToTripViewModel.Phase.LOADING -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = EG.textSecondary, strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
      }
      AddToTripViewModel.Phase.FAILED -> viewModel.error?.let { EGErrorStateView(it, retry = viewModel::retry, back = onDismiss) }
      AddToTripViewModel.Phase.LOADED -> {
        Text("어느 여행에 담을까요?", style = EGFont.body(14.sp, FontWeight.Bold), color = EG.textBody)
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          if (viewModel.trips.isEmpty()) {
            Text("다가오는 여행이 없어요. 새 여행을 만들어 담아 보세요.", style = EGFont.body(13.sp), color = EG.textSecondary)
          }
          viewModel.trips.forEach { trip -> TripCard(trip, viewModel) }
          EGButton(
            {
              AddToTripFlow.startCreating(place)
              onDismiss()
              backStack.add(TripCreateForPlaceKey)
            },
            Modifier.fillMaxWidth(),
            role = if (viewModel.trips.isEmpty()) EGButtonRole.PRIMARY else EGButtonRole.SECONDARY,
            enabled = !viewModel.isSaving,
          ) {
            EGIcon(R.drawable.ic_plus, tint = EG.textTitle, size = 18.dp)
            Text("새 여행 만들기", modifier = Modifier.padding(start = 6.dp))
          }
        }
        if (viewModel.selectedTripId != null) {
          Spacer(Modifier.height(22.dp))
          Text("며칠째에 담을까요?", style = EGFont.body(14.sp, FontWeight.Bold), color = EG.textBody)
          Spacer(Modifier.height(10.dp))
          val detail = viewModel.detail
          if (detail != null) {
            EGFlowRow(spacing = 6.dp) {
              detail.days.forEach { day -> DayChip(day, viewModel) }
            }
          } else if (viewModel.loadingDetail) {
            Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(color = EG.textSecondary, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
            }
          }
        }
        viewModel.message?.let {
          Spacer(Modifier.height(12.dp))
          Text(it, style = EGFont.body(13.sp, FontWeight.Bold), color = EG.errorText)
        }
        if (viewModel.trips.isNotEmpty()) {
          Spacer(Modifier.height(20.dp))
          EGButton(
            {
              viewModel.message = null
              scope.launch { viewModel.save()?.let(onAdded) }
            },
            Modifier.fillMaxWidth(),
            size = EGButtonSize.LARGE,
            enabled = viewModel.canSave,
          ) {
            if (viewModel.isSaving) CircularProgressIndicator(color = EG.textTitle, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
            else Text(viewModel.selectedDay?.let { "${it}일차에 담기" } ?: "여행과 날짜를 골라 주세요")
          }
        }
      }
    }
  }
}

@Composable
private fun TripCard(trip: TripSummary, viewModel: AddToTripViewModel) {
  val selected = trip.tripId == viewModel.selectedTripId
  val shape = RoundedCornerShape(16.dp)
  val regions = trip.regions.joinToString(" · ") { RegionCatalog.shared.displayName(it) }
  Row(
    Modifier
      .fillMaxWidth()
      .background(EG.surface, shape)
      .border(2.dp, if (selected) EG.green else EG.lineSoft, shape)
      .clickable(enabled = !viewModel.isSaving, role = Role.RadioButton) { viewModel.pick(trip.tripId) }
      .semantics { this.selected = selected }
      .padding(12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(trip.title, style = EGFont.body(15.sp, FontWeight.Bold), color = EG.textTitle, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
        if (viewModel.passesHere(trip)) EGTag("이 지역")
      }
      Text(
        "${TripFormatting.period(trip.startDate, trip.endDate)} · ${TripFormatting.length(trip.startDate, trip.endDate)}",
        style = EGType.captionSmall, color = EG.textSecondary,
      )
      if (regions.isNotEmpty()) Text(regions, style = EGType.captionSmall, color = EG.textSecondary, maxLines = 1)
    }
    TripFormatting.dday(trip.startDate, trip.status)?.let {
      Text(it, style = EGFont.body(12.sp, FontWeight.Bold), color = EG.greenText)
    }
    // 고름 표시 (동그라미)
    Box(
      Modifier
        .size(20.dp)
        .border(2.dp, if (selected) EG.green else EG.lineMuted, CircleShape)
        .padding(4.dp)
        .background(if (selected) EG.green else EG.surface, CircleShape),
    )
  }
}

@Composable
private fun DayChip(day: TripDay, viewModel: AddToTripViewModel) {
  val done = viewModel.alreadyIn(day)
  val selected = viewModel.selectedDay == day.dayNumber
  val title = if (done) "${day.dayNumber}일차 ✓ 담음" else "${day.dayNumber}일차 · ${TripFormatting.monthDay(day.date)}"
  EGChip(
    title,
    Modifier
      .alpha(if (done) 0.55f else 1f)
      .semantics { contentDescription = if (done) "${day.dayNumber}일차, 이미 담음" else "${day.dayNumber}일차, ${TripFormatting.monthDay(day.date)}" },
    style = if (selected && !done) EGChipStyle.FILTER_ON else EGChipStyle.FILTER_OFF,
    onClick = if (done || viewModel.isSaving) null else ({ viewModel.selectedDay = day.dayNumber }),
  )
}
