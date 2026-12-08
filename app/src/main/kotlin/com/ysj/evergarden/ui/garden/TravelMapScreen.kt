package com.ysj.evergarden.ui.garden

import android.location.Location
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.capsule.CurrentLocation
import com.ysj.evergarden.capsule.rememberLocationRequester
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGCapsuleButton
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFlowRow
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.garden.GardenApi
import com.ysj.evergarden.garden.GardenArt
import com.ysj.evergarden.garden.RegionVisitBody
import com.ysj.evergarden.garden.RegionVisitResult
import com.ysj.evergarden.garden.RegionVisitStatus
import com.ysj.evergarden.garden.RewardStatus
import com.ysj.evergarden.garden.withSubjectParticle
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.planner.PlaceSummary
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.planner.RegionSummary
import com.ysj.evergarden.ui.GardenCollectionKey
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.PlaceDetailKey
import com.ysj.evergarden.ui.RegionDetailKey
import kotlinx.coroutines.launch

/**
 * 여행 지도 상태 (iOS `TravelMapModel`, MAP-01 · 02 · 03)
 * - 16개 시/도 방문 현황을 받아 칸을 칠해요
 * - 칸을 고르면 그 지역 관광지 몇 곳을 보여 줘요
 * - '여기서 방문 인증': 현재 위치 → POST /region-visits → 결과 카드
 *   판정은 서버가 좌표로 해요. 고른 칸과 다른 곳에서 인증되면 그 지역으로 옮겨 가요
 */
class TravelMapViewModel : ViewModel() {
  enum class Phase { LOADING, LOADED, FAILED }

  /** 인증 결과 카드에 보여 줄 것 */
  sealed interface Outcome {
    data class Reward(val result: RegionVisitResult) : Outcome
    /** 정확도가 100m보다 넓어요 (실내 · 지하 · '정확한 위치' 꺼짐) */
    data object LowAccuracy : Outcome
    /** 위치 권한이 없어요 → 설정 열기 */
    data object PermissionDenied : Outcome
    /** 위치를 못 잡았어요 */
    data object LocationUnavailable : Outcome
    /** 좌표 근처에서 지역을 판정하지 못했어요 */
    data object RegionNotDetermined : Outcome
    /** 그 밖의 오류 (관광공사 장애 · 네트워크 등) */
    data class Failed(val error: ApiError) : Outcome

    val isSuccess: Boolean get() = this is Reward
  }

  sealed interface Verify {
    data object Idle : Verify
    data object Verifying : Verify
    data class Done(val outcome: Outcome) : Verify
  }

  var phase by mutableStateOf(Phase.LOADING)
    private set
  var statuses by mutableStateOf<List<RegionVisitStatus>>(emptyList())
    private set
  var error by mutableStateOf<ApiError?>(null)
    private set
  var selectedCode by mutableStateOf<String?>(null)
    private set
  var verify by mutableStateOf<Verify>(Verify.Idle)
    private set
  /** 정원에 식물이 생기거나 자랐거나 쉬는 중이면 보상 화면으로 크게 보여 줘요 (닫으면 null) */
  var presentedReward by mutableStateOf<RegionVisitResult?>(null)
  /** 지역별 둘러보기 장소 (한 번 받은 건 다시 안 받아요) */
  val places = mutableStateMapOf<String, List<PlaceSummary>>()
  val loadingPlaces = mutableStateListOf<String>()

  /** 지도 칸 이름(줄임말) → 상태 */
  fun status(forTile: String): RegionVisitStatus? =
    statuses.firstOrNull { RegionCatalog.shortName(it.region.name) == forTile }

  val selected: RegionVisitStatus? get() = selectedCode?.let { code -> statuses.firstOrNull { it.region.code == code } }
  val visitedCount: Int get() = statuses.count { it.visited }
  val isVerifying: Boolean get() = verify == Verify.Verifying

  /** 시군구 코드는 시/도 코드로 시작해요(콘텐츠랩 코드 — ADR-004). 세종은 시/도 자체가 5자리 */
  fun sidoCode(of: RegionSummary): String? =
    statuses.map { it.region.code }.filter { of.code.startsWith(it) }.maxByOrNull { it.length }

  fun sidoStatus(of: RegionSummary): RegionVisitStatus? =
    sidoCode(of)?.let { code -> statuses.firstOrNull { it.region.code == code } }

  // 불러오기

  suspend fun load() {
    if (statuses.isEmpty()) phase = Phase.LOADING
    try {
      statuses = Api.client.data(GardenApi.myRegions())
      error = null
      phase = Phase.LOADED
      if (selectedCode == null || selected == null) {
        // 마지막으로 다녀온 곳, 없으면 서울
        val recent = statuses.filter { it.lastVisitedAt != null }.maxByOrNull { it.lastVisitedAt!! }
        select(recent?.region?.code ?: status("서울")?.region?.code ?: statuses.firstOrNull()?.region?.code)
      }
    } catch (e: ApiError) {
      if (statuses.isEmpty()) {
        error = e
        phase = Phase.FAILED
      }
    }
  }

  fun retry() { viewModelScope.launch { load() } }

  fun select(code: String?) {
    if (isVerifying) return
    selectedCode = code
    verify = Verify.Idle
    if (code != null) viewModelScope.launch { loadPlaces(code) }
  }

  private suspend fun loadPlaces(code: String) {
    if (places.containsKey(code) || code in loadingPlaces) return
    loadingPlaces.add(code)
    try {
      // 실패하면 둘러보기만 비워 둬요 (다시 고르면 또 받아요)
      places[code] = Api.client.page(GardenApi.regionPlaces(code, PLACE_TYPE, size = PLACE_COUNT)).items
    } catch (_: ApiError) {
    } finally {
      loadingPlaces.remove(code)
    }
  }

  // 인증

  fun verifyHere(fetchLocation: suspend () -> Location) {
    if (isVerifying) return
    verify = Verify.Verifying
    viewModelScope.launch {
      val outcome = runVerify(fetchLocation)
      verify = Verify.Done(outcome)
      if (outcome is Outcome.Reward && outcome.result.reward?.gardenObject != null) presentedReward = outcome.result
    }
  }

  private suspend fun runVerify(fetchLocation: suspend () -> Location): Outcome {
    val here = try {
      fetchLocation()
    } catch (e: CurrentLocation.LocationException) {
      return if (e.failure == CurrentLocation.Failure.DENIED) Outcome.PermissionDenied else Outcome.LocationUnavailable
    }
    // 서버도 거절하지만, 미리 알 수 있으면 요청하지 않아요
    if (!here.hasAccuracy() || here.accuracy > ACCURACY_LIMIT) return Outcome.LowAccuracy

    val body = RegionVisitBody(lat = here.latitude, lng = here.longitude, accuracyMeters = here.accuracy.toDouble())
    return try {
      val result = Api.client.data(GardenApi.verifyRegionVisit(body))
      load()
      // 실제로 인증된 지역으로 옮겨요 (결과 카드는 그대로)
      val sido = sidoCode(result.region)
      if (sido != null && sido != selectedCode) {
        selectedCode = sido
        viewModelScope.launch { loadPlaces(sido) }
      }
      Outcome.Reward(result)
    } catch (e: ApiError) {
      when (e.code) {
        ApiErrorCode.LOCATION_ACCURACY_TOO_LOW -> Outcome.LowAccuracy
        ApiErrorCode.REGION_NOT_DETERMINED, ApiErrorCode.LOCATION_MISMATCH -> Outcome.RegionNotDetermined
        else -> Outcome.Failed(e)
      }
    }
  }

  /** 결과를 닫고 다시 '여기서 방문 인증'으로 */
  fun resetVerify() {
    if (!isVerifying) verify = Verify.Idle
  }

  companion object {
    /** 지도에 놓을 순서 (대략 실제 위치 — 디자인 캔버스 '여행 지도') */
    val LAYOUT = listOf(
      "인천", "서울", "경기", "강원",
      "충남", "세종", "충북", "경북",
      "전북", "대전", "대구", "울산",
      "전남광주", "제주", "경남", "부산",
    )
    /** 서버 정확도 기준 (ADR-016) */
    const val ACCURACY_LIMIT = 100f
    /** 둘러보기는 관광지에서 몇 곳만 */
    private const val PLACE_TYPE = "12"
    private const val PLACE_COUNT = 3
  }
}

/**
 * 정원 → 여행 지도 (iOS `TravelMapView`, MAP-01 · 02 · 03) — 디자인 캔버스 '여행 지도와 지역 인증'
 * - 위: 뒤로 · '여행 지도' · 방문 n / 16 시·도
 * - 16개 시/도 칸: 다녀온 곳은 초록 + 새싹, 안 간 곳은 점선. 고른 칸은 빨간 테두리
 * - 아래 판: 고른 지역 이름 · 인증 횟수 · 마지막 인증일 · 관광지 몇 곳(누르면 장소 상세)
 *   '자세히 보기' → 지역 상세(이 지역 식물 · 분류별 장소 전체)
 * - '여기서 방문 인증' → 결과 카드(해금 · 성장 · 쿨다운 · 실패) → '정원 보러 가기' / '다시 시도' / '설정 열기'
 *   식물이 생기거나 자랐거나 쉬는 중이면 보상 화면을 먼저 크게 띄워요
 */
@Composable
fun TravelMapScreen() {
  val viewModel: TravelMapViewModel = viewModel()
  val backStack = LocalBackStack.current
  val context = LocalContext.current
  val location = rememberLocationRequester()
  val back: () -> Unit = { backStack.removeLastOrNull() }

  LaunchedEffect(viewModel) { viewModel.load() }

  Box(Modifier.fillMaxSize().egPixelBackground(EGPattern.MAP)) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
      MapHeader(viewModel, back)
      when (viewModel.phase) {
        TravelMapViewModel.Phase.LOADING -> EGLoadingView(Modifier.weight(1f))
        TravelMapViewModel.Phase.FAILED -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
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
        TravelMapViewModel.Phase.LOADED -> {
          Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Board(viewModel, Modifier.padding(top = 20.dp, bottom = 16.dp))
          }
          Panel(
            viewModel,
            openPlace = { backStack.add(PlaceDetailKey(it, allowsAddToTrip = true)) },
            openRegion = { status ->
              backStack.add(RegionDetailKey(status.region, status.lastVisitedAt?.toEpochMilli()))
            },
            onVerify = { viewModel.verifyHere { location.fetch() } },
            onGarden = back,
            onSettings = { CurrentLocation.openSettings(context) },
          )
        }
      }
    }

    // 보상 화면
    val reward = viewModel.presentedReward
    AnimatedVisibility(visible = reward != null, enter = fadeIn(), exit = fadeOut()) {
      var shown by androidx.compose.runtime.remember { mutableStateOf(reward) }
      if (reward != null) shown = reward
      shown?.let { result ->
        BackHandler { viewModel.presentedReward = null }
        GardenRewardView(
          result = result,
          regionName = rewardRegionName(viewModel, result),
          goGarden = {
            viewModel.presentedReward = null
            back()
          },
          goCollection = {
            viewModel.presentedReward = null
            backStack.removeLastOrNull()
            backStack.add(GardenCollectionKey)
          },
          backToMap = { viewModel.presentedReward = null },
        )
      }
    }
  }
}

/** 보상은 시/도 전용 식물이라 시/도 줄임말로 */
private fun rewardRegionName(viewModel: TravelMapViewModel, result: RegionVisitResult): String {
  result.reward?.gardenObject?.region?.let { return RegionCatalog.shortName(it.name) }
  viewModel.sidoStatus(result.region)?.let { return RegionCatalog.shortName(it.region.name) }
  return result.region.name
}

// 머리

@Composable
private fun MapHeader(viewModel: TravelMapViewModel, back: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    EGIconButton(R.drawable.ic_back, "정원으로 돌아가기", back)
    Text(
      "여행 지도",
      style = EGFont.display(26.sp),
      color = GardenColor.mapTitle,
      modifier = Modifier.weight(1f).semantics { heading() },
    )
    if (viewModel.phase == TravelMapViewModel.Phase.LOADED) {
      Text(
        "방문 ${viewModel.visitedCount} / ${viewModel.statuses.size} 시·도",
        style = EGFont.body(13.sp, FontWeight.Bold),
        color = EG.textBody,
        modifier = Modifier
          .background(EG.surface, CircleShape)
          .border(1.5.dp, GardenColor.dotOff, CircleShape)
          .padding(horizontal = 12.dp, vertical = 6.dp),
      )
    }
  }
}

// 지도 칸

@Composable
private fun Board(viewModel: TravelMapViewModel, modifier: Modifier = Modifier) {
  val shape = RoundedCornerShape(18.dp)
  Column(
    modifier
      .width(304.dp)
      .background(GardenColor.grass, shape)
      .border(3.dp, GardenColor.grassDeep, shape)
      .padding(7.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    TravelMapViewModel.LAYOUT.chunked(4).forEach { row ->
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        row.forEach { name -> Tile(viewModel, name, Modifier.weight(1f)) }
      }
    }
  }
}

@Composable
private fun Tile(viewModel: TravelMapViewModel, name: String, modifier: Modifier) {
  val status = viewModel.status(name)
  val visited = status?.visited == true
  val selected = status != null && status.region.code == viewModel.selectedCode
  val shape = RoundedCornerShape(10.dp)
  val line = when {
    selected -> GardenColor.current
    visited -> GardenColor.grassDeep
    else -> Color(0xFFA88E76)
  }
  Column(
    modifier
      .height(62.dp)
      .clip(shape)
      .background(if (visited) Color(0xFFCFE8B8) else GardenColor.sunken)
      .drawBehind {
        val width = if (selected) 4.dp.toPx() else 2.dp.toPx()
        val radius = 10.dp.toPx() - width / 2
        drawRoundRect(
          color = line,
          topLeft = Offset(width / 2, width / 2),
          size = Size(size.width - width, size.height - width),
          cornerRadius = CornerRadius(radius, radius),
          style = Stroke(
            width,
            pathEffect = if (!selected && !visited) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null,
          ),
        )
      }
      .clickable(enabled = status != null && !viewModel.isVerifying, role = Role.Button) { viewModel.select(status?.region?.code) }
      .semantics(mergeDescendants = true) {
        contentDescription = "$name, ${if (visited) "방문함" else "아직 방문 안 함"}"
        this.selected = selected
      },
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    if (visited) SproutMark(Modifier.size(16.dp).padding(bottom = 2.dp))
    Text(
      name,
      style = EGFont.display(if (name.length > 3) 12.sp else 15.sp),
      color = if (visited) Color(0xFF22331C) else Color(0xFF6B5240),
      maxLines = 1,
    )
  }
}

/** 디자인의 16px 픽셀 새싹 — 줄기 · 왼쪽 잎 · 오른쪽 잎 */
@Composable
private fun SproutMark(modifier: Modifier) {
  Canvas(modifier) {
    val unit = size.width / 16
    SPROUT.forEach { polygon ->
      val path = Path().apply {
        polygon.forEachIndexed { index, (x, y) -> if (index == 0) moveTo(x * unit, y * unit) else lineTo(x * unit, y * unit) }
        close()
      }
      drawPath(path, GardenColor.grassDeep)
    }
  }
}

private val SPROUT: List<List<Pair<Float, Float>>> = listOf(
  listOf(7f to 15f, 7f to 8f, 8f to 8f, 8f to 15f),
  listOf(2f to 6f, 4f to 6f, 4f to 5f, 6f to 5f, 6f to 6f, 7f to 6f, 7f to 8f, 5f to 8f, 5f to 7f, 3f to 7f, 3f to 6f, 2f to 6f),
  listOf(9f to 5f, 10f to 5f, 10f to 4f, 13f to 4f, 13f to 5f, 14f to 5f, 14f to 6f, 13f to 6f, 13f to 7f, 11f to 7f, 11f to 8f, 9f to 8f),
)

// 아래 판

@Composable
private fun Panel(
  viewModel: TravelMapViewModel,
  openPlace: (PlaceSummary) -> Unit,
  openRegion: (RegionVisitStatus) -> Unit,
  onVerify: () -> Unit,
  onGarden: () -> Unit,
  onSettings: () -> Unit,
) {
  val outline = EG.outline
  Column(
    Modifier
      .fillMaxWidth()
      .heightIn(min = 300.dp)
      .drawBehind {
        val radius = 28.dp.toPx()
        val stroke = 3.dp.toPx()
        drawRoundRect(Color(0xFFFBF4E8), size = Size(size.width, size.height + radius), cornerRadius = CornerRadius(radius, radius))
        // 위쪽 둥근 테두리만
        val inset = stroke / 2
        val path = Path().apply {
          moveTo(inset, size.height)
          lineTo(inset, radius)
          arcTo(Rect(inset, inset, inset + 2 * (radius - inset), inset + 2 * (radius - inset)), 180f, 90f, false)
          lineTo(size.width - radius, inset)
          arcTo(Rect(size.width - inset - 2 * (radius - inset), inset, size.width - inset, inset + 2 * (radius - inset)), 270f, 90f, false)
          lineTo(size.width - inset, size.height)
        }
        drawPath(path, outline, style = Stroke(stroke))
      }
      .windowInsetsPadding(WindowInsets.navigationBars)
      .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    when (val verify = viewModel.verify) {
      is TravelMapViewModel.Verify.Done -> ResultCard(verify.outcome, viewModel)
      else -> viewModel.selected?.let { RegionInfo(viewModel, it, openPlace, openRegion) }
    }
    Spacer(Modifier.weight(1f, fill = false))
    ActionButton(viewModel, onVerify, onGarden, onSettings)
  }
}

@Composable
private fun RegionInfo(
  viewModel: TravelMapViewModel,
  status: RegionVisitStatus,
  openPlace: (PlaceSummary) -> Unit,
  openRegion: (RegionVisitStatus) -> Unit,
) {
  val code = status.region.code
  val places = viewModel.places[code]
  val short = RegionCatalog.shortName(status.region.name)
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(verticalAlignment = Alignment.Bottom) {
      Text(short, style = EGFont.display(26.sp), color = EG.textBody, modifier = Modifier.semantics { heading() })
      Spacer(Modifier.weight(1f).width(8.dp))
      Text(visitText(status), style = EGFont.body(13.sp), color = Color(0xFF6B5240), modifier = Modifier.padding(bottom = 4.dp))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("이 지역 둘러보기", style = EGFont.body(13.sp, FontWeight.Bold), color = EG.textBody, modifier = Modifier.weight(1f))
      Row(
        Modifier
          .heightIn(min = 32.dp)
          .clickable(enabled = !viewModel.isVerifying, role = Role.Button) { openRegion(status) }
          .semantics(mergeDescendants = true) { contentDescription = "$short 자세히 보기" },
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("자세히 보기", style = EGFont.body(13.sp, FontWeight.Bold), color = EG.greenText)
        EGIcon(R.drawable.ic_chevron_right, tint = EG.greenText, size = 14.dp)
      }
    }
    when {
      !places.isNullOrEmpty() -> EGFlowRow(spacing = 6.dp) {
        places.forEach { place ->
          EGCapsuleButton(
            onClick = { openPlace(place) },
            fill = EG.surface,
            contentColor = EG.textBody,
            height = 36.dp,
            shadowDepth = 3.dp,
            horizontalPadding = 12.dp,
            textStyle = EGFont.body(13.sp, FontWeight.Bold),
          ) { Text(place.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
      }
      places == null && code in viewModel.loadingPlaces -> Box(Modifier.height(39.dp), contentAlignment = Alignment.CenterStart) {
        CircularProgressIndicator(Modifier.size(20.dp), color = EG.textSecondary, strokeWidth = 2.dp)
      }
      else -> Text(
        "아직 둘러볼 장소를 불러오지 못했어요.",
        style = EGFont.body(13.sp),
        color = EG.textSecondary,
        modifier = Modifier.heightIn(min = 39.dp),
      )
    }
  }
}

private fun visitText(status: RegionVisitStatus): String {
  if (!status.visited) return "아직 인증하지 않았어요"
  val last = status.lastVisitedAt?.let { " · 마지막 ${GardenDates.monthDay(it)}" }.orEmpty()
  return "인증 ${status.visitCount}회$last"
}

// 결과 카드

private data class ResultContent(val title: String, val body: String, val background: Color, val art: Int)

private fun resultContent(outcome: TravelMapViewModel.Outcome, viewModel: TravelMapViewModel): ResultContent {
  val fairy = R.drawable.mascot_fairy
  return when (outcome) {
    is TravelMapViewModel.Outcome.Reward -> {
      val result = outcome.result
      val region = resultRegionName(result.region, viewModel)
      val plant = result.reward?.gardenObject
      val art = plant?.let { GardenArt.image(it.name, result.reward.currentStage ?: 1) } ?: fairy
      when (result.rewardStatus) {
        RewardStatus.UNLOCKED -> {
          val name = plant?.name ?: "$region 전용 식물"
          // 따옴표 뒤에 조사만 붙여요: ‘동백꽃’이 · ‘양배추’가
          ResultContent("새 식물 해금!", "$region 인증 완료. ‘$name’${name.withSubjectParticle.takeLast(1)} 정원에 심어졌어요.", EG.greenTint, art)
        }
        RewardStatus.GROWN -> {
          val name = plant?.name ?: "식물"
          val from = result.reward?.previousStage?.let { "${it}단계 → " }.orEmpty()
          val to = result.reward?.currentStage?.let { "${it}단계로" } ?: "한 단계"
          ResultContent("식물이 자랐어요", "$region 인증 완료. ${name.withSubjectParticle} $from$to 자랐어요.", EG.greenTint, art)
        }
        RewardStatus.COOLDOWN -> {
          val next = result.reward?.nextAvailableAt
          val body = if (next != null) {
            "같은 지역은 7일에 한 번만 자라요. ${GardenDates.monthDay(next)}부터 다시 키울 수 있어요."
          } else {
            "${(plant?.name ?: "이 지역 식물").withSubjectParticle} 이미 다 자랐어요. $region 방문 기록은 남겨 뒀어요."
          }
          ResultContent("인증은 완료됐어요", body, GardenColor.restTag, art)
        }
        RewardStatus.NONE ->
          ResultContent("인증은 완료됐어요", "$region 방문을 기록했어요. 이 지역에는 아직 심을 식물이 없어요.", GardenColor.restTag, art)
      }
    }
    TravelMapViewModel.Outcome.LowAccuracy -> ResultContent(
      "위치가 정확하지 않아요",
      "현재 정확도가 100m보다 넓어요. 실내나 지하라면 밖으로 나와서 다시 시도해 주세요. ‘정확한 위치’가 꺼져 있다면 설정에서 켜 주세요.",
      GardenColor.failTint,
      fairy,
    )
    TravelMapViewModel.Outcome.PermissionDenied -> ResultContent(
      "위치 권한이 필요해요",
      "설정에서 위치 권한을 ‘앱 사용 중에만 허용’으로 바꿔 주세요.",
      GardenColor.failTint,
      fairy,
    )
    TravelMapViewModel.Outcome.LocationUnavailable -> ResultContent(
      "위치를 받지 못했어요",
      "신호가 약한 곳일 수 있어요. 잠시 뒤 다시 시도해 주세요.",
      GardenColor.failTint,
      fairy,
    )
    TravelMapViewModel.Outcome.RegionNotDetermined -> ResultContent(
      "지역을 확인하지 못했어요",
      "지금 계신 곳 근처에서 지역을 찾지 못했어요. 관광지나 시내 가까이에서 다시 시도해 주세요.",
      GardenColor.failTint,
      fairy,
    )
    is TravelMapViewModel.Outcome.Failed -> ResultContent("인증하지 못했어요", outcome.error.userMessage, GardenColor.failTint, fairy)
  }
}

/** 시/도는 줄임말, 시군구는 "부산 해운대구" */
private fun resultRegionName(region: RegionSummary, viewModel: TravelMapViewModel): String {
  if (region.level == RegionSummary.Level.SIDO) return RegionCatalog.shortName(region.name)
  val sido = viewModel.sidoStatus(region) ?: return region.name
  return "${RegionCatalog.shortName(sido.region.name)} ${region.name}"
}

@Composable
private fun ResultCard(outcome: TravelMapViewModel.Outcome, viewModel: TravelMapViewModel) {
  val content = resultContent(outcome, viewModel)
  val shape = RoundedCornerShape(20.dp)
  Row(
    Modifier
      .fillMaxWidth()
      .background(content.background, shape)
      .border(2.dp, EG.outline, shape)
      .padding(14.dp)
      .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Box(
      Modifier
        .size(64.dp, 80.dp)
        .background(EG.surface.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
        .padding(4.dp),
      contentAlignment = Alignment.Center,
    ) { PixelImage(content.art, Modifier.fillMaxSize()) }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(content.title, style = EGFont.display(20.sp), color = EG.textBody)
      Text(content.body, style = EGFont.body(13.sp).copy(lineHeight = 19.sp), color = EG.textTitle)
    }
  }
}

// 아래 버튼

@Composable
private fun ActionButton(viewModel: TravelMapViewModel, onVerify: () -> Unit, onGarden: () -> Unit, onSettings: () -> Unit) {
  val verify = viewModel.verify
  val (label, color, action) = when {
    verify == TravelMapViewModel.Verify.Idle -> Triple("여기서 방문 인증", EG.buttonPrimary, onVerify)
    verify == TravelMapViewModel.Verify.Verifying -> Triple("위치 확인하는 중…", EG.buttonPrimary, {})
    verify is TravelMapViewModel.Verify.Done && verify.outcome.isSuccess -> Triple("정원 보러 가기", GardenColor.leaf, onGarden)
    verify is TravelMapViewModel.Verify.Done && verify.outcome == TravelMapViewModel.Outcome.PermissionDenied ->
      Triple("설정 열기", EG.buttonPrimary, onSettings)
    else -> Triple("다시 시도", EG.buttonPrimary, onVerify)
  }
  EGCapsuleButton(
    onClick = action,
    fill = color,
    contentColor = EG.textTitle,
    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
    enabled = !viewModel.isVerifying && viewModel.selected != null,
    dimWhenDisabled = true,
    height = 58.dp,
    textStyle = EGFont.display(20.sp),
  ) {
    if (viewModel.isVerifying) {
      CircularProgressIndicator(Modifier.size(18.dp), color = EG.textTitle, strokeWidth = 2.dp)
    } else {
      EGIcon(R.drawable.ic_scope, tint = EG.textTitle, size = 20.dp)
    }
    Text(label, modifier = Modifier.padding(start = 8.dp))
  }
}
