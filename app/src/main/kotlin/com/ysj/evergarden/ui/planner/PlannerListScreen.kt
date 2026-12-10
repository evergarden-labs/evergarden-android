package com.ysj.evergarden.ui.planner

import com.ysj.evergarden.ui.tabs.tabBarInset
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.SubcomposeAsyncImage
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGCardStyle
import com.ysj.evergarden.designsystem.EGEmptyStateTop
import com.ysj.evergarden.designsystem.EGEmptyStateView
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFlowRow
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGLineText
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGTag
import com.ysj.evergarden.designsystem.EGTagTone
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egCard
import com.ysj.evergarden.designsystem.egCardClickable
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.planner.PlannerApi
import com.ysj.evergarden.planner.RegionSummary
import com.ysj.evergarden.planner.TripFormatting
import com.ysj.evergarden.planner.TripStatus
import com.ysj.evergarden.planner.TripSummary
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.TripCreateKey
import com.ysj.evergarden.ui.TripDetailKey
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * 일정 목록 화면의 상태 (PLAN-11, iOS `PlannerListModel.swift`). 번호 방식 목록이라 아래로 내리면 다음 페이지를 이어 붙여요.
 *
 * - 처음 불러오기 실패 → 화면 전체를 오류 화면으로
 * - 이미 목록이 있는데 새로고침 · 다음 페이지 실패 → 목록은 두고 토스트로만
 */
class PlannerListViewModel : ViewModel() {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
  }

  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  var trips by mutableStateOf<List<TripSummary>>(emptyList())
    private set
  var isRefreshing by mutableStateOf(false)
    private set
  var isLoadingMore by mutableStateOf(false)
    private set

  // 상세 화면에 가려져 듣는 쪽이 없는 동안 온 문구도 돌아오면 보이도록 쌓아 둬요
  private val _messages = Channel<String>(Channel.BUFFERED)
  /** 토스트로 보여줄 문구 */
  val messages = _messages.receiveAsFlow()

  private var page = 0
  private var hasNext = true

  /** 다가오는 · 진행 중 여행 (서버가 시작일 순으로 줘요) */
  val upcoming get() = trips.filter { it.status != TripStatus.PAST }
  /** 지난 여행 (서버가 최근 순으로 줘요) */
  val past get() = trips.filter { it.status == TripStatus.PAST }

  init {
    viewModelScope.launch { reload() }
    viewModelScope.launch {
      PlannerEvents.events.collect { event ->
        when (event) {
          PlannerEvents.Event.Changed -> reload()
          is PlannerEvents.Event.Deleted -> {
            trips = trips.filterNot { it.tripId == event.tripId }
            _messages.send("일정을 삭제했어요")
          }
        }
      }
    }
  }

  /** 당겨서 새로고침 · 다시 시도 · 일정을 만들거나 지운 뒤 */
  suspend fun reload(pulled: Boolean = false) {
    if (trips.isEmpty()) phase = Phase.Loading
    if (pulled) isRefreshing = true
    try {
      val first = Api.client.page(PlannerApi.trips(1))
      trips = first.items
      page = 1
      hasNext = first.meta.hasNext
      phase = Phase.Loaded
    } catch (e: ApiError) {
      if (trips.isEmpty()) phase = Phase.Failed(e) else _messages.send(e.userMessage)
    } finally {
      isRefreshing = false
    }
  }

  fun refresh() { viewModelScope.launch { reload(pulled = true) } }
  fun retry() { viewModelScope.launch { reload() } }

  /** 목록 끝에 닿으면 다음 페이지 */
  fun loadMoreIfNeeded(current: TripSummary) {
    if (!hasNext || isLoadingMore || current.tripId != trips.lastOrNull()?.tripId) return
    isLoadingMore = true
    viewModelScope.launch {
      try {
        val next = Api.client.page(PlannerApi.trips(page + 1))
        // 그사이 새로고침 등으로 겹친 항목은 빼고 붙여요
        val known = trips.map { it.tripId }.toSet()
        trips = trips + next.items.filterNot { it.tripId in known }
        page += 1
        hasNext = next.meta.hasNext
      } catch (e: ApiError) {
        _messages.send(e.userMessage)
      } finally {
        isLoadingMore = false
      }
    }
  }

  companion object {
    /** 예전 일정에 담은 지역을 많이 담은 순으로 (같으면 최근 일정 것 먼저) — '자주 가는 곳' */
    fun frequentRegions(trips: List<TripSummary>, limit: Int = 3): List<RegionSummary> {
      val count = linkedMapOf<String, Pair<RegionSummary, Int>>()
      for (region in trips.flatMap { it.regions }) {
        val (r, n) = count[region.code] ?: (region to 0)
        count[region.code] = r to n + 1
      }
      // linkedMap이라 먼저 나온 것이 앞 — sortedBy는 안정 정렬이라 같은 수면 그 순서를 지켜요
      return count.values.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    /** 새 일정 화면에 넘길 '자주 가는 곳' (목록 화면이 마지막으로 받은 것) */
    var lastSuggestions: List<RegionSummary> = emptyList()
  }
}

/** 플래너 탭 — 일정 목록 (디자인 캔버스 '3 플래너 › PlannerList') */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlannerListScreen(viewModel: PlannerListViewModel = viewModel()) {
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()
  val openCreate: () -> Unit = {
    PlannerListViewModel.lastSuggestions = PlannerListViewModel.frequentRegions(viewModel.trips)
    backStack.add(TripCreateKey)
  }

  LaunchedEffect(viewModel) { viewModel.messages.collect { toast.show(it) } }

  Box(Modifier.fillMaxSize().egPixelBackground(EGPattern.PLANNER)) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
      // 머리
      Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Image(
          bitmap = ImageBitmap.imageResource(R.drawable.pixel_icon_planner),
          contentDescription = null,
          filterQuality = FilterQuality.None,
          modifier = Modifier.height(30.dp),
        )
        Text(
          "여행 플래너",
          style = EGType.screenTitle,
          color = EG.textBody,
          modifier = Modifier.padding(start = 8.dp).weight(1f).semantics { heading() },
        )
        EGButton("+ 새 일정", openCreate, role = EGButtonRole.CONFIRM, size = EGButtonSize.SMALL)
      }

      when (val phase = viewModel.phase) {
        PlannerListViewModel.Phase.Loading -> EGLoadingView()
        is PlannerListViewModel.Phase.Failed -> EGErrorStateView(phase.error, retry = viewModel::retry)
        PlannerListViewModel.Phase.Loaded -> PullToRefreshBox(
          isRefreshing = viewModel.isRefreshing,
          onRefresh = viewModel::refresh,
          modifier = Modifier.fillMaxSize(),
        ) {
          if (viewModel.trips.isEmpty()) {
            // 당겨서 새로고침이 되도록 스크롤 가능한 칸 안에
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = tabBarInset(16.dp))) {
              EGEmptyStateView("아직 여행 계획이 없어요", "여행지와 기간을 정해서\n첫 일정을 만들어 보세요.", Modifier.padding(top = EGEmptyStateTop)) {
                EGButton("+ 새 일정", openCreate, role = EGButtonRole.CONFIRM, size = EGButtonSize.SMALL)
              }
            }
          } else {
            TripList(viewModel) { backStack.add(TripDetailKey(it.tripId)) }
          }
        }
      }
    }
    EGToastHost(toast)
  }
}

@Composable
private fun TripList(viewModel: PlannerListViewModel, open: (TripSummary) -> Unit) {
  val upcoming = viewModel.upcoming
  val past = viewModel.past
  LazyColumn(
    // 아래는 하단 탭 바 높이만큼 비워요
    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = tabBarInset(16.dp)),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize(),
  ) {
    if (upcoming.isNotEmpty()) {
      item(key = "upcoming") { SectionTitle("다가오는 여행", EG.green) }
      items(upcoming, key = { it.tripId }) { trip ->
        LaunchedEffect(trip.tripId) { viewModel.loadMoreIfNeeded(trip) }
        UpcomingTripCard(trip, Modifier.egCardClickable { open(trip) })
      }
    }
    if (past.isNotEmpty()) {
      item(key = "past") {
        SectionTitle("지난 여행", EG.textSecondary, Modifier.padding(top = if (upcoming.isEmpty()) 0.dp else 12.dp))
      }
      items(past, key = { it.tripId }) { trip ->
        LaunchedEffect(trip.tripId) { viewModel.loadMoreIfNeeded(trip) }
        PastTripCard(trip, Modifier.egCardClickable { open(trip) })
      }
    }
    if (viewModel.isLoadingMore) {
      item(key = "more") {
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = EG.textSecondary, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
        }
      }
    }
  }
}

@Composable
private fun SectionTitle(title: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
  Text(
    title,
    style = EGFont.body(15.sp, FontWeight.Bold),
    color = color,
    modifier = modifier.padding(top = 4.dp).semantics { heading() },
  )
}

/** 다가오는 여행 — 진한 테두리 카드, 큰 사진, D-day */
@Composable
private fun UpcomingTripCard(trip: TripSummary, modifier: Modifier = Modifier) {
  val dday = TripFormatting.dday(trip.startDate, trip.status)
  val period = "${TripFormatting.period(trip.startDate, trip.endDate)} · ${TripFormatting.length(trip.startDate, trip.endDate)}"
  Row(
    modifier
      .fillMaxWidth()
      .egCard(EGCardStyle.EMPHASIZED, padding = 12.dp, radius = 20.dp)
      .clearAndSetSemantics { contentDescription = listOfNotNull(trip.title, dday, period, "${trip.placeCount}곳").joinToString(", ") },
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    TripThumbnail(trip.thumbnailUrl, 84.dp, 12.dp)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EGLineText(trip.title, EGType.cardTitle, EG.textBody, Modifier.weight(1f))
        if (dday != null) EGTag(dday, tone = if (trip.status == TripStatus.ONGOING) EGTagTone.GREEN else EGTagTone.ALERT)
      }
      Text(period, style = EGType.caption, color = EG.textSecondary)
      EGFlowRow(spacing = 5.dp) {
        trip.regions.forEach { EGTag(it.name) }
        Text("· ${trip.placeCount}곳", style = EGType.captionSmall, color = EG.textSecondary)
      }
    }
  }
}

/** 지난 여행 — 흐린 카드, 작은 사진, 아카이브 연결 여부 */
@Composable
private fun PastTripCard(trip: TripSummary, modifier: Modifier = Modifier) {
  val archive = if (trip.linkedArchiveId != null) "아카이브 연결됨" else "아카이브 없음"
  Row(
    modifier
      .fillMaxWidth()
      .egCard(EGCardStyle.MUTED, padding = 12.dp, radius = 18.dp)
      .clearAndSetSemantics {
        contentDescription = "${trip.title}, ${TripFormatting.period(trip.startDate, trip.endDate)}, ${trip.placeCount}곳, $archive"
      },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    TripThumbnail(trip.thumbnailUrl, 56.dp, 10.dp, faded = true)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      EGLineText(trip.title, EGFont.body(15.sp, FontWeight.Bold), EG.textBody)
      Text("${TripFormatting.period(trip.startDate, trip.endDate)} · ${trip.placeCount}곳", style = EGType.captionSmall, color = EG.textSecondary)
    }
    EGTag(archive, tone = if (trip.linkedArchiveId != null) EGTagTone.GREEN else EGTagTone.NEUTRAL)
  }
}

/** 일정 대표 사진. 없거나 못 불러오면 플래너 아이콘 */
@Composable
private fun TripThumbnail(url: String?, size: Dp, radius: Dp, faded: Boolean = false) {
  val shape = RoundedCornerShape(radius)
  val fallback = @Composable {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Image(
        bitmap = ImageBitmap.imageResource(R.drawable.pixel_icon_planner),
        contentDescription = null,
        filterQuality = FilterQuality.None,
        alpha = 0.6f,
        modifier = Modifier.padding(size * 0.22f),
      )
    }
  }
  Box(
    Modifier
      .size(size)
      .clip(shape)
      .background(EG.surfaceMuted)
      .border(2.dp, EG.lineSoft, shape),
  ) {
    if (url == null) fallback() else SubcomposeAsyncImage(
      model = url,
      contentDescription = null,
      contentScale = ContentScale.Crop,
      colorFilter = if (faded) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.6f) }) else null,
      loading = { fallback() },
      error = { fallback() },
      modifier = Modifier.fillMaxSize(),
    )
  }
}
