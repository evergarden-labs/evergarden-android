package com.ysj.evergarden.ui.planner

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGBanner
import com.ysj.evergarden.designsystem.EGBannerKind
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGCardStyle
import com.ysj.evergarden.designsystem.EGChip
import com.ysj.evergarden.designsystem.EGChipStyle
import com.ysj.evergarden.designsystem.EGEmptyStateView
import com.ysj.evergarden.designsystem.EGFlowRow
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGLineText
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGMenu
import com.ysj.evergarden.designsystem.EGMenuItem
import com.ysj.evergarden.designsystem.EGSearchField
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egCard
import com.ysj.evergarden.designsystem.egCardClickable
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.planner.PlaceCategory
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.planner.RegionSummary
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.PlaceDetailKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 장소 검색 · PLAN-06 (디자인 캔버스 '3 플래너 › PlaceSearch', iOS `PlaceSearchView.swift`)
 * - 위: 검색칸 · 지역 메뉴 · 분류 칩
 * - 검색어가 없으면 최근 검색 · 이 일정의 여행지 카드 (눌러서 그 지역 둘러보기)
 * - 결과를 누르면 장소 상세, '+ 추가'로 아래에서 고른 날에 바로 담아요
 */
@Composable
fun PlaceSearchScreen(tripId: Long, dayNumber: Int) {
  val context = LocalContext.current
  val viewModel = viewModel(key = "place-search-$tripId") {
    PlaceSearchViewModel(
      tripId,
      dayNumber,
      PlannerEvents.stashed(tripId),
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )
  }
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()
  val scope = rememberCoroutineScope()
  val focus = LocalFocusManager.current

  LaunchedEffect(Unit) { RegionCatalog.shared.loadIfNeeded() }
  LaunchedEffect(viewModel) { viewModel.messages.collect { toast.show(it) } }
  // 글자를 치는 동안은 잠깐 기다렸다가 찾아요
  val query = viewModel.query
  LaunchedEffect(query) {
    if (query.keyword.isNotEmpty()) delay(350)
    viewModel.search()
  }

  fun close() {
    val count = viewModel.addedHere.size
    if (count > 0) PlannerEvents.messageForDetail("${count}곳을 담았어요")
    backStack.removeLastOrNull()
  }

  Box(Modifier.fillMaxSize().background(EG.background)) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
      // 검색칸
      Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        EGIconButton(R.drawable.ic_back, "뒤로", ::close, diameter = 42.dp)
        EGSearchField(
          viewModel.keyword,
          { viewModel.keyword = it },
          Modifier.weight(1f),
          placeholder = "장소 이름이나 지역으로 찾기",
          onSubmit = {
            viewModel.rememberKeyword()
            focus.clearFocus()
          },
        )
      }

      FilterRow(viewModel)

      Box(Modifier.weight(1f)) {
        when (val phase = viewModel.phase) {
          PlaceSearchViewModel.Phase.Idle -> IdleContent(viewModel)
          PlaceSearchViewModel.Phase.Loading -> EGLoadingView()
          is PlaceSearchViewModel.Phase.Failed -> FailedContent(phase.error, viewModel::retry)
          PlaceSearchViewModel.Phase.Loaded -> ResultList(
            viewModel,
            open = { place ->
              focus.clearFocus()
              backStack.add(PlaceDetailKey(place, fromSearch = true))
            },
            toggle = { place ->
              val day = viewModel.selectedDay
              scope.launch {
                val wasPicked = viewModel.isPicked(place.placeId)
                if (viewModel.toggle(place)) toast.show(if (wasPicked) "${day}일차에서 뺐어요" else "${day}일차에 담았어요")
              }
            },
          )
        }
      }

      PlannerBottomBar {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          TripDayMenu(viewModel.trip?.days.orEmpty(), viewModel.selectedDay, { viewModel.selectedDay = it })
          val count = viewModel.addedHere.size
          EGButton(
            if (count > 0) "${count}곳 담고 일정으로" else "일정으로 돌아가기",
            ::close,
            Modifier.weight(1f),
            role = if (count > 0) EGButtonRole.CONFIRM else EGButtonRole.SECONDARY,
            size = EGButtonSize.LARGE,
          )
        }
      }
    }
    EGToastHost(toast, bottomInset = 100.dp)
  }
}

private const val PREFS_NAME = "evergarden"

/** 지역 메뉴 · 분류 칩 */
@Composable
private fun FilterRow(viewModel: PlaceSearchViewModel) {
  var regionMenu by remember { mutableStateOf(false) }
  LazyRow(
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    item {
      Box {
        val region = viewModel.region
        Row(
          Modifier
            .heightIn(min = 34.dp)
            .background(if (region != null) EG.greenTint else EG.surface, CircleShape)
            .border(2.dp, if (region != null) EG.green else EG.lineMuted, CircleShape)
            .clip(CircleShape)
            .clickable(role = Role.DropdownList) { regionMenu = true }
            .semantics { contentDescription = "지역: ${region?.let(RegionCatalog.shared::displayName) ?: "전체 지역"}" }
            .padding(horizontal = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          EGIcon(R.drawable.ic_pin, tint = if (region != null) EG.greenText else EG.textSecondary, size = 14.dp)
          Text(
            region?.let(RegionCatalog.shared::displayName) ?: "전체 지역",
            style = EGFont.body(13.sp, FontWeight.Bold),
            color = if (region != null) EG.greenText else EG.textBody,
            maxLines = 1,
          )
          EGIcon(R.drawable.ic_chevron_down, tint = if (region != null) EG.greenText else EG.textSecondary, size = 11.dp)
        }
        EGMenu(
          expanded = regionMenu,
          onDismiss = { regionMenu = false },
          header = "지역",
          items = listOf(EGMenuItem((if (region == null) "✓ " else "") + "전체 지역") { viewModel.selectRegion(null) }) +
            viewModel.trip?.regions.orEmpty().map { item ->
              EGMenuItem((if (item.code == region?.code) "✓ " else "") + RegionCatalog.shared.displayName(item)) { viewModel.selectRegion(item) }
            },
        )
      }
    }
    items(PlaceCategory.filters, key = { it.second ?: "all" }) { (title, id) ->
      EGChip(
        title,
        style = if (viewModel.category == id) EGChipStyle.FILTER_ON else EGChipStyle.FILTER_OFF,
        onClick = { viewModel.category = id },
      )
    }
  }
}

/** 검색어가 없을 때: 최근 검색 · 이 일정의 여행지 */
@Composable
private fun IdleContent(viewModel: PlaceSearchViewModel) {
  val regions = viewModel.trip?.regions.orEmpty()
  LazyColumn(
    Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    if (viewModel.recent.isNotEmpty()) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          SectionTitle("최근 검색")
          EGFlowRow {
            viewModel.recent.forEach { word ->
              EGChip(word, style = EGChipStyle.SELECTED, onRemove = { viewModel.forget(word) }, onClick = { viewModel.keyword = word })
            }
          }
        }
      }
    }
    if (regions.isNotEmpty()) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          SectionTitle("이 일정의 여행지")
          regions.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              pair.forEach { region -> RegionCard(region, viewModel.regionCounts[region.code], Modifier.weight(1f)) { viewModel.browse(region) } }
              if (pair.size == 1) Box(Modifier.weight(1f))
            }
          }
          Text("카드를 누르면 그 지역 장소를 둘러봐요", style = EGType.captionSmall, color = EG.textSecondary)
        }
      }
    }
  }
}

@Composable
private fun SectionTitle(text: String) {
  Text(text, style = EGFont.display(17.sp), color = EG.textTitle, modifier = Modifier.semantics { heading() })
}

@Composable
private fun RegionCard(region: RegionSummary, count: Int?, modifier: Modifier, onClick: () -> Unit) {
  val name = RegionCatalog.shared.displayName(region)
  Column(
    modifier
      .egCardClickable(onClick)
      .egCard(EGCardStyle.EMPHASIZED, padding = 14.dp)
      .semantics(mergeDescendants = true) { contentDescription = "$name 둘러보기" + (count?.let { ", 장소 ${it}곳" } ?: "") },
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    EGIcon(R.drawable.ic_pin, tint = EG.green, size = 18.dp)
    EGLineText(name, EGFont.body(15.sp, FontWeight.Bold), EG.textTitle)
    Text(count?.let { "장소 ${"%,d".format(it)}곳" } ?: "둘러보기", style = EGType.captionSmall, color = EG.textSecondary)
  }
}

@Composable
private fun FailedContent(error: ApiError, retry: () -> Unit) {
  Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (error.code == ApiErrorCode.TOUR_API_UNAVAILABLE) {
      EGBanner(EGBannerKind.WARNING, "한국관광공사 서비스가 응답하지 않아요. 잠시 후 다시 찾아 주세요.", title = "관광 정보를 잠깐 못 불러와요")
    } else {
      EGBanner(EGBannerKind.ERROR, error.userMessage, title = "검색하지 못했어요")
    }
    EGButton("다시 시도", retry, Modifier.fillMaxWidth(), size = EGButtonSize.SMALL)
  }
}

@Composable
private fun ResultList(
  viewModel: PlaceSearchViewModel,
  open: (com.ysj.evergarden.planner.PlaceSummary) -> Unit,
  toggle: (com.ysj.evergarden.planner.PlaceSummary) -> Unit,
) {
  val results = viewModel.results
  val query = viewModel.query
  if (results.isEmpty()) {
    EGEmptyStateView(
      if (query.keyword.isNotEmpty()) "'${query.keyword}'에 맞는 장소가 없어요" else "이 지역에 등록된 장소가 없어요",
      "다른 이름이나 지역 · 분류로 찾아 보세요.",
    )
    return
  }
  val regionName = viewModel.region?.let(RegionCatalog.shared::displayName)
  LazyColumn(
    Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    item {
      val head = if (query.keyword.isNotEmpty()) "'${query.keyword}' 검색 결과" else "${regionName ?: "전체"} 장소"
      Text(
        "$head ${"%,d".format(viewModel.totalCount)}곳 · 한국관광공사 제공",
        style = EGType.captionSmall,
        color = EG.textSecondary,
      )
    }
    items(results, key = { it.placeId }) { place ->
      LaunchedEffect(place.placeId) { viewModel.loadMoreIfNeeded(place) }
      PlaceResultRow(
        place,
        RegionCatalog.shared.displayName(place.region),
        open = { open(place) },
        picked = viewModel.isPicked(place.placeId),
        busy = place.placeId in viewModel.pending,
        toggle = { toggle(place) },
      )
    }
    if (viewModel.isLoadingMore) {
      item {
        Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = EG.textSecondary, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
        }
      }
    }
  }
}
