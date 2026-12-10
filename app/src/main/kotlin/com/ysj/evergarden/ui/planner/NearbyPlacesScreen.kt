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
import com.kakao.vectormap.shape.DotPoints
import com.kakao.vectormap.shape.MapPoints
import com.kakao.vectormap.shape.PolygonOptions
import com.kakao.vectormap.shape.PolygonStyle
import com.kakao.vectormap.shape.PolylineOptions
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGBanner
import com.ysj.evergarden.designsystem.EGBannerKind
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGChip
import com.ysj.evergarden.designsystem.EGChipStyle
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGLineText
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.network.PageSize
import com.ysj.evergarden.planner.GeoDistance
import com.ysj.evergarden.planner.PlaceCategory
import com.ysj.evergarden.planner.PlaceSummary
import com.ysj.evergarden.planner.PlannerApi
import com.ysj.evergarden.planner.TripDay
import com.ysj.evergarden.planner.TripDetail
import com.ysj.evergarden.planner.TripFormatting
import com.ysj.evergarden.planner.TripPlaceCreateBody
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.PlaceDetailKey
import kotlinx.coroutines.launch

/**
 * 주변 5km 추천 상태 (PLAN-08, iOS `NearbyPlacesModel.swift`)
 * - 그날 담긴 장소마다 반경 5km 안, 이미 담은 곳은 빼고 가까운 순 (서버가 골라요)
 * - 분류로 거르기는 받은 목록 안에서. 보이는 게 적으면 다음 쪽을 더 받아요
 * - 고른 순서대로 그날 끝에 담아요
 */
class NearbyPlacesViewModel(val tripId: Long, val dayNumber: Int, initialTrip: TripDetail?) : ViewModel() {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
  }

  var trip by mutableStateOf(initialTrip)
    private set
  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  private var all by mutableStateOf<List<PlaceSummary>>(emptyList())
  var category by mutableStateOf<String?>(null)
  var selected by mutableStateOf<List<Long>>(emptyList())
    private set
  var isAdding by mutableStateOf(false)
    private set
  var isLoadingMore by mutableStateOf(false)
    private set

  private var page = 0
  private var hasNext = false

  val day: TripDay? get() = trip?.days?.firstOrNull { it.dayNumber == dayNumber }
  val stops: List<PlaceSummary> get() = day?.places?.map { it.place }.orEmpty()

  /** 지도 · 목록에 보이는 추천 (분류로 거른 뒤 앞에서 [VISIBLE]곳) */
  val visible: List<PlaceSummary>
    get() = all.filter { category == null || it.contentTypeId == category }.take(VISIBLE)

  val selectedPlaces: List<PlaceSummary> get() = selected.mapNotNull { id -> all.firstOrNull { it.placeId == id } }

  init {
    viewModelScope.launch { load() }
  }

  suspend fun load() {
    phase = Phase.Loading
    try {
      if (trip == null) trip = Api.client.data(PlannerApi.trip(tripId))
      val first = Api.client.page(PlannerApi.nearbyPlaces(tripId, dayNumber, 1, PageSize.MAX))
      all = first.items
      page = 1
      hasNext = first.meta.hasNext
      phase = Phase.Loaded
      fillIfNeeded()
    } catch (e: ApiError) {
      phase = Phase.Failed(e)
    }
  }

  fun retry() { viewModelScope.launch { load() } }

  fun selectCategory(id: String?) {
    category = id
    viewModelScope.launch { fillIfNeeded() }
  }

  /** 거른 결과가 [VISIBLE]곳보다 적으면 다음 쪽을 받아 채워요 (최대 [MAX_PAGES]쪽) */
  private suspend fun fillIfNeeded() {
    if (isLoadingMore) return
    isLoadingMore = true
    try {
      while (hasNext && page < MAX_PAGES && visible.size < VISIBLE) {
        val next = Api.client.page(PlannerApi.nearbyPlaces(tripId, dayNumber, page + 1, PageSize.MAX))
        val known = all.map { it.placeId }.toSet()
        all = all + next.items.filterNot { it.placeId in known }
        page += 1
        hasNext = next.meta.hasNext
      }
    } catch (_: ApiError) {
      // 더 못 받아도 받은 만큼 보여줘요
    } finally {
      isLoadingMore = false
    }
  }

  fun toggle(place: PlaceSummary) {
    selected = if (place.placeId in selected) selected - place.placeId else selected + place.placeId
  }

  /** 가장 가까운 그날 장소 (번호는 1부터) · 거리 */
  fun nearestStop(place: PlaceSummary): Pair<Int, Double>? =
    stops.mapIndexed { index, stop -> (index + 1) to GeoDistance.meters(stop, place) }.minByOrNull { it.second }

  /**
   * 고른 장소를 차례로 그날 끝에 담아요. 담은 수를 돌려줘요.
   * 담은 것은 고른 목록 · 추천 목록에서 빼요 (다시 누르면 그 나머지만)
   */
  suspend fun addSelected(): Result {
    if (isAdding || selected.isEmpty()) return Result(0, 0, null)
    isAdding = true
    val targets = selectedPlaces
    var added = 0
    var lastError: ApiError? = null
    try {
      for (place in targets) {
        try {
          Api.client.data(PlannerApi.addTripPlace(tripId, TripPlaceCreateBody(place.placeId, dayNumber)))
          added += 1
          selected = selected - place.placeId
          all = all.filterNot { it.placeId == place.placeId }
        } catch (e: ApiError) {
          lastError = e
          // 일정이 지워졌거나 하루 한도를 넘으면 더 해도 안 돼요
          if (e.code == ApiErrorCode.TRIP_NOT_FOUND) break
        }
      }
    } finally {
      isAdding = false
    }
    if (added > 0) PlannerEvents.changed()
    return Result(added, targets.size, lastError)
  }

  data class Result(val added: Int, val requested: Int, val error: ApiError?)

  companion object {
    const val VISIBLE = 15
    const val MAX_PAGES = 4
    const val RADIUS_METERS = 5_000.0
  }
}

/**
 * 주변 5km 추천 · PLAN-08 (디자인 캔버스 '3 플래너 › Nearby', iOS `NearbyPlacesView.swift`)
 * - 위 지도: 그날 장소마다 5km 원 · 동선 · 추천 장소 초록 번호 · 고른 곳은 가장 가까운 장소와 이어 보여요
 * - 아래 목록: 분류 칩 · 추천 줄(누르면 고르기, 사진을 누르면 장소 상세) · 'N곳 N일차에 추가'
 */
@Composable
fun NearbyPlacesScreen(tripId: Long, dayNumber: Int) {
  val viewModel = viewModel(key = "nearby-$tripId-$dayNumber") { NearbyPlacesViewModel(tripId, dayNumber, PlannerEvents.stashed(tripId)) }
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()
  val scope = rememberCoroutineScope()
  val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

  fun add() {
    scope.launch {
      val result = viewModel.addSelected()
      when {
        result.requested == 0 -> Unit
        result.added == result.requested -> {
          PlannerEvents.messageForDetail("${dayNumber}일차에 ${result.added}곳을 담았어요")
          backStack.removeLastOrNull()
        }
        result.added > 0 -> toast.show("${result.added}곳만 담았어요. ${result.error?.userMessage.orEmpty()}".trim())
        else -> toast.show("담지 못했어요. ${result.error?.userMessage.orEmpty()}".trim())
      }
    }
  }

  Box(Modifier.fillMaxSize().background(EG.background)) {
    // 시트는 손잡이 · 제목을 끌어 지도 위로 펼치거나 내릴 수 있어요 (ResizableSheetLayout)
    ResizableSheetLayout(
      defaultTop = statusTop + 310.dp,
      minTop = statusTop + 60.dp,
      // 접어도 제목 · 분류 · '추가' 버튼은 남아요 (목록만 줄어요)
      minSheetHeight = 260.dp,
      background = { coveredBottom ->
        NearbyMap(viewModel, Modifier.fillMaxSize(), topInset = statusTop + 60.dp, bottomInset = coveredBottom + 10.dp)
      },
    ) { handle, _ ->
      NearbySheet(
        viewModel,
        open = { backStack.add(PlaceDetailKey(it)) },
        add = ::add,
        modifier = Modifier.fillMaxSize(),
        handle = handle,
      )
    }
    Row(
      Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      EGIconButton(R.drawable.ic_back, "뒤로", { backStack.removeLastOrNull() })
      Spacer(Modifier.weight(1f))
      Legend()
      Spacer(Modifier.weight(1f))
      Box(Modifier.size(44.dp))
    }
    EGToastHost(toast, bottomInset = 100.dp)
  }
}

/** 지도 범례 (빨강 = 일정 장소, 초록 = 추천) */
@Composable
private fun Legend() {
  Row(
    Modifier
      .background(EG.surface.copy(alpha = 0.94f), CircleShape)
      .border(1.5.dp, EG.lineSoft, CircleShape)
      .padding(horizontal = 12.dp, vertical = 6.dp)
      .clearAndSetSemantics {},
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(Modifier.size(10.dp).background(EG.buttonPrimary, CircleShape).border(1.5.dp, EG.outline, CircleShape))
    Text("일정", style = EGType.micro, color = EG.textBody)
    Box(Modifier.size(10.dp).background(EG.green, CircleShape))
    Text("추천", style = EGType.micro, color = EG.textBody)
    Box(Modifier.size(width = 14.dp, height = 2.dp).background(EG.green))
    Text("5km", style = EGType.micro, color = EG.textBody)
  }
}

@Composable
private fun NearbyMap(
  viewModel: NearbyPlacesViewModel,
  modifier: Modifier,
  topInset: androidx.compose.ui.unit.Dp,
  bottomInset: androidx.compose.ui.unit.Dp = 0.dp,
) {
  val context = LocalContext.current
  val density = LocalDensity.current.density
  val bitmaps = remember(context) { MapBitmaps(context, density) }
  val stops = viewModel.stops
  val visible = viewModel.visible
  val selected = viewModel.selected
  KakaoMapBox(
    modifier.semantics { contentDescription = "${viewModel.dayNumber}일차 주변 추천 지도, 일정 장소 ${stops.size}곳, 추천 ${visible.size}곳" },
    topInset = topInset,
    bottomInset = bottomInset,
  ) { map ->
    // 카메라는 장소가 바뀔 때만, 그림은 거르기 · 고르기마다 새로
    LaunchedEffect(map, stops.map { it.placeId }) {
      if (map != null) fitStops(map, stops, density)
    }
    LaunchedEffect(map, stops.map { it.placeId }, visible.map { it.placeId }, selected) {
      if (map != null) drawLabels(map, viewModel, stops, visible, selected.toSet(), bitmaps, density)
    }
  }
}

private fun fitStops(map: KakaoMap, stops: List<PlaceSummary>, density: Float) {
  val points = stops.flatMap { circleCorners(it.lat, it.lng, NearbyPlacesViewModel.RADIUS_METERS) }
  map.fit(points, (10 * density).toInt())
}

/** 5km 원 · 동선 · 고른 추천과 가장 가까운 장소를 잇는 선 */
private fun drawShapes(map: KakaoMap, stops: List<PlaceSummary>, links: List<Pair<PlaceSummary, PlaceSummary>>, density: Float) {
  val shapes = map.shapeManager?.layer ?: return
  shapes.removeAll()
  stops.forEach { stop ->
    shapes.addPolygon(
      PolygonOptions.from(
        DotPoints.fromCircle(LatLng.from(stop.lat, stop.lng), NearbyPlacesViewModel.RADIUS_METERS.toFloat()),
        PolygonStyle.from(EG.green.copy(alpha = 0.08f).toArgb(), 2 * density, EG.green.toArgb()),
      ),
    )
  }
  if (stops.size >= 2) {
    shapes.addPolyline(PolylineOptions.from(MapPoints.fromLatLng(stops.map { LatLng.from(it.lat, it.lng) }), 3f * density, EG.errorLine.toArgb()))
  }
  links.forEach { (stop, place) ->
    shapes.addPolyline(
      PolylineOptions.from(
        MapPoints.fromLatLng(listOf(LatLng.from(stop.lat, stop.lng), LatLng.from(place.lat, place.lng))),
        2.5f * density,
        EG.green.toArgb(),
      ),
    )
  }
}

private fun drawLabels(
  map: KakaoMap,
  viewModel: NearbyPlacesViewModel,
  stops: List<PlaceSummary>,
  visible: List<PlaceSummary>,
  selected: Set<Long>,
  bitmaps: MapBitmaps,
  density: Float,
) {
  // 고른 추천은 가장 가까운 일정 장소와 선으로 이어요
  val links = visible.filter { it.placeId in selected }.mapNotNull { place ->
    viewModel.nearestStop(place)?.let { (number, _) -> stops[number - 1] to place }
  }
  drawShapes(map, stops, links, density)
  val layer = map.labelManager?.layer ?: return
  layer.removeAll()
  visible.forEachIndexed { index, place ->
    val picked = place.placeId in selected
    val bitmap = bitmaps.numberPin(
      index + 1,
      if (picked) 28f else 22f,
      (if (picked) EG.green else EG.surface).toArgb(),
      EG.green.toArgb(),
      (if (picked) EG.surface else EG.greenText).toArgb(),
      2f,
    )
    layer.addLabel(
      LabelOptions.from(LatLng.from(place.lat, place.lng))
        .setStyles(LabelStyles.from(LabelStyle.from(bitmap).setAnchorPoint(0.5f, 0.5f)))
        .setRank(if (picked) 900L + index else 100L + index),
    )
  }
  stops.forEachIndexed { index, stop ->
    layer.addLabel(
      LabelOptions.from(LatLng.from(stop.lat, stop.lng))
        .setStyles(LabelStyles.from(LabelStyle.from(bitmaps.coursePin(index + 1, 28f)).setAnchorPoint(0.5f, 0.5f)))
        .setRank(1000L + index),
    )
  }
}

@Composable
private fun NearbySheet(
  viewModel: NearbyPlacesViewModel,
  open: (PlaceSummary) -> Unit,
  add: () -> Unit,
  modifier: Modifier,
  handle: Modifier,
) {
  val shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
  Column(
    modifier
      .fillMaxWidth()
      .background(EG.background, shape)
      .border(3.dp, EG.outline, shape)
      .padding(top = 18.dp)
      .navigationBarsPadding(),
  ) {
    // 제목 — 여기를 끌어 시트 높이를 바꿔요
    Column(handle.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text("주변 추천 장소", style = EGFont.display(22.sp), color = EG.textTitle, modifier = Modifier.semantics { heading() })
      val date = viewModel.day?.date?.let { " " + TripFormatting.monthDay(it) }.orEmpty()
      Text("${viewModel.dayNumber}일차$date · 반경 5km", style = EGType.caption, color = EG.textSecondary)
    }
    LazyRow(
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      items(PlaceCategory.filters, key = { it.second ?: "all" }) { (title, id) ->
        EGChip(
          title,
          style = if (viewModel.category == id) EGChipStyle.FILTER_ON else EGChipStyle.FILTER_OFF,
          onClick = { viewModel.selectCategory(id) },
        )
      }
    }

    Box(Modifier.weight(1f)) {
      when (val phase = viewModel.phase) {
        NearbyPlacesViewModel.Phase.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = EG.textSecondary, strokeWidth = 3.dp)
        }
        is NearbyPlacesViewModel.Phase.Failed -> Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          if (phase.error.code == ApiErrorCode.TOUR_API_UNAVAILABLE) {
            EGBanner(EGBannerKind.WARNING, "한국관광공사 서비스가 응답하지 않아요. 잠시 후 다시 해 주세요.", title = "관광 정보를 잠깐 못 불러와요")
          } else {
            EGBanner(EGBannerKind.ERROR, phase.error.userMessage, title = "추천을 불러오지 못했어요")
          }
          EGButton("다시 시도", viewModel::retry, Modifier.fillMaxWidth(), size = EGButtonSize.SMALL)
        }
        NearbyPlacesViewModel.Phase.Loaded -> NearbyList(viewModel, open)
      }
    }

    PlannerBottomBar {
      val count = viewModel.selected.size
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          if (count > 0) "고른 순서대로 ${viewModel.dayNumber}일차 끝에 담아요" else "추천 줄을 눌러 담을 곳을 골라요",
          style = EGType.captionSmall,
          color = EG.textSecondary,
        )
        EGButton(add, Modifier.fillMaxWidth(), role = EGButtonRole.CONFIRM, size = EGButtonSize.LARGE, enabled = count > 0 && !viewModel.isAdding) {
          if (viewModel.isAdding) CircularProgressIndicator(color = EG.textTitle, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
          else Text(if (count > 0) "${count}곳 ${viewModel.dayNumber}일차에 추가" else "추가할 장소 없음")
        }
      }
    }
  }
}

@Composable
private fun NearbyList(viewModel: NearbyPlacesViewModel, open: (PlaceSummary) -> Unit) {
  val visible = viewModel.visible
  if (visible.isEmpty()) {
    Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
      Text(
        if (viewModel.isLoadingMore) "더 찾는 중이에요…" else "5km 안에 추천할 곳이 없어요",
        style = EGType.caption,
        color = EG.textSecondary,
      )
    }
    return
  }
  LazyColumn(
    Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    itemsIndexed(visible, key = { _, place -> place.placeId }) { index, place ->
      NearbyRow(index + 1, place, viewModel, open)
    }
    item {
      Text(
        "한국관광공사 제공 · 이미 담은 곳은 빼고 가까운 순",
        style = EGType.captionSmall,
        color = EG.textSecondary,
        modifier = Modifier.padding(top = 4.dp),
      )
    }
  }
}

@Composable
private fun NearbyRow(number: Int, place: PlaceSummary, viewModel: NearbyPlacesViewModel, open: (PlaceSummary) -> Unit) {
  val picked = place.placeId in viewModel.selected
  val shape = RoundedCornerShape(18.dp)
  val nearest = viewModel.nearestStop(place)
  val category = PlaceCategory.name(place.contentTypeId) ?: "장소"
  val detail = nearest?.let { (stop, meters) -> "$category · ${stop}번 ${viewModel.stops[stop - 1].title}에서 ${GeoDistance.text(meters)}" } ?: category
  Row(
    Modifier
      .fillMaxWidth()
      .background(if (picked) EG.greenTint else EG.surface, shape)
      .border(2.dp, if (picked) EG.green else EG.lineSoft, shape)
      .clip(shape)
      .clickable(role = Role.Checkbox) { viewModel.toggle(place) }
      .semantics(mergeDescendants = true) { selected = picked }
      .padding(10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      Modifier
        .size(28.dp)
        .background(if (picked) EG.green else EG.surface, CircleShape)
        .border(2.dp, EG.green, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Text(if (picked) "✓" else "$number", style = EGFont.display(14.sp), color = if (picked) EG.surface else EG.greenText)
    }
    PlaceThumbnail(
      place.thumbnailUrl,
      52.dp,
      10.dp,
      Modifier.clickable(onClickLabel = "장소 정보 보기") { open(place) },
    )
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      EGLineText(place.title, EGFont.body(15.sp, FontWeight.Bold), EG.textTitle)
      EGLineText(detail, EGType.captionSmall, EG.textSecondary)
    }
  }
}
