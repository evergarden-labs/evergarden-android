package com.ysj.evergarden.ui.planner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.SubcomposeAsyncImage
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGBanner
import com.ysj.evergarden.designsystem.EGBannerKind
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGTag
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egCard
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.planner.PlaceCategory
import com.ysj.evergarden.planner.PlaceDetail
import com.ysj.evergarden.planner.PlaceSummary
import com.ysj.evergarden.planner.PlannerApi
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.planner.TourText
import com.ysj.evergarden.ui.LocalBackStack
import kotlinx.coroutines.launch

/** 장소 상세 상태 — 목록에서 받은 요약으로 먼저 그리고, 상세를 받아 채워요 */
class PlaceDetailViewModel(val summary: PlaceSummary) : ViewModel() {
  var detail by mutableStateOf<PlaceDetail?>(null)
    private set
  var error by mutableStateOf<ApiError?>(null)
    private set
  var isLoading by mutableStateOf(false)
    private set

  suspend fun load() {
    if (isLoading) return
    isLoading = true
    error = null
    try {
      detail = Api.client.data(PlannerApi.place(summary.placeId))
    } catch (e: ApiError) {
      error = e
    } finally {
      isLoading = false
    }
  }
}

/**
 * 장소 상세 · PLAN-07 (디자인 캔버스 '3 플래너 › PlaceDetail', iOS `PlaceDetailView.swift`)
 * - 위: 사진 넘겨 보기 · 아래 시트: 분류 · 이름 · 주소 · 이용 정보 · 소개 · 출처
 * - 검색에서 열었으면 아래에 '일정에 추가' (담을 날은 검색 화면과 같이 써요)
 * - 검색 밖(여행 지도 · 지역 상세)에서 열었으면 아래에 '일정에 담기' → 여행 · 날짜 고르는 시트
 */
@Composable
fun PlaceDetailScreen(summary: PlaceSummary, fromSearch: Boolean, allowsAddToTrip: Boolean = false) {
  val viewModel = viewModel(key = "place-${summary.placeId}") { PlaceDetailViewModel(summary) }
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()
  val scope = rememberCoroutineScope()
  // 검색에서 열었을 때만 담기 (검색이 닫혔으면 숨겨요)
  val search = if (fromSearch) PlaceSearchViewModel.active?.takeIf { it.trip != null } else null
  var addingPlace by remember { mutableStateOf<PlaceSummary?>(null) }
  val tripBar = search == null && allowsAddToTrip

  LaunchedEffect(viewModel) { if (viewModel.detail == null) viewModel.load() }
  LaunchedEffect(Unit) { RegionCatalog.shared.loadIfNeeded() }
  LaunchedEffect(search) { search?.messages?.collect { toast.show(it) } }

  val detail = viewModel.detail
  val images = detail?.imageUrls?.takeIf { it.isNotEmpty() } ?: listOfNotNull(detail?.thumbnailUrl ?: summary.thumbnailUrl)

  Box(Modifier.fillMaxSize().background(EG.background)) {
    Column(Modifier.fillMaxSize()) {
      BoxWithConstraints(Modifier.weight(1f)) {
      // 내용이 짧아도 시트가 화면 끝까지 닿게 (아래 테두리가 중간에 보이지 않게)
      val sheetMinHeight = maxHeight - HERO_HEIGHT + 28.dp
      Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Hero(images, summary.title)
        Column(
          Modifier
            .offset(y = (-24).dp)
            .fillMaxWidth()
            .heightIn(min = sheetMinHeight)
            .background(EG.background, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
            .border(3.dp, EG.outline, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          DetailBody(summary, detail)
          when {
            viewModel.error != null && detail == null -> {
              EGBanner(EGBannerKind.ERROR, viewModel.error!!.userMessage, title = "자세한 정보를 못 불러왔어요")
              EGButton("다시 시도", { scope.launch { viewModel.load() } }, Modifier.fillMaxWidth(), size = EGButtonSize.SMALL)
            }
            detail == null -> Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(color = EG.textSecondary, strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
            }
          }
          SourceNote()
        }
      }
      }

      if (search != null) {
        val trip = search.trip
        PlannerBottomBar(Modifier.navigationBarsPadding()) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TripDayMenu(trip?.days.orEmpty(), search.selectedDay, { search.selectedDay = it })
            val picked = search.isPicked(summary.placeId)
            val busy = summary.placeId in search.pending
            EGButton(
              {
                val day = search.selectedDay
                scope.launch {
                  if (search.toggle(summary)) toast.show(if (picked) "${day}일차에서 뺐어요" else "${day}일차에 담았어요")
                }
              },
              Modifier.weight(1f),
              role = if (picked) EGButtonRole.SECONDARY else EGButtonRole.CONFIRM,
              size = EGButtonSize.LARGE,
              enabled = !busy,
            ) {
              if (busy) CircularProgressIndicator(color = EG.textTitle, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
              else Text(if (picked) "✓ 담음 · 빼기" else "일정에 추가")
            }
          }
        }
      } else if (tripBar) {
        PlannerBottomBar(Modifier.navigationBarsPadding()) {
          EGButton({ addingPlace = detail?.summary ?: summary }, Modifier.fillMaxWidth(), size = EGButtonSize.LARGE) {
            EGIcon(R.drawable.ic_calendar, tint = EG.textTitle, size = 20.dp)
            Text("일정에 담기", modifier = Modifier.padding(start = 8.dp))
          }
        }
      } else {
        Box(Modifier.navigationBarsPadding())
      }
    }

    EGIconButton(
      R.drawable.ic_back,
      "뒤로",
      { backStack.removeLastOrNull() },
      Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp),
    )
    EGToastHost(toast, bottomInset = if (search != null || tripBar) 100.dp else 24.dp)
  }

  if (tripBar) AddToTripHost(addingPlace, { addingPlace = it }) { toast.show(it) }
}

private val HERO_HEIGHT = 300.dp

/** 사진 넘겨 보기 (없으면 그림 아이콘) */
@Composable
private fun Hero(images: List<String>, title: String) {
  val height = HERO_HEIGHT
  if (images.isEmpty()) {
    Box(Modifier.fillMaxWidth().height(height).background(EG.surfaceMuted), contentAlignment = Alignment.Center) {
      EGIcon(R.drawable.ic_photo, tint = EG.lineDashed, size = 54.dp)
    }
    return
  }
  val pager = rememberPagerState { images.size }
  Box(
    Modifier
      .fillMaxWidth()
      .height(height)
      .background(EG.surfaceMuted)
      .semantics { contentDescription = "$title 사진 ${images.size}장" },
  ) {
    HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
      SubcomposeAsyncImage(
        model = images[page],
        contentDescription = null,
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        loading = { Box(Modifier.fillMaxSize().background(EG.surfaceMuted)) },
        error = {
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EGIcon(R.drawable.ic_photo, tint = EG.lineDashed, size = 54.dp)
          }
        },
        modifier = Modifier.fillMaxSize(),
      )
    }
    if (images.size > 1) {
      Text(
        "${pager.currentPage + 1} / ${images.size}",
        style = EGFont.body(12.sp, FontWeight.Bold),
        color = EG.surface,
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(end = 14.dp, bottom = 36.dp)
          .background(EG.outline.copy(alpha = 0.7f), CircleShape)
          .padding(horizontal = 10.dp, vertical = 4.dp)
          .clearAndSetSemantics {},
      )
    }
  }
}

@Composable
private fun DetailBody(summary: PlaceSummary, detail: PlaceDetail?) {
  val category = PlaceCategory.name(detail?.contentTypeId ?: summary.contentTypeId)
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if (category != null) EGTag(category, tone = categoryTone(detail?.contentTypeId ?: summary.contentTypeId), medium = true)
    Text(detail?.title ?: summary.title, style = EGFont.display(28.sp), color = EG.textTitle, modifier = Modifier.semantics { heading() })
    val address = detail?.addr?.takeIf { it.isNotBlank() } ?: RegionCatalog.shared.displayName(summary.region)
    Text(address, style = EGType.caption, color = EG.textSecondary)
  }
  if (detail == null) return

  val facts = listOfNotNull(
    TourText.clean(detail.useTime)?.let { "이용시간" to it },
    TourText.clean(detail.restDate)?.let { "휴무일" to it },
    TourText.clean(detail.tel)?.let { "문의" to it },
  )
  if (facts.isNotEmpty()) {
    Column(Modifier.fillMaxWidth().egCard(padding = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      facts.forEach { (label, value) ->
        Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(label, style = EGType.label, color = EG.textSecondary, modifier = Modifier.width(62.dp))
          Text(value, style = EGFont.body(14.sp), color = EG.textBody, modifier = Modifier.weight(1f))
        }
      }
    }
  }
  TourText.clean(detail.overview)?.let { overview ->
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("소개", style = EGFont.display(18.sp), color = EG.textTitle, modifier = Modifier.semantics { heading() })
      Text(overview, style = EGFont.body(14.sp).copy(lineHeight = 22.sp), color = EG.textBody)
    }
  }
}

@Composable
private fun SourceNote() {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    EGIcon(R.drawable.ic_info, tint = EG.textSecondary, size = 14.dp)
    Text("정보 출처: 한국관광공사 국문 관광정보 서비스", style = EGType.captionSmall, color = EG.textSecondary)
  }
}
