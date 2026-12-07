package com.ysj.evergarden.ui.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.community.CommunityApi
import com.ysj.evergarden.community.SharedCourseSummary
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGEmptyStateView
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.planner.GeoDistance
import com.ysj.evergarden.planner.PlaceCategory
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.planner.TripDetail
import com.ysj.evergarden.planner.TripFormatting
import com.ysj.evergarden.planner.TripPlace
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.PlaceDetailKey
import com.ysj.evergarden.ui.planner.CourseSummary
import com.ysj.evergarden.ui.planner.LegDistance
import com.ysj.evergarden.ui.planner.TripDayMap
import kotlinx.coroutines.launch

/**
 * 게시물에 공유된 코스 미리보기 상태 (COMM-03, iOS `SharedCourseModel`)
 * 서버가 게시물을 거쳐서만 원본을 보여 줘요. 원본이나 게시물이 지워졌으면(404) '삭제된 여행 코스' 화면으로
 */
class SharedCourseViewModel(val postId: Long) : ViewModel() {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
    /** 원본이나 게시물이 지워졌어요 */
    data object Gone : Phase
  }

  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  var trip by mutableStateOf<TripDetail?>(null)
    private set
  var selectedDay by mutableIntStateOf(1)

  val days get() = trip?.days.orEmpty()
  val currentDay get() = days.firstOrNull { it.dayNumber == selectedDay } ?: days.firstOrNull()

  init { load() }

  fun load() {
    viewModelScope.launch {
      if (trip == null) phase = Phase.Loading
      try {
        trip = Api.client.data(CommunityApi.sharedCourse(postId))
        phase = Phase.Loaded
      } catch (e: ApiError) {
        if (e.code == ApiErrorCode.POST_NOT_FOUND || e.code == ApiErrorCode.TRIP_NOT_FOUND) {
          phase = Phase.Gone
          CommunityEvents.markShareGone(postId)
        } else if (trip == null) {
          phase = Phase.Failed(e)
        }
      }
    }
  }
}

private val PreviewBadgeFill = Color(0xFFCFE6C6)
private val PreviewBadgeText = Color(0xFF22331C)
private val MemoFill = Color(0xFFFFF1C9)
private val MemoText = Color(0xFF5E4636)

/**
 * 공유된 코스 미리보기 (COMM-03) — 디자인 캔버스 'SharedCourse'
 * 위: 플래너와 같은 코스 지도(번호 핀 · 동선 · 이동 반경) + 총 이동 · 반경 요약
 * 아래 시트: '공유된 여행 코스 · 미리보기' 배지 · 제목 · 글쓴이 · 지역 · 기간 · 장소 수
 *           → 일차 탭 → 장소 목록(구간 직선거리 · 메모, 누르면 장소 정보) → 내 일정으로 가져오기
 * 읽기 전용이에요. 고치려면 가져와서 내 일정에서 고쳐요
 */
@Composable
fun SharedCourseScreen(postId: Long, course: SharedCourseSummary, authorName: String, canImport: Boolean) {
  val viewModel = viewModel(key = "shared-course-$postId") { SharedCourseViewModel(postId) }
  val backStack = LocalBackStack.current
  var showImport by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { RegionCatalog.shared.loadIfNeeded() }

  Box(Modifier.fillMaxSize()) {
    when (val phase = viewModel.phase) {
      SharedCourseViewModel.Phase.Loading -> EGLoadingView(Modifier.fillMaxSize().egPixelBackground(EGPattern.COMMUNITY))
      is SharedCourseViewModel.Phase.Failed -> EGErrorStateView(
        phase.error,
        Modifier.fillMaxSize().egPixelBackground(EGPattern.COMMUNITY),
        retry = viewModel::load,
        back = { backStack.removeLastOrNull() },
      )
      SharedCourseViewModel.Phase.Gone -> EGEmptyStateView(
        "삭제된 여행 코스예요",
        "작성자가 원본 일정이나 게시물을 지워서 볼 수 없어요.",
        Modifier.fillMaxSize().egPixelBackground(EGPattern.COMMUNITY),
      ) {
        EGButton("게시물로 돌아가기", { backStack.removeLastOrNull() }, role = EGButtonRole.SECONDARY)
      }
      SharedCourseViewModel.Phase.Loaded -> viewModel.trip?.let { trip ->
        Content(trip, viewModel, authorName, canImport) { showImport = true }
      }
    }
    EGIconButton(
      R.drawable.ic_back,
      "게시물로 돌아가기",
      { backStack.removeLastOrNull() },
      Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 16.dp, top = 4.dp),
    )
  }

  if (showImport) {
    CourseImportSheet(
      postId,
      course,
      onDismiss = { showImport = false },
      onSourceGone = viewModel::load,
    )
  }
}

@Composable
private fun Content(trip: TripDetail, viewModel: SharedCourseViewModel, authorName: String, canImport: Boolean, onImport: () -> Unit) {
  val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val day = viewModel.currentDay
  Box(Modifier.fillMaxSize().background(EG.background)) {
    TripDayMap(day, Modifier.fillMaxWidth().height(statusTop + 400.dp), topInset = statusTop + 120.dp, bottomInset = 90.dp)
    Column(Modifier.fillMaxSize()) {
      Box(Modifier.fillMaxWidth().height(statusTop + 290.dp)) {
        CourseSummary(
          day?.places?.map { it.place }.orEmpty(),
          Modifier.align(Alignment.TopCenter).padding(top = statusTop + 6.dp),
        )
      }
      Sheet(trip, viewModel, authorName, canImport, onImport, Modifier.weight(1f))
    }
  }
}

@Composable
private fun Sheet(
  trip: TripDetail,
  viewModel: SharedCourseViewModel,
  authorName: String,
  canImport: Boolean,
  onImport: () -> Unit,
  modifier: Modifier,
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
    Header(trip, authorName)
    DayTabs(viewModel)
    Box(Modifier.weight(1f)) { StopList(viewModel) }
    if (canImport) {
      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(EG.lineSoft))
        Text(
          "장소와 순서 · 메모가 내 일정으로 복사돼요. 원본은 바뀌지 않아요.",
          style = EGFont.body(12.sp),
          color = EG.textSecondary,
          modifier = Modifier.padding(top = 2.dp),
        )
        EGButton("내 일정으로 가져오기", onImport, Modifier.fillMaxWidth(), role = EGButtonRole.PRIMARY, size = EGButtonSize.LARGE)
      }
    }
  }
}

@Composable
private fun Header(trip: TripDetail, authorName: String) {
  // 지역 목록이 오면 "제주 제주시"처럼 다시 그려요
  RegionCatalog.shared.items.collectAsState().value
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      Modifier.background(PreviewBadgeFill, CircleShape).padding(horizontal = 9.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      EGIcon(R.drawable.ic_eye, tint = PreviewBadgeText, size = 14.dp)
      Text("공유된 여행 코스 · 미리보기", style = EGFont.body(12.sp, FontWeight.Bold), color = PreviewBadgeText)
    }
    Text(trip.title, style = EGFont.display(26.sp), color = EG.textBody, maxLines = 2, modifier = Modifier.semantics { heading() })
    Text(
      buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = EG.textBody)) { append(authorName) }
        withStyle(SpanStyle(color = EG.textSecondary)) { append(" · " + subtitle(trip)) }
      },
      style = EGFont.body(13.sp),
      maxLines = 2,
    )
  }
}

/** "제주 제주시, 제주 서귀포시 · 1박 2일 · 4곳" (원본 날짜는 가져오면 바뀌어서 길이만 보여요) */
private fun subtitle(trip: TripDetail): String {
  val regions = trip.regions.joinToString(", ") { RegionCatalog.shared.displayName(it) }
  return listOfNotNull(regions.ifEmpty { null }, TripFormatting.length(trip.startDate, trip.endDate), "${trip.placeCount}곳")
    .joinToString(" · ")
}

@Composable
private fun DayTabs(viewModel: SharedCourseViewModel) {
  val current = viewModel.currentDay
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    LazyRow(
      Modifier.weight(1f),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(vertical = 2.dp),
    ) {
      items(viewModel.days, key = { it.dayNumber }) { day ->
        val selected = day.dayNumber == current?.dayNumber
        Text(
          "${day.dayNumber}일차",
          style = EGFont.display(16.sp),
          color = EG.textTitle,
          modifier = Modifier
            .height(40.dp)
            .background(if (selected) EG.buttonPrimary else EG.surface, CircleShape)
            .border(2.dp, EG.outline, CircleShape)
            .clickable(role = Role.Tab) { viewModel.selectedDay = day.dayNumber }
            .semantics { this.selected = selected }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        )
      }
    }
    val places = current?.places.orEmpty()
    if (places.size >= 2) {
      Text("이동 ${GeoDistance.text(GeoDistance.total(places.map { it.place }))}", style = EGFont.body(12.sp), color = EG.textSecondary)
    }
  }
}

@Composable
private fun StopList(viewModel: SharedCourseViewModel) {
  val places = viewModel.currentDay?.places.orEmpty()
  if (places.isEmpty()) {
    Text("이 날은 담은 장소가 없어요.", style = EGType.caption, color = EG.textSecondary, modifier = Modifier.padding(vertical = 12.dp))
    return
  }
  LazyColumn(Modifier.fillMaxSize()) {
    itemsIndexed(places, key = { _, stop -> stop.tripPlaceId }) { index, stop ->
      Column {
        if (index > 0) LegDistance(GeoDistance.meters(places[index - 1].place, stop.place))
        StopRow(index + 1, stop)
      }
    }
  }
}

/** 장소 한 줄 (읽기 전용, 메모 말풍선). 누르면 장소 정보 */
@Composable
private fun StopRow(number: Int, stop: TripPlace) {
  val backStack = LocalBackStack.current
  val category = PlaceCategory.name(stop.place.contentTypeId)
  val memo = stop.memo?.takeIf { it.isNotBlank() }
  Row(
    Modifier
      .fillMaxWidth()
      .clickable(onClickLabel = "장소 정보 보기") { backStack.add(PlaceDetailKey(stop.place)) }
      .semantics(mergeDescendants = true) {
        contentDescription = "${number}번째, ${stop.place.title}" + (memo?.let { ", 메모 $it" } ?: "")
      }
      .padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      Modifier.size(32.dp).background(EG.buttonPrimary, CircleShape).border(2.dp, EG.outline, CircleShape),
      contentAlignment = Alignment.Center,
    ) { Text("$number", style = EGFont.display(16.sp), color = EG.textTitle) }

    Column(Modifier.weight(1f).padding(top = 5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        buildAnnotatedString {
          withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp, color = EG.textBody)) { append(stop.place.title) }
          if (category != null) withStyle(SpanStyle(fontSize = 12.sp, color = EG.textSecondary)) { append(" · $category") }
        },
        style = EGFont.body(15.sp),
        maxLines = 2,
      )
      if (memo != null) {
        Text(
          memo,
          style = EGFont.body(12.sp),
          color = MemoText,
          modifier = Modifier
            .background(MemoFill, RoundedCornerShape(topStart = 10.dp, bottomStart = 2.dp, bottomEnd = 10.dp, topEnd = 10.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        )
      }
    }
    EGIcon(R.drawable.ic_chevron_right, Modifier.padding(top = 10.dp), tint = EG.lineDashed, size = 12.dp)
  }
}
