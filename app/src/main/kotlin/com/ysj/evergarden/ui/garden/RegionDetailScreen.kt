package com.ysj.evergarden.ui.garden

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.garden.GardenApi
import com.ysj.evergarden.garden.GardenArt
import com.ysj.evergarden.garden.GardenObject
import com.ysj.evergarden.garden.RegionDetail
import com.ysj.evergarden.garden.UserGardenObject
import com.ysj.evergarden.garden.withSubjectParticle
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.planner.PlaceCategory
import com.ysj.evergarden.planner.PlaceSummary
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.planner.RegionSummary
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.PlaceDetailKey
import com.ysj.evergarden.ui.planner.AddToTripHost
import com.ysj.evergarden.ui.planner.PlaceResultRow
import java.text.NumberFormat
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 지역 상세 상태 (iOS `RegionDetailModel`, MAP-03)
 * - 지역 상세(GET /regions/{code})와 내 정원(GET /garden)을 같이 받아
 *   이 지역 식물을 가졌는지 · 몇 단계인지 알아요. 정원을 못 받으면 식물은 '모름'으로 두고 넘어가요
 * - 장소는 분류(관광지 · 음식점 …)별로 GET /regions/{code}/places, 아래로 내리면 다음 쪽
 */
class RegionDetailViewModel(
  val region: RegionSummary,
  /** 지도에서 넘겨받은 마지막 인증일 (상세 응답에는 없어요) */
  val lastVisitedAt: Instant?,
) : ViewModel() {
  enum class Phase { LOADING, LOADED, FAILED }

  var phase by mutableStateOf(Phase.LOADING)
    private set
  var detail by mutableStateOf<RegionDetail?>(null)
    private set
  var error by mutableStateOf<ApiError?>(null)
    private set
  /** 이 지역 식물을 내 정원에서 찾은 것. null이면 아직 못 얻었거나 정원을 못 받았어요 */
  var owned by mutableStateOf<UserGardenObject?>(null)
    private set
  /** 정원을 받았는지 — 못 받았으면 '아직 못 얻었어요'라고 단정하지 않아요 */
  var gardenKnown by mutableStateOf(false)
    private set

  /** 고른 분류 (null = 전체). 처음엔 관광지 — 전체는 이름순이라 숫자로 시작하는 가게가 먼저 나와요 */
  var category by mutableStateOf<String?>("12")
    private set
  var places by mutableStateOf<List<PlaceSummary>>(emptyList())
    private set
  var placesPhase by mutableStateOf(Phase.LOADING)
    private set
  var placesError by mutableStateOf<ApiError?>(null)
    private set
  var totalCount by mutableStateOf(0)
    private set
  var isLoadingMore by mutableStateOf(false)
    private set
  private var page = 1
  private var hasNext = false
  private var started = false

  val plant: GardenObject? get() = detail?.plant

  fun loadOnce() {
    if (started) return
    started = true
    viewModelScope.launch { load() }
  }

  fun retry() { viewModelScope.launch { load() } }

  private suspend fun load() = coroutineScope {
    if (detail == null) phase = Phase.LOADING
    val placesJob = launch { loadPlaces() }
    val garden = async { runCatching { Api.client.data(GardenApi.garden()) }.getOrNull() }
    try {
      val loaded = Api.client.data(GardenApi.region(region.code))
      val mine = garden.await()
      detail = loaded
      gardenKnown = mine != null
      owned = loaded.plant?.let { plant -> mine?.objects?.firstOrNull { it.gardenObject.gardenObjectId == plant.gardenObjectId } }
      error = null
      phase = Phase.LOADED
    } catch (e: ApiError) {
      garden.cancel()
      if (detail == null) {
        error = e
        phase = Phase.FAILED
      }
    }
    placesJob.join()
  }

  fun selectCategory(contentTypeId: String?) {
    if (contentTypeId == category) return
    category = contentTypeId
    viewModelScope.launch { loadPlaces() }
  }

  fun retryPlaces() { viewModelScope.launch { loadPlaces() } }

  private suspend fun loadPlaces() {
    val wanted = category
    placesPhase = Phase.LOADING
    places = emptyList()
    try {
      val first = Api.client.page(GardenApi.regionPlaces(region.code, wanted, page = 1, size = PAGE_SIZE))
      // 그새 분류를 바꿨으면 버려요
      if (wanted != category) return
      places = first.items
      totalCount = first.meta.totalElements
      page = 1
      hasNext = first.meta.hasNext
      placesError = null
      placesPhase = Phase.LOADED
    } catch (e: ApiError) {
      if (wanted != category) return
      placesError = e
      placesPhase = Phase.FAILED
    }
  }

  fun loadMoreIfNeeded(current: PlaceSummary) {
    if (!hasNext || isLoadingMore || placesPhase != Phase.LOADED || current.placeId != places.lastOrNull()?.placeId) return
    val wanted = category
    isLoadingMore = true
    viewModelScope.launch {
      try {
        val next = Api.client.page(GardenApi.regionPlaces(region.code, wanted, page = page + 1, size = PAGE_SIZE))
        if (wanted != category) return@launch
        val known = places.map { it.placeId }.toSet()
        places = places + next.items.filter { it.placeId !in known }
        page += 1
        hasNext = next.meta.hasNext
      } catch (_: ApiError) {
      } finally {
        isLoadingMore = false
      }
    }
  }

  companion object {
    const val PAGE_SIZE = 20
  }
}

/**
 * 여행 지도 → 지역 상세 (iOS `RegionDetailView`, MAP-03)
 * - 위: 뒤로 · 지역 이름 · 인증 n회 · 마지막 인증일
 * - 이 지역 식물 카드: 가졌으면 그림 · 단계 막대 · 다음에 자랄 날(다 자랐으면 그렇다고),
 *   아직이면 실루엣 '?' · '○○에서 방문 인증을 하면 정원에 심어져요', 식물이 없는 지역이면 그 안내
 * - 둘러볼 곳: 분류 칩(처음엔 관광지)은 내려도 위에 붙어 있고, 장소를 누르면 장소 상세, 아래로 내리면 다음 쪽
 * - '+ 추가' · 장소 상세 '일정에 담기' → 여행 · 날짜를 골라 담는 시트
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RegionDetailScreen(region: RegionSummary, lastVisitedAtMillis: Long? = null) {
  val viewModel: RegionDetailViewModel = viewModel(key = "region-${region.code}") {
    RegionDetailViewModel(region, lastVisitedAtMillis?.let { Instant.ofEpochMilli(it) })
  }
  val backStack = LocalBackStack.current
  val back: () -> Unit = { backStack.removeLastOrNull() }
  val toast = rememberEGToastState()
  var addingPlace by remember { mutableStateOf<PlaceSummary?>(null) }
  val title = if (region.level == RegionSummary.Level.SIDO) RegionCatalog.shortName(region.name) else region.name

  LaunchedEffect(viewModel) { viewModel.loadOnce() }
  LaunchedEffect(Unit) { RegionCatalog.shared.loadIfNeeded() }

  Box(Modifier.fillMaxSize().egPixelBackground(EGPattern.MAP)) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
      Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        EGIconButton(R.drawable.ic_back, "방문 지역으로 돌아가기", back)
        Text(
          title,
          style = EGFont.display(26.sp),
          color = EG.textTitle,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f).semantics { heading() },
        )
        viewModel.detail?.let { VisitBadge(it, viewModel.lastVisitedAt) }
      }

      when (viewModel.phase) {
        RegionDetailViewModel.Phase.LOADING -> EGLoadingView(Modifier.weight(1f))
        RegionDetailViewModel.Phase.FAILED -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          viewModel.error?.let { error ->
            EGErrorStateView(
              error,
              Modifier
                .padding(16.dp)
                .background(EG.surface, RoundedCornerShape(22.dp))
                .border(2.dp, EG.outline, RoundedCornerShape(22.dp))
                .padding(20.dp),
              retry = viewModel::retry,
              back = back,
            )
          }
        }
        RegionDetailViewModel.Phase.LOADED -> LazyColumn(
          Modifier.weight(1f),
          contentPadding = PaddingValues(bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          item(key = "plant") {
            PlantCard(viewModel, title, Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp))
          }
          stickyHeader(key = "chips") { CategoryChips(viewModel) }
          when (viewModel.placesPhase) {
            RegionDetailViewModel.Phase.LOADING -> item(key = "loading") {
              Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), color = EG.textSecondary, strokeWidth = 2.5.dp)
              }
            }
            RegionDetailViewModel.Phase.FAILED -> item(key = "failed") {
              PlacesFailure(viewModel, Modifier.padding(horizontal = 16.dp).padding(top = 12.dp))
            }
            RegionDetailViewModel.Phase.LOADED -> if (viewModel.places.isEmpty()) {
              item(key = "empty") {
                val name = PlaceCategory.name(viewModel.category)
                Text(
                  name?.let { "이 지역에 등록된 ${it.withSubjectParticle} 없어요." } ?: "이 지역에 등록된 장소가 없어요.",
                  style = EGFont.body(14.sp),
                  color = EG.textSecondary,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                )
              }
            } else {
              item(key = "count") {
                Text(
                  "${NumberFormat.getIntegerInstance().format(viewModel.totalCount)}곳 · 한국관광공사 제공",
                  style = EGType.caption,
                  color = EG.textSecondary,
                  modifier = Modifier.padding(horizontal = 18.dp).padding(top = 4.dp),
                )
              }
              items(viewModel.places, key = { it.placeId }) { place ->
                LaunchedEffect(place.placeId) { viewModel.loadMoreIfNeeded(place) }
                PlaceResultRow(
                  place = place,
                  regionName = RegionCatalog.shared.displayName(place.region),
                  open = { backStack.add(PlaceDetailKey(place, allowsAddToTrip = true)) },
                  modifier = Modifier.padding(horizontal = 16.dp),
                  toggle = { addingPlace = place },
                )
              }
              if (viewModel.isLoadingMore) {
                item(key = "more") {
                  Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = EG.textSecondary, strokeWidth = 2.5.dp)
                  }
                }
              }
            }
          }
          item(key = "inset") { Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars)) }
        }
      }
    }
    EGToastHost(toast, bottomInset = 24.dp)
  }
  AddToTripHost(addingPlace, { addingPlace = it }) { toast.show(it) }
}

@Composable
private fun VisitBadge(detail: RegionDetail, lastVisitedAt: Instant?) {
  val text = if (detail.visited) {
    "인증 ${detail.visitCount}회" + lastVisitedAt?.let { " · ${GardenDates.monthDay(it)}" }.orEmpty()
  } else {
    "아직 인증 전"
  }
  val spoken = if (detail.visited) {
    "인증 ${detail.visitCount}회" + lastVisitedAt?.let { ", 마지막 ${GardenDates.monthDay(it)}" }.orEmpty()
  } else {
    "아직 인증하지 않았어요"
  }
  Text(
    text,
    style = EGFont.body(13.sp, FontWeight.Bold),
    color = if (detail.visited) EG.greenText else androidx.compose.ui.graphics.Color(0xFF6B5240),
    maxLines = 1,
    modifier = Modifier
      .background(if (detail.visited) EG.greenTint else EG.surface, CircleShape)
      .border(1.5.dp, GardenColor.dotOff, CircleShape)
      .padding(horizontal = 12.dp, vertical = 6.dp)
      .clearAndSetSemantics { contentDescription = spoken },
  )
}

// 이 지역 식물

@Composable
private fun PlantCard(viewModel: RegionDetailViewModel, title: String, modifier: Modifier) {
  val owned = viewModel.owned
  val plant = viewModel.plant
  val plantTitle = when {
    owned != null -> owned.gardenObject.name
    plant != null -> if (viewModel.gardenKnown) "아직 못 만난 식물" else "이 지역 전용 식물"
    else -> "아직 없어요"
  }
  val message = when {
    owned != null -> {
      val next = owned.nextGrowableAt
      when {
        owned.isFullyGrown -> "다 자랐어요. 정원에서 가장 크게 피어 있어요."
        next != null && next.isAfter(Instant.now()) -> "${GardenDates.monthDay(next)}부터 여기서 다시 인증하면 한 단계 자라요."
        else -> "지금 여기서 인증하면 한 단계 자라요."
      }
    }
    plant != null -> "${title}에서 방문 인증을 하면 정원에 심어져요."
    else -> "이 지역에는 아직 심을 식물이 없어요. 방문 인증은 기록으로 남아요."
  }
  val shape = RoundedCornerShape(20.dp)
  Row(
    modifier
      .fillMaxWidth()
      .background(GardenColor.cardPaper, shape)
      .border(2.dp, EG.outline, shape)
      .padding(14.dp)
      .semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Box(
      Modifier
        .size(72.dp)
        .background(if (owned != null) GardenColor.leaf else GardenColor.soil, RoundedCornerShape(14.dp))
        .padding(8.dp)
        .clearAndSetSemantics {},
      contentAlignment = Alignment.Center,
    ) {
      when {
        owned != null -> PixelImage(GardenArt.image(owned.gardenObject.name, owned.stage), Modifier.fillMaxSize())
        plant != null -> {
          PixelImage(GardenArt.image(plant.name, GardenArt.DRAWN_STAGES), Modifier.fillMaxSize(), silhouette = true)
          Text("?", style = EGFont.display(26.sp), color = GardenColor.mutedText)
        }
        else -> PixelImage(R.drawable.mascot_fairy, Modifier.fillMaxSize())
      }
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Text("이 지역 식물", style = EGFont.body(12.sp, FontWeight.Bold), color = EG.textSecondary)
      Text(plantTitle, style = EGFont.display(19.sp), color = EG.textTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (owned != null) {
        StageDots(
          owned.stage,
          owned.gardenObject.maxStage,
          Modifier.semantics { contentDescription = "${owned.stage}단계 / ${owned.gardenObject.maxStage}단계" },
        )
      }
      Text(message, style = EGFont.body(12.sp).copy(lineHeight = 17.sp), color = EG.textBody)
    }
  }
}

// 둘러볼 곳

@Composable
private fun CategoryChips(viewModel: RegionDetailViewModel) {
  Column(Modifier.fillMaxWidth().background(EG.background)) {
  Column(
    Modifier
      .fillMaxWidth()
      .padding(vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      "둘러볼 곳",
      style = EGFont.display(18.sp),
      color = EG.textTitle,
      modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() },
    )
    Row(
      Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      PlaceCategory.filters.forEach { (name, contentTypeId) ->
        EGChip(
          name,
          style = if (viewModel.category == contentTypeId) EGChipStyle.FILTER_ON else EGChipStyle.FILTER_OFF,
          onClick = { viewModel.selectCategory(contentTypeId) },
        )
      }
    }
  }
  Box(Modifier.fillMaxWidth().height(2.dp).background(EG.lineSoft))
  }
}

/** 관광공사 장애(503)와 그 밖의 실패 */
@Composable
private fun PlacesFailure(viewModel: RegionDetailViewModel, modifier: Modifier) {
  val tourDown = viewModel.placesError?.code == ApiErrorCode.TOUR_API_UNAVAILABLE
  val shape = RoundedCornerShape(18.dp)
  Column(
    modifier
      .fillMaxWidth()
      .background(EG.errorInput, shape)
      .border(2.dp, EG.errorLine, shape)
      .padding(18.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      if (tourDown) "관광 정보를 잠깐 불러올 수 없어요" else "장소를 불러오지 못했어요",
      style = EGFont.display(18.sp),
      color = EG.errorEmphasis,
      textAlign = TextAlign.Center,
    )
    Text(
      if (tourDown) "한국관광공사 서비스가 응답하지 않아요.\n잠시 후 다시 시도해 주세요." else viewModel.placesError?.userMessage.orEmpty(),
      style = EGType.caption.copy(lineHeight = 19.sp),
      color = EG.textBody,
      textAlign = TextAlign.Center,
    )
    EGButton("다시 시도", viewModel::retryPlaces, role = EGButtonRole.SECONDARY, size = EGButtonSize.SMALL)
  }
}
