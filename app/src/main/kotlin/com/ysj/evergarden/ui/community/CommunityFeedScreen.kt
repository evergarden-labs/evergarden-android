package com.ysj.evergarden.ui.community

import com.ysj.evergarden.ui.tabs.tabBarInset
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.community.CommunityApi
import com.ysj.evergarden.community.PostSort
import com.ysj.evergarden.community.PostSummary
import com.ysj.evergarden.community.RelativeTime
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGCardStyle
import com.ysj.evergarden.designsystem.EGChip
import com.ysj.evergarden.designsystem.EGChipStyle
import com.ysj.evergarden.designsystem.EGEmptyStateTop
import com.ysj.evergarden.designsystem.EGEmptyStateView
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGMenu
import com.ysj.evergarden.designsystem.EGMenuItem
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGSearchField
import com.ysj.evergarden.designsystem.EGSheet
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egCard
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiJson
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.planner.RegionSummary
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.PostComposeKey
import com.ysj.evergarden.ui.PostDetailKey
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer

/**
 * 커뮤니티 피드 상태 (COMM-01 · COMM-02, iOS `CommunityFeedModel.swift`). 커서 방식이라 아래로 내리면 다음 묶음을 이어 붙여요.
 * - 정렬(인기 · 최신)이나 지역을 바꾸면 처음부터 다시 받아요. 늦게 온 예전 응답은 버려요
 * - 처음 불러오기 실패 → 화면 전체를 오류 화면으로, 이미 목록이 있으면 토스트로만
 * - 지역 칩: '전체' + 내가 골라 본 지역 (기기에 기억, 최근 것이 앞, 최대 6개)
 */
class CommunityFeedViewModel(private val prefs: SharedPreferences?) : ViewModel() {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
  }

  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  var posts by mutableStateOf<List<PostSummary>>(emptyList())
    private set
  var isRefreshing by mutableStateOf(false)
    private set
  var isLoadingMore by mutableStateOf(false)
    private set
  var sort by mutableStateOf(PostSort.POPULAR)
    private set
  /** null이면 전체 */
  var region by mutableStateOf<RegionSummary?>(null)
    private set
  var savedRegions by mutableStateOf(loadRegions())
    private set

  private val _messages = Channel<String>(Channel.BUFFERED)
  val messages = _messages.receiveAsFlow()

  private var cursor: String? = null
  private var hasNext = true
  /** 정렬 · 지역이 바뀔 때마다 올라가요. 응답이 왔을 때 다르면 버려요 */
  private var generation = 0

  init {
    viewModelScope.launch { reload() }
    viewModelScope.launch {
      CommunityEvents.events.collect { event ->
        when (event) {
          is CommunityEvents.Event.Updated -> apply(event.post)
          is CommunityEvents.Event.Deleted -> {
            posts = posts.filterNot { it.postId == event.postId }
            if (event.byMe) _messages.send("게시물을 삭제했어요")
          }
          is CommunityEvents.Event.Posted -> prepend(event.post)
        }
      }
    }
  }

  /** 처음 · 당겨서 새로고침 · 다시 시도 · 정렬/지역 바꿈 */
  suspend fun reload(pulled: Boolean = false) {
    val current = ++generation
    if (posts.isEmpty()) phase = Phase.Loading
    if (pulled) isRefreshing = true
    try {
      val first = Api.client.cursorPage(request(null))
      if (current != generation) return
      posts = first.items
      cursor = first.meta.nextCursor
      hasNext = first.meta.hasNext && first.meta.nextCursor != null
      phase = Phase.Loaded
    } catch (e: ApiError) {
      if (current != generation) return
      if (posts.isEmpty()) phase = Phase.Failed(e) else _messages.send(e.userMessage)
    } finally {
      if (pulled) isRefreshing = false
    }
  }

  fun refresh() { viewModelScope.launch { reload(pulled = true) } }
  fun retry() { viewModelScope.launch { reload() } }

  /** 목록 끝에 닿으면 다음 묶음 */
  fun loadMoreIfNeeded(post: PostSummary) {
    if (!hasNext || isLoadingMore || phase != Phase.Loaded || post.postId != posts.lastOrNull()?.postId) return
    val current = generation
    isLoadingMore = true
    viewModelScope.launch {
      try {
        val next = Api.client.cursorPage(request(cursor))
        if (current != generation) return@launch
        // 그사이 순서가 바뀌어 겹친 글은 빼고 붙여요 (인기순은 좋아요가 늘면 자리가 바뀌어요)
        val known = posts.map { it.postId }.toSet()
        posts = posts + next.items.filterNot { it.postId in known }
        cursor = next.meta.nextCursor
        hasNext = next.meta.hasNext && next.meta.nextCursor != null
      } catch (e: ApiError) {
        if (current == generation) _messages.send(e.userMessage)
      } finally {
        isLoadingMore = false
      }
    }
  }

  private fun request(cursor: String?) = region?.let { CommunityApi.regionPosts(it.code, sort, cursor) }
    ?: CommunityApi.posts(sort, cursor)

  // 상세에서 바뀐 것

  private fun apply(post: PostSummary) {
    val index = posts.indexOfFirst { it.postId == post.postId }
    if (index < 0 || posts[index] == post) return
    posts = posts.toMutableList().also { it[index] = post }
  }

  /** 방금 올린 글을 맨 위에 (보고 있는 지역과 상관없는 글이면 붙이지 않아요) */
  private fun prepend(post: PostSummary) {
    if (posts.any { it.postId == post.postId }) return
    val region = region
    // 시/도를 보고 있으면 그 아래 시군구 글도 나와요 (시군구 코드는 시/도 코드로 시작)
    if (region != null && post.regions.none { it.code.startsWith(region.code) }) return
    posts = listOf(post) + posts
    if (phase != Phase.Loaded) phase = Phase.Loaded
  }

  // 정렬 · 지역

  fun select(sort: PostSort) {
    if (sort == this.sort) return
    this.sort = sort
    restart()
  }

  /** null이면 전체 */
  fun select(region: RegionSummary?) {
    if (region?.code == this.region?.code) return
    this.region = region
    if (region != null && savedRegions.none { it.code == region.code }) {
      savedRegions = (listOf(region) + savedRegions).take(MAX_SAVED_REGIONS)
      saveRegions()
    }
    restart()
  }

  /** 지역 칩에서 빼기. 보고 있던 지역이면 전체로 */
  fun forget(target: RegionSummary) {
    savedRegions = savedRegions.filterNot { it.code == target.code }
    saveRegions()
    if (region?.code == target.code) {
      region = null
      restart()
    }
  }

  /** 다른 조건의 목록이 잠깐이라도 섞여 보이지 않게 비우고 처음부터 */
  private fun restart() {
    posts = emptyList()
    cursor = null
    hasNext = true
    viewModelScope.launch { reload() }
  }

  private fun saveRegions() {
    prefs?.edit()?.putString(REGIONS_KEY, ApiJson.encodeToString(regionList, savedRegions))?.apply()
  }

  private fun loadRegions(): List<RegionSummary> =
    prefs?.getString(REGIONS_KEY, null)?.let { runCatching { ApiJson.decodeFromString(regionList, it) }.getOrNull() }.orEmpty()

  companion object {
    const val MAX_SAVED_REGIONS = 6
    private const val REGIONS_KEY = "community.savedRegions"
    private val regionList = ListSerializer(RegionSummary.serializer())
  }
}

/** 커뮤니티 탭 — 피드 (디자인 캔버스 'CommunityFeed') */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityFeedScreen() {
  val context = LocalContext.current
  val viewModel = viewModel {
    CommunityFeedViewModel(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
  }
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()
  var showRegionPicker by rememberSaveable { mutableStateOf(false) }
  // 시군구 이름 앞에 시/도를 붙이려고 (실패해도 이름만 보여요). 받으면 다시 그려요
  val catalogItems by RegionCatalog.shared.items.collectAsState()

  LaunchedEffect(viewModel) { viewModel.messages.collect { toast.show(it) } }
  LaunchedEffect(Unit) { RegionCatalog.shared.loadIfNeeded() }

  Box(Modifier.fillMaxSize().egPixelBackground(EGPattern.COMMUNITY)) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
      FeedHeader(viewModel, onCompose = { backStack.add(PostComposeKey()) }, onPickRegion = { showRegionPicker = true })

      when (val phase = viewModel.phase) {
        CommunityFeedViewModel.Phase.Loading -> EGLoadingView()
        is CommunityFeedViewModel.Phase.Failed -> EGErrorStateView(phase.error, retry = viewModel::retry)
        CommunityFeedViewModel.Phase.Loaded -> PullToRefreshBox(
          isRefreshing = viewModel.isRefreshing,
          onRefresh = viewModel::refresh,
          modifier = Modifier.fillMaxSize(),
        ) {
          if (viewModel.posts.isEmpty()) {
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = tabBarInset(16.dp))) {
              EGEmptyStateView(emptyTitle(viewModel), emptyMessage(viewModel), Modifier.padding(top = EGEmptyStateTop))
            }
          } else {
            LazyColumn(
              // 아래는 하단 탭 바 높이만큼 비워요
              contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = tabBarInset(16.dp)),
              verticalArrangement = Arrangement.spacedBy(14.dp),
              modifier = Modifier.fillMaxSize(),
            ) {
              items(viewModel.posts, key = { it.postId }) { post ->
                LaunchedEffect(post.postId) { viewModel.loadMoreIfNeeded(post) }
                // 지역 목록이 오면 "제주 제주시"처럼 다시 그려져요
                val regions = remember(post.regions, catalogItems) { regionText(post.regions) }
                PostCard(post, regions) {
                  backStack.add(PostDetailKey(post))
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
        }
      }
    }
    EGToastHost(toast)
  }

  if (showRegionPicker) {
    EGSheet("지역 고르기", onDismiss = { showRegionPicker = false }) {
      FeedRegionPicker { region ->
        showRegionPicker = false
        viewModel.select(region)
      }
    }
  }
}

private const val PREFS_NAME = "evergarden"

private fun emptyTitle(viewModel: CommunityFeedViewModel): String {
  viewModel.region?.let { return "${RegionCatalog.shared.displayName(it)} 이야기가 아직 없어요" }
  return if (viewModel.sort == PostSort.POPULAR) "최근 30일 인기 글이 없어요" else "아직 올라온 글이 없어요"
}

private fun emptyMessage(viewModel: CommunityFeedViewModel): String {
  if (viewModel.region != null) return "다른 지역을 골라 보거나 전체 피드를 둘러보세요."
  return if (viewModel.sort == PostSort.POPULAR) "최신 탭에서 지난 글을 볼 수 있어요." else "첫 여행 이야기를 기다리고 있어요."
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeedHeader(viewModel: CommunityFeedViewModel, onCompose: () -> Unit, onPickRegion: () -> Unit) {
  Column(
    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Image(
        bitmap = ImageBitmap.imageResource(R.drawable.pixel_icon_community),
        contentDescription = null,
        filterQuality = FilterQuality.None,
        modifier = Modifier.height(28.dp),
      )
      Text(
        "커뮤니티",
        style = EGType.screenTitle,
        color = EG.textBody,
        modifier = Modifier.padding(start = 8.dp).weight(1f).semantics { heading() },
      )
      ComposeButton(onCompose)
    }

    SegmentTabs(PostSort.entries, viewModel.sort, { it.label }, EGFont.display(16.sp), viewModel::select)

    Row(
      Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      EGChip("전체", style = if (viewModel.region == null) EGChipStyle.FILTER_ON else EGChipStyle.FILTER_OFF) {
        viewModel.select(null)
      }
      viewModel.savedRegions.forEach { region ->
        var menu by remember { mutableStateOf(false) }
        Box {
          // 길게 누르면 '칩에서 빼기'
          EGChip(
            RegionCatalog.shared.displayName(region),
            Modifier.clip(CircleShape).combinedClickable(
              role = Role.Button,
              onLongClick = { menu = true },
              onClick = { viewModel.select(region) },
            ),
            style = if (viewModel.region?.code == region.code) EGChipStyle.FILTER_ON else EGChipStyle.FILTER_OFF,
          )
          EGMenu(menu, { menu = false }, listOf(EGMenuItem("칩에서 빼기") { viewModel.forget(region) }))
        }
      }
      EGChip("+ 지역", Modifier.semantics { contentDescription = "지역 고르기" }, style = EGChipStyle.SUGGESTION, onClick = onPickRegion)
    }
  }
}

/** 오른쪽 위 노란 연필 — 게시물 쓰기 */
@Composable
private fun ComposeButton(onClick: () -> Unit) {
  Box(
    Modifier
      .size(44.dp, 47.dp)
      .semantics(mergeDescendants = true) { contentDescription = "게시물 쓰기" },
  ) {
    Box(Modifier.size(44.dp).offset(y = 3.dp).background(EG.outline, CircleShape))
    Box(
      Modifier
        .size(44.dp)
        .clip(CircleShape)
        .background(EG.buttonPrimary)
        .border(2.dp, EG.outline, CircleShape)
        .combinedClickable(role = Role.Button, onClick = onClick),
      contentAlignment = Alignment.Center,
    ) {
      EGIcon(R.drawable.ic_pencil, tint = EG.textTitle, size = 20.dp)
    }
  }
}

/** 게시물 카드 — 글쓴이 · 지역 · 시간 → 대표 사진 → 한마디 → 좋아요 · 댓글 수 */
@Composable
fun PostCard(post: PostSummary, regionText: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
  val meta = listOfNotNull(regionText, RelativeTime.format(post.createdAt)).joinToString(" · ")
  val shape = RoundedCornerShape(22.dp)
  Column(
    modifier
      .fillMaxWidth()
      .clip(shape)
      .background(EG.surface)
      .border(2.dp, EG.outline, shape)
      .combinedClickable(role = Role.Button, onClick = onClick)
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    AuthorLine(post.author.profileImageUrl, post.author.nickname, meta, 36.dp, EGFont.body(14.sp, FontWeight.Bold))
    post.thumbnailUrl?.let { RemotePhoto(it, Modifier.fillMaxWidth().height(170.dp)) }
    Text(post.content, style = EGFont.body(14.sp).copy(lineHeight = 21.sp), color = EG.textBody, maxLines = 4)
    Row(
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.semantics(mergeDescendants = true) {
          contentDescription = if (post.likedByMe) "좋아요 ${post.likeCount}개, 내가 좋아함" else "좋아요 ${post.likeCount}개"
        },
      ) {
        EGIcon(if (post.likedByMe) R.drawable.ic_heart_fill else R.drawable.ic_heart, tint = EG.buttonDanger, size = 16.dp)
        Text("좋아요 ${post.likeCount}", style = EGFont.body(13.sp), color = EG.textSecondary)
      }
      Text("댓글 ${post.commentCount}", style = EGFont.body(13.sp), color = EG.textSecondary)
    }
  }
}

/** 검색칸이 비어 있으면 시/도를, 치면 시/도 · 시군구 검색 결과를 보여 줘요. 누르면 바로 골라요 */
@Composable
private fun FeedRegionPicker(onPick: (RegionSummary) -> Unit) {
  val catalog = RegionCatalog.shared
  var query by rememberSaveable { mutableStateOf("") }
  val phase by catalog.phase.collectAsState()
  val items by catalog.items.collectAsState()
  val scope = rememberCoroutineScope()
  LaunchedEffect(Unit) { catalog.loadIfNeeded() }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    EGSearchField(query, { query = it }, placeholder = "시·도나 시·군·구로 찾기")
    Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
      when (phase) {
        RegionCatalog.Phase.IDLE, RegionCatalog.Phase.LOADING ->
          CircularProgressIndicator(color = EG.textSecondary, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
        RegionCatalog.Phase.FAILED -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("지역 목록을 불러오지 못했어요.", style = EGType.caption, color = EG.textSecondary)
          EGButton("다시 시도", { scope.launch { catalog.loadIfNeeded() } }, role = EGButtonRole.SECONDARY, size = EGButtonSize.SMALL)
        }
        RegionCatalog.Phase.LOADED -> {
          val word = query.trim()
          val found = remember(word, items) {
            if (word.isEmpty()) items.filter { it.level == RegionSummary.Level.SIDO } else catalog.search(word)
          }
          if (found.isEmpty()) {
            val shown = if (word.length > 12) word.take(12) + "…" else word
            Text("'$shown'에 맞는 지역이 없어요.", style = EGType.caption, color = EG.textSecondary, textAlign = TextAlign.Center)
          } else {
            Column(
              Modifier.fillMaxSize().egCard(EGCardStyle.STANDARD, padding = 0.dp, radius = 16.dp).verticalScroll(rememberScrollState()),
            ) {
              found.forEachIndexed { index, item ->
                Row(
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .combinedClickable(role = Role.Button) { onPick(item.summary) }
                    .padding(horizontal = 14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(catalog.displayName(item.summary), style = EGFont.body(15.sp, FontWeight.Medium), color = EG.textBody, modifier = Modifier.weight(1f))
                  Text(
                    if (item.level == RegionSummary.Level.SIDO) "시·도" else "시·군·구",
                    style = EGType.captionSmall,
                    color = EG.textSecondary,
                  )
                }
                if (index != found.lastIndex) HorizontalDivider(color = EG.lineSoft)
              }
            }
          }
        }
      }
    }
  }
}
