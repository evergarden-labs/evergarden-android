package com.ysj.evergarden.ui.archive

import com.ysj.evergarden.ui.tabs.tabBarInset
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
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
import com.ysj.evergarden.archive.ArchiveApi
import com.ysj.evergarden.archive.ArchiveBackdrop
import com.ysj.evergarden.archive.ArchiveCover
import com.ysj.evergarden.archive.ArchiveSearchQuery
import com.ysj.evergarden.archive.ArchiveSummary
import com.ysj.evergarden.archive.ArchiveText
import com.ysj.evergarden.archive.ArchiveTheme
import com.ysj.evergarden.archive.CollaborationStatus
import com.ysj.evergarden.archive.PolaroidFrame
import com.ysj.evergarden.archive.ScrapTape
import com.ysj.evergarden.archive.subjectParticle
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGChip
import com.ysj.evergarden.designsystem.EGChipStyle
import com.ysj.evergarden.designsystem.EGEmptyStateTop
import com.ysj.evergarden.designsystem.EGEmptyStateView
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGSearchField
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.network.CursorPage
import com.ysj.evergarden.network.ApiRequest
import com.ysj.evergarden.network.CursorMeta
import com.ysj.evergarden.network.PageSize
import com.ysj.evergarden.ui.ArchiveCreateKey
import com.ysj.evergarden.ui.ArchiveDetailKey
import com.ysj.evergarden.ui.LocalBackStack
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * 아카이브 목록 · 검색 상태 (ARCH-03 · ARCH-04, iOS `ArchiveListModel`)
 * - 커서 방식이지만 화면은 테마별 책장이라 끝까지 한꺼번에 받아 둬요 (최대 10 × 50개)
 * - 검색창 한 칸으로 이름과 여행 기간을 같이 찾아요 ("2026.12"면 기간 결과를 먼저, 이름으로만 걸린 것을 뒤에)
 * - 사진 주소는 1시간 뒤 만료되는 서명 주소라 화면에 들어올 때마다 새로 받아요
 */
class ArchiveListViewModel : ViewModel() {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
  }

  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  var archives by mutableStateOf<List<ArchiveSummary>>(emptyList())
    private set
  var isRefreshing by mutableStateOf(false)
    private set
  /** 테마 필터 — null이면 전체 */
  var themeFilter by mutableStateOf<ArchiveTheme?>(null)

  var queryText by mutableStateOf("")
    private set
  var searchQuery by mutableStateOf<ArchiveSearchQuery?>(null)
    private set
  var searchResults by mutableStateOf<List<ArchiveSummary>>(emptyList())
    private set
  var isSearching by mutableStateOf(false)
    private set
  var searchError by mutableStateOf<ApiError?>(null)
    private set

  private val _messages = Channel<String>(Channel.BUFFERED)
  val messages = _messages.receiveAsFlow()
  private var searchJob: Job? = null

  init {
    viewModelScope.launch { ArchiveEvents.changed.collect { reload() } }
  }

  /** 지금 보여 줄 목록 (검색 중이면 검색 결과) */
  val visible get() = if (searchQuery == null) archives else searchResults

  /** 책장에 올릴 테마 — 필터가 있으면 그 테마만 */
  val shelves get() = themeFilter?.let { listOf(it) } ?: ArchiveTheme.entries

  fun archives(theme: ArchiveTheme) = visible.filter { it.theme == theme }

  /** 화면에 들어올 때마다 · 당겨서 새로고침 */
  suspend fun reload() {
    if (archives.isEmpty()) phase = Phase.Loading
    try {
      archives = fetchAll { ArchiveApi.archives(it, PageSize.MAX) }
      phase = Phase.Loaded
    } catch (e: ApiError) {
      if (archives.isEmpty()) phase = Phase.Failed(e) else _messages.send(e.userMessage)
    }
    searchQuery?.let { search(it) }
  }

  fun retry() { viewModelScope.launch { reload() } }

  fun refresh() {
    viewModelScope.launch {
      isRefreshing = true
      reload()
      isRefreshing = false
    }
  }

  /** 검색창 글자가 바뀔 때 — 멈추고 0.35초 뒤에 찾아요. 빈 글자면 검색을 꺼요 */
  fun type(text: String) {
    queryText = text
    searchJob?.cancel()
    val query = ArchiveSearchQuery.of(text)
    if (query == null) {
      searchQuery = null
      searchResults = emptyList()
      searchError = null
      return
    }
    searchJob = viewModelScope.launch {
      delay(350)
      search(query)
    }
  }

  private suspend fun search(query: ArchiveSearchQuery) {
    searchQuery = query
    isSearching = true
    try {
      val found = mutableListOf<ArchiveSummary>()
      if (query.isPeriod) found += fetchAll { ArchiveApi.search(null, query.from, query.to, it, PageSize.MAX) }
      val byName = fetchAll { ArchiveApi.search(query.keyword, null, null, it, PageSize.MAX) }
      val known = found.map { it.archiveId }.toSet()
      found += byName.filterNot { it.archiveId in known }
      if (searchQuery != query) return
      searchResults = found
      searchError = null
    } catch (e: ApiError) {
      if (searchQuery != query) return
      searchResults = emptyList()
      searchError = e
    } finally {
      isSearching = false
    }
  }

  private suspend fun fetchAll(request: (String?) -> ApiRequest<List<ArchiveSummary>, CursorMeta>): List<ArchiveSummary> {
    val all = mutableListOf<ArchiveSummary>()
    var cursor: String? = null
    repeat(MAX_PAGES) {
      val page: CursorPage<ArchiveSummary> = Api.client.cursorPage(request(cursor))
      val known = all.map { it.archiveId }.toSet()
      all += page.items.filterNot { it.archiveId in known }
      val next = page.meta.nextCursor
      if (!page.meta.hasNext || next == null) return all
      cursor = next
    }
    return all
  }

  private companion object {
    const val MAX_PAGES = 10
  }
}

// 벽에 단 선반 — 크림 바탕 위 나무 판자
private val Plank = Color(0xFFB9804F)
private val PlankLight = Color(0xFFD49A62)
private val ShelfTag = Color(0xFFF9D58C)
private val LedgeLine = Color(0xFF4A2F1E)
private val Label = Color(0xFFFFF1DC)
private val CardInk = Color(0xFF2E1D12)

/**
 * 나의 아카이브 (ARCH-03 · ARCH-04) — 디자인 캔버스 '4 아카이브 › Archive'
 * 위: 제목 + '새 아카이브', 검색창(이름 또는 "2026.12"처럼 연·월), 테마 필터
 * 아래: 나무 책장. 테마마다 한 칸 — 책은 책등, 폴라로이드는 사진 카드, 앨범은 앞표지, 스크랩북은 코르크 카드
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveListScreen() {
  val viewModel = viewModel { ArchiveListViewModel() }
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()

  // 들어올 때마다 새로 받아요 (사진 주소가 1시간 뒤 만료돼요)
  LaunchedEffect(viewModel) { viewModel.reload() }
  LaunchedEffect(viewModel) { viewModel.messages.collect { toast.show(it) } }

  Box(Modifier.fillMaxSize().egPixelBackground(EGPattern.ARCHIVE)) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(
          bitmap = ImageBitmap.imageResource(R.drawable.pixel_icon_archive),
          contentDescription = null,
          filterQuality = FilterQuality.None,
          modifier = Modifier.height(28.dp),
        )
        Text(
          "나의 아카이브",
          style = EGType.screenTitle,
          color = EG.textBody,
          modifier = Modifier.padding(start = 8.dp).weight(1f).semantics { heading() },
        )
        EGButton("+ 새 아카이브", { backStack.add(ArchiveCreateKey) }, role = EGButtonRole.PRIMARY, size = EGButtonSize.SMALL)
      }
      EGSearchField(
        viewModel.queryText,
        viewModel::type,
        Modifier.padding(horizontal = 20.dp),
        placeholder = "이름이나 여행 기간(2026.12)으로 찾기",
      )
      Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        EGChip("전체", style = if (viewModel.themeFilter == null) EGChipStyle.FILTER_ON else EGChipStyle.FILTER_OFF) {
          viewModel.themeFilter = null
        }
        ArchiveTheme.entries.forEach { theme ->
          EGChip(theme.label, style = if (viewModel.themeFilter == theme) EGChipStyle.FILTER_ON else EGChipStyle.FILTER_OFF) {
            viewModel.themeFilter = theme
          }
        }
      }

      when (val phase = viewModel.phase) {
        ArchiveListViewModel.Phase.Loading -> EGLoadingView(Modifier.fillMaxSize())
        is ArchiveListViewModel.Phase.Failed -> EGErrorStateView(phase.error, Modifier.fillMaxSize(), retry = viewModel::retry)
        ArchiveListViewModel.Phase.Loaded -> PullToRefreshBox(viewModel.isRefreshing, viewModel::refresh, Modifier.fillMaxSize()) {
          if (viewModel.archives.isEmpty()) {
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = tabBarInset(16.dp))) {
              EGEmptyStateView("아직 아카이브가 없어요", "여행 사진을 모아\n책이나 앨범으로 꾸며 보세요.", Modifier.padding(top = EGEmptyStateTop)) {
                EGButton("+ 새 아카이브", { backStack.add(ArchiveCreateKey) }, role = EGButtonRole.PRIMARY, size = EGButtonSize.SMALL)
              }
            }
          } else {
            Bookcase(viewModel) { backStack.add(ArchiveDetailKey(it)) }
          }
        }
      }
    }
    EGToastHost(toast)
  }
}

/** 벽에 단 선반 — 다른 탭과 같은 크림 바탕 위에, 종류마다 나무 판자 하나씩 */
@Composable
private fun Bookcase(viewModel: ArchiveListViewModel, onOpen: (ArchiveSummary) -> Unit) {
  LazyColumn(
    Modifier.fillMaxSize(),
    // 아래는 하단 탭 바 높이만큼
    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = tabBarInset(16.dp)),
    verticalArrangement = Arrangement.spacedBy(22.dp),
  ) {
    if (viewModel.searchQuery != null) item(key = "search") { SearchSummary(viewModel) }
    viewModel.shelves.forEach { theme ->
      val list = viewModel.archives(theme)
      // 아카이브가 있는 칸만 — 테마 칩을 골랐을 땐 비어 있어도 그 칸 하나는 보여요 (검색 중엔 결과 있는 칸만)
      if (list.isNotEmpty() || (viewModel.themeFilter != null && viewModel.searchQuery == null)) {
        item(key = theme.name) { Shelf(theme, list, onOpen) }
      }
    }
  }
}

/** 검색 중일 때 책장 맨 위 한 줄 */
@Composable
private fun SearchSummary(viewModel: ArchiveListViewModel) {
  val filter = viewModel.themeFilter
  val count = viewModel.visible.count { filter == null || it.theme == filter }
  val query = viewModel.searchQuery ?: return
  val error = viewModel.searchError
  Column(
    Modifier.padding(horizontal = 4.dp, vertical = 6.dp).semantics(mergeDescendants = true) {},
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    val title = EGFont.body(14.sp, FontWeight.Bold)
    when {
      viewModel.isSearching && viewModel.searchResults.isEmpty() -> Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CircularProgressIndicator(Modifier.size(16.dp), color = EG.textSecondary, strokeWidth = 2.dp)
        Text("찾는 중…", style = title, color = EG.textTitle)
      }
      error != null -> Text(
        if (error.code == ApiErrorCode.INVALID_DATE_RANGE) "기간을 다시 확인해 주세요" else error.userMessage,
        style = title,
        color = EG.textTitle,
      )
      else -> {
        Text("‘${query.keyword}’ 아카이브 ${count}개", style = title, color = EG.textTitle)
        val note = when {
          query.periodLabel != null -> "이름과 ${query.periodLabel} 여행 기간으로 찾았어요. 기간은 사진의 촬영 날짜로 정해져요."
          count == 0 -> "이름 일부로 찾아요. \"2026.12\"처럼 쓰면 여행 기간으로도 찾아요."
          else -> null
        }
        note?.let { Text(it, style = EGFont.body(12.sp), color = EG.textSecondary) }
      }
    }
  }
}

/** 선반 한 칸 — 이름 꼬리표 · 물건들 · 나무 판자와 받침쇠 */
@Composable
private fun Shelf(theme: ArchiveTheme, archives: List<ArchiveSummary>, onOpen: (ArchiveSummary) -> Unit) {
  val isBook = theme == ArchiveTheme.BOOK
  Column {
    Row(
      Modifier
        .padding(start = 4.dp)
        .background(ShelfTag, RoundedCornerShape(6.dp))
        .border(2.dp, LedgeLine, RoundedCornerShape(6.dp))
        .padding(horizontal = 10.dp, vertical = 3.dp)
        .semantics(mergeDescendants = true) { heading() },
      verticalAlignment = Alignment.Bottom,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Text(theme.label, style = EGFont.display(15.sp), color = LedgeLine)
      if (archives.isNotEmpty()) Text("${archives.size}", style = EGFont.body(12.sp, FontWeight.Bold), color = LedgeLine)
    }
    LazyRow(
      Modifier.fillMaxWidth(),
      contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 14.dp, bottom = if (isBook) 0.dp else 6.dp),
      horizontalArrangement = Arrangement.spacedBy(if (isBook) 6.dp else 12.dp),
      verticalAlignment = Alignment.Bottom,
    ) {
      if (archives.isEmpty()) item(key = "empty") { EmptySlot(theme) }
      items(archives, key = { it.archiveId }) { archive ->
        Box(
          Modifier
            .clickable(role = Role.Button) { onOpen(archive) }
            .semantics(mergeDescendants = true) { contentDescription = ArchiveText.shelfLabel(archive) },
        ) {
          when (theme) {
            ArchiveTheme.BOOK -> BookSpineItem(archive)
            ArchiveTheme.POLAROID -> PolaroidItem(archive)
            ArchiveTheme.ALBUM -> AlbumItem(archive)
            ArchiveTheme.SCRAPBOOK -> ScrapbookItem(archive)
          }
        }
      }
    }
    // 나무 판자 + 아래 받침쇠 두 개
    Column(Modifier.clearAndSetSemantics {}) {
      Box(
        Modifier
          .fillMaxWidth()
          .height(12.dp)
          .clip(RoundedCornerShape(3.dp))
          .background(Plank)
          .border(2.dp, LedgeLine, RoundedCornerShape(3.dp)),
      ) {
        Box(Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp).fillMaxWidth().height(3.dp).background(PlankLight))
      }
      Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        repeat(2) {
          Box(Modifier.size(8.dp, 9.dp).background(LedgeLine, RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp)))
        }
      }
    }
  }
}

@Composable
private fun EmptySlot(theme: ArchiveTheme) {
  val isBook = theme == ArchiveTheme.BOOK
  Box(
    Modifier
      .padding(bottom = if (isBook) 10.dp else 0.dp)
      .size(200.dp, if (isBook) 110.dp else 96.dp)
      .drawBehind {
        drawRoundRect(
          EG.lineDashed,
          cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()),
          style = androidx.compose.ui.graphics.drawscope.Stroke(
            2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
          ),
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    Text("아직 ${theme.label}${theme.subjectParticle} 없어요", style = EGFont.body(13.sp, FontWeight.Bold), color = EG.textSecondary)
  }
}

// 책장 위 물건들

/** 책 — 표지와 짝인 책등에 제목을 세로로 */
@Composable
private fun BookSpineItem(archive: ArchiveSummary) {
  val cover = ArchiveCover.of(archive.designKey)
  val height = ArchiveText.wobble(archive, listOf(132, 118, 126, 110, 122))
  Box(Modifier.alpha(if (archive.collaborationStatus == CollaborationStatus.CLOSED) 0.85f else 1f)) {
    Box(Modifier.size(46.dp, height.dp)) {
      PixelArt(cover.spine, Modifier.fillMaxSize(), ContentScale.FillBounds)
      VerticalTitle(archive.title, maxLines = (height - 46) / 13, cover.textColor, Modifier.padding(top = 14.dp, bottom = 30.dp).fillMaxSize())
    }
    if (archive.collaborationStatus == CollaborationStatus.OPEN) {
      CollabMark(CollaborationStatus.OPEN, Modifier.align(Alignment.TopEnd).offset(x = 9.dp, y = (-9).dp))
    }
  }
}

/** 한 글자씩 세로로 — 넘치면 마지막 칸을 '⋮'로 */
@Composable
private fun VerticalTitle(text: String, maxLines: Int, color: Color, modifier: Modifier) {
  val chars = text.replace(" ", "").map { it.toString() }
  val shown = if (chars.size > maxLines) chars.take(maxOf(maxLines - 1, 1)) + "⋮" else chars
  Column(modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
    shown.forEach {
      Text(
        it,
        style = EGFont.display(12.sp).copy(shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 2f))),
        color = color,
        modifier = Modifier.height(13.dp),
        textAlign = TextAlign.Center,
      )
    }
  }
}

/** 폴라로이드 — 고른 틀 안에 대표 사진, 아래 여백에 제목 */
@Composable
private fun PolaroidItem(archive: ArchiveSummary) {
  val frame = PolaroidFrame.of(archive.designKey)
  val width = 96.dp
  val height = width / PolaroidFrame.ASPECT
  Box(Modifier.padding(vertical = 4.dp).rotate(ArchiveText.wobble(archive, listOf(-3f, 2f, -1f, 3f)))) {
    Box(Modifier.size(width, height)) {
      ArchiveThumb(
        archive.coverImageUrl,
        Modifier
          .offset(width * PolaroidFrame.HOLE_X, height * PolaroidFrame.HOLE_Y)
          .size(width * PolaroidFrame.HOLE_W, height * PolaroidFrame.HOLE_H),
      )
      PixelArt(frame.image, Modifier.fillMaxSize(), ContentScale.FillBounds)
      Text(
        archive.title,
        style = EGFont.body(11.sp, FontWeight.Bold),
        color = EG.textTitle,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier.offset(x = 6.dp, y = height * (PolaroidFrame.HOLE_Y + PolaroidFrame.HOLE_H) + 2.dp).width(width - 12.dp),
      )
    }
    if (archive.collaborationStatus == CollaborationStatus.OPEN) {
      CollabMark(CollaborationStatus.OPEN, Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp))
    }
    if (archive.collaborationStatus == CollaborationStatus.CLOSED) {
      CollabMark(CollaborationStatus.CLOSED, Modifier.align(Alignment.BottomCenter).offset(y = 10.dp))
    }
  }
}

/** 앨범 — 앞표지 그림 + 제목 */
@Composable
private fun AlbumItem(archive: ArchiveSummary) {
  val cover = ArchiveCover.of(archive.designKey)
  Column(Modifier.width(104.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Box {
      // 아래 그림자
      Box(Modifier.offset(y = 3.dp).size(96.dp, 124.8.dp).background(CardInk.copy(alpha = 0.35f), RoundedCornerShape(4.dp)))
      PixelArt(cover.image, Modifier.size(96.dp, 124.8.dp), ContentScale.FillBounds)
      if (archive.collaborationStatus == CollaborationStatus.OPEN) {
        CollabMark(CollaborationStatus.OPEN, Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp))
      }
    }
    Text(archive.title, style = EGFont.body(12.sp, FontWeight.Bold), color = EG.textTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (archive.collaborationStatus == CollaborationStatus.CLOSED) CollabMark(CollaborationStatus.CLOSED)
  }
}

/** 스크랩북 — 코르크 카드에 기울어진 대표 사진, 고른 테이프, 제목 딱지 */
@Composable
private fun ScrapbookItem(archive: ArchiveSummary) {
  val tape = ScrapTape.of(archive.designKey)
  val shape = RoundedCornerShape(6.dp)
  Box {
    Box(
      Modifier
        .size(132.dp, 110.dp)
        .clip(shape)
        .background(Color(0xFFA89277))
        .archiveTiled(ArchiveBackdrop.CORK.image)
        .border(2.dp, CardInk, shape),
    ) {
      ArchiveThumb(
        archive.coverImageUrl,
        Modifier
          .offset(14.dp, 10.dp)
          .rotate(-6f)
          .size(64.dp, 54.dp)
          .border(3.dp, Color(0xFFFFFDF8))
          .background(Color(0xFFFFFDF8)),
        placeholder = Color(0xFFFFFDF8),
      )
      PixelArt(tape.image, Modifier.offset(27.dp, 5.dp).rotate(-12f).size(40.dp, 10.dp), ContentScale.FillBounds)
      Column(Modifier.align(Alignment.BottomStart).padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (archive.collaborationStatus == CollaborationStatus.CLOSED) CollabMark(CollaborationStatus.CLOSED)
        Text(
          archive.title,
          style = EGFont.body(12.sp, FontWeight.Bold),
          color = Label,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.background(LedgeLine, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
    }
    if (archive.collaborationStatus == CollaborationStatus.OPEN) {
      CollabMark(CollaborationStatus.OPEN, Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp))
    }
  }
}
