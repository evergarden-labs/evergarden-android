package com.ysj.evergarden.ui.my

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.community.CommunityApi
import com.ysj.evergarden.community.PostDetail
import com.ysj.evergarden.community.PostSummary
import com.ysj.evergarden.community.RelativeTime
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGConfirmDialog
import com.ysj.evergarden.designsystem.EGEmptyStateView
import com.ysj.evergarden.designsystem.EGEmptyStateTop
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGMenu
import com.ysj.evergarden.designsystem.EGMenuItem
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.network.PageMeta
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.MainTabs
import com.ysj.evergarden.ui.PostComposeKey
import com.ysj.evergarden.ui.PostDetailKey
import com.ysj.evergarden.ui.PostEditKey
import com.ysj.evergarden.ui.community.CommunityEvents
import com.ysj.evergarden.ui.community.ProfileImage
import com.ysj.evergarden.ui.community.RemotePhoto
import com.ysj.evergarden.ui.community.regionText
import com.ysj.evergarden.ui.tabs.GardenTab
import com.ysj.evergarden.ui.tabs.TabRequests
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * 마이페이지의 '내 게시물'(COMM-09) · '좋아요한 게시물'(COMM-08) 목록 (iOS `MyPostListModel`)
 * - 번호 방식으로 받고, 끝에 닿으면 다음 쪽을 더 받아요
 * - 내 게시물: 메뉴에서 고치기(상세를 받아 온 글 전체로) · 지우기
 * - 좋아요한 게시물: 하트를 다시 누르면 바로 빠지고, 토스트에서 되돌릴 수 있어요
 * - 상세에서 좋아요 · 수정 · 삭제가 생기면 [CommunityEvents]로 듣고 바꿔요
 */
class MyPostListViewModel(val kind: Kind) : ViewModel() {
  enum class Kind { MINE, LIKED }

  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
  }

  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  var posts by mutableStateOf<List<PostSummary>>(emptyList())
    private set
  /** 전체 개수 (머리 배지) */
  var total by mutableStateOf(0)
    private set
  var hasNext by mutableStateOf(false)
    private set
  var isLoadingMore by mutableStateOf(false)
    private set
  var isRefreshing by mutableStateOf(false)
    private set
  private var page = 1
  /** 수정 화면으로 보낸 글 — 돌아오면 고친 결과를 받아요 */
  private var editingId: Long? = null

  private val _messages = Channel<String>(Channel.BUFFERED)
  val messages = _messages.receiveAsFlow()

  init {
    viewModelScope.launch { load() }
    viewModelScope.launch {
      CommunityEvents.events.collect { event ->
        when (event) {
          is CommunityEvents.Event.Updated -> replace(event.post)
          is CommunityEvents.Event.Deleted -> remove(event.postId)
          is CommunityEvents.Event.Posted -> prepend(event.post)
        }
      }
    }
  }

  private fun request(page: Int) = when (kind) {
    Kind.MINE -> CommunityApi.myPosts(page)
    Kind.LIKED -> CommunityApi.myLikedPosts(page)
  }

  private suspend fun load() {
    if (posts.isEmpty()) phase = Phase.Loading
    try {
      val first = Api.client.page(request(1))
      posts = first.items
      apply(first.meta)
      phase = Phase.Loaded
    } catch (error: ApiError) {
      if (posts.isEmpty()) phase = Phase.Failed(error) else _messages.send(error.userMessage)
    }
  }

  fun retry() { viewModelScope.launch { load() } }

  fun refresh() {
    viewModelScope.launch {
      isRefreshing = true
      load()
      isRefreshing = false
    }
  }

  fun loadMore() {
    if (!hasNext || isLoadingMore || phase != Phase.Loaded) return
    isLoadingMore = true
    viewModelScope.launch {
      try {
        val next = Api.client.page(request(page + 1))
        val known = posts.map { it.postId }.toSet()
        posts = posts + next.items.filterNot { it.postId in known }
        apply(next.meta)
      } catch (_: ApiError) {
        // 다시 내려오면 또 받아요
      } finally {
        isLoadingMore = false
      }
    }
  }

  private fun apply(meta: PageMeta) {
    page = meta.page
    hasNext = meta.hasNext
    total = meta.totalElements
  }

  /** 상세에서 좋아요 · 수정이 생겼어요. 좋아요 목록에서 좋아요를 풀었으면 빼요 */
  private fun replace(post: PostSummary) {
    if (kind == Kind.LIKED && !post.likedByMe) {
      remove(post.postId)
      return
    }
    posts = posts.map { if (it.postId == post.postId) post else it }
  }

  private fun remove(postId: Long) {
    if (posts.none { it.postId == postId }) return
    posts = posts.filterNot { it.postId == postId }
    total = maxOf(0, total - 1)
  }

  /** 새로 올린 글을 맨 위에 */
  private fun prepend(post: PostSummary) {
    if (kind != Kind.MINE || posts.any { it.postId == post.postId }) return
    posts = listOf(post) + posts
    total += 1
  }

  // 내 게시물: 고치기 · 지우기

  /** 고치기 전에 글 전체를 받아요 (목록 본문은 잘려 올 수 있어요) */
  suspend fun detailForEdit(postId: Long): PostDetail? = try {
    Api.client.data(CommunityApi.post(postId)).also { editingId = postId }
  } catch (error: ApiError) {
    if (error.code == ApiErrorCode.POST_NOT_FOUND) {
      remove(postId)
      _messages.send("이미 지워진 게시물이에요")
    } else {
      _messages.send(error.userMessage)
    }
    null
  }

  /** 수정 화면에서 돌아왔을 때 */
  suspend fun onResume() {
    val id = editingId ?: return
    editingId = null
    CommunityEvents.takeEdited(id)?.let {
      replace(it.summary)
      CommunityEvents.updated(it.summary)
      _messages.send("게시물을 고쳤어요")
    }
  }

  /** 성공하면 true */
  suspend fun delete(postId: Long): Boolean {
    try {
      Api.client.execute(CommunityApi.deletePost(postId))
    } catch (error: ApiError) {
      if (error.code != ApiErrorCode.POST_NOT_FOUND) {
        _messages.send(error.userMessage)
        return false
      }
    }
    remove(postId)
    CommunityEvents.deleted(postId, byMe = true)
    return true
  }

  // 좋아요한 게시물: 취소 · 되돌리기

  /** 바로 빼고 서버에 알려요. 실패하면 제자리에 돌려놔요. 되돌리기용으로 원래 자리를 돌려줘요 */
  suspend fun unlike(post: PostSummary): Int? {
    val index = posts.indexOfFirst { it.postId == post.postId }
    if (index < 0) return null
    posts = posts.filterNot { it.postId == post.postId }
    total = maxOf(0, total - 1)
    try {
      val result = Api.client.data(CommunityApi.unlikePost(post.postId))
      CommunityEvents.updated(post.copy(likeCount = result.likeCount, likedByMe = false))
    } catch (error: CancellationException) {
      restore(post, index)
      throw error
    } catch (error: ApiError) {
      when (error.code) {
        ApiErrorCode.NOT_LIKED -> Unit // 이미 풀려 있었어요
        ApiErrorCode.POST_NOT_FOUND -> _messages.send("이미 지워진 게시물이에요")
        else -> {
          restore(post, index)
          _messages.send(error.userMessage)
          return null
        }
      }
    }
    return index
  }

  /** 토스트의 '되돌리기' */
  fun relike(post: PostSummary, index: Int) {
    restore(post, index)
    viewModelScope.launch {
      try {
        val result = Api.client.data(CommunityApi.likePost(post.postId))
        val updated = post.copy(likeCount = result.likeCount, likedByMe = true)
        posts = posts.map { if (it.postId == post.postId) updated else it }
        CommunityEvents.updated(updated)
      } catch (error: ApiError) {
        if (error.code == ApiErrorCode.ALREADY_LIKED) return@launch
        remove(post.postId)
        _messages.send(if (error.code == ApiErrorCode.POST_NOT_FOUND) "이미 지워진 게시물이에요" else error.userMessage)
      }
    }
  }

  private fun restore(post: PostSummary, index: Int) {
    if (posts.any { it.postId == post.postId }) return
    posts = posts.toMutableList().apply { add(minOf(index, size), post) }
    total += 1
  }
}

private val TotalLine = Color(0xFFE2D3C1)
private val RegionColor = Color(0xFF8C7360)
private val LikedTint = Color(0xFFFBE1DD)
private val LikedText = Color(0xFFA8443B)
private val EmptyThumb = Color(0xFFF1E8DB)
private val EmptyThumbIcon = Color(0xFFB9A894)

/**
 * 마이페이지 → 내 게시물 (COMM-09) — 디자인 캔버스 'MyPosts' (iOS `MyPostsView.swift`)
 * 위: 뒤로 · '내 게시물' · 개수 배지 · 글쓰기(연필) → 받은 좋아요 · 받은 댓글 합계
 * 목록: 지역 · 시간 → 사진 → 한마디 두 줄 → 좋아요 · 댓글, 오른쪽 위 ··· (수정 · 삭제)
 * 누르면 게시물 상세. 비었으면 '첫 게시물 올리기'
 * 디자인의 공유 종류 배지(코스 · 아카이브) · '수정됨'은 목록 응답에 없어서 빼요
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyPostsScreen() {
  val viewModel = viewModel(key = "my-posts") { MyPostListViewModel(MyPostListViewModel.Kind.MINE) }
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val toast = rememberEGToastState()
  var deleteTarget by remember { mutableStateOf<PostSummary?>(null) }

  LaunchedEffect(viewModel) {
    viewModel.onResume()
    viewModel.messages.collect { toast.show(it) }
  }
  LaunchedEffect(Unit) { RegionCatalog.shared.loadIfNeeded() }

  Box(
    Modifier
      .fillMaxSize()
      .egPixelBackground(EGPattern.MY)
      .windowInsetsPadding(WindowInsets.statusBars),
  ) {
    Column(Modifier.fillMaxSize()) {
      ScreenHeader(
        "내 게시물",
        onBack = { backStack.removeLastOrNull() },
        badge = {
          if (viewModel.phase == MyPostListViewModel.Phase.Loaded) CountBadge("${viewModel.total}", EG.greenText, EG.greenTint)
        },
      ) {
        EGIconButton(R.drawable.ic_pencil, "게시물 작성", { backStack.add(PostComposeKey()) })
      }
      when (val phase = viewModel.phase) {
        MyPostListViewModel.Phase.Loading -> EGLoadingView(Modifier.fillMaxSize())
        is MyPostListViewModel.Phase.Failed ->
          EGErrorStateView(phase.error, Modifier.fillMaxSize(), retry = viewModel::retry, back = { backStack.removeLastOrNull() })
        MyPostListViewModel.Phase.Loaded -> PullToRefreshBox(viewModel.isRefreshing, viewModel::refresh, Modifier.fillMaxSize()) {
          if (viewModel.posts.isEmpty()) {
            // 아카이브 · 플래너와 같은 자리(헤더 아래 EGEmptyStateTop), 스크롤이 있어야 당겨 새로고침이 돼요
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
              EGEmptyStateView("아직 올린 게시물이 없어요", "다녀온 코스나 꾸민 아카이브를\n다른 여행자들과 나눠보세요.", Modifier.padding(top = EGEmptyStateTop)) {
                EGButton("첫 게시물 올리기", { backStack.add(PostComposeKey()) })
              }
            }
          } else {
            LazyColumn(
              Modifier.fillMaxSize(),
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 40.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              item(key = "totals") { Totals(viewModel.posts, viewModel.hasNext) }
              itemsIndexed(viewModel.posts, key = { _, post -> post.postId }) { index, post ->
                if (index == viewModel.posts.lastIndex) LaunchedEffect(post.postId) { viewModel.loadMore() }
                MyPostCard(
                  post,
                  onOpen = { backStack.add(PostDetailKey(post)) },
                  onEdit = {
                    scope.launch {
                      viewModel.detailForEdit(post.postId)?.let { backStack.add(PostEditKey(it.postId, it.content)) }
                    }
                  },
                  onDelete = { deleteTarget = post },
                )
              }
              if (viewModel.isLoadingMore) item(key = "more") { MoreSpinner() }
            }
          }
        }
      }
    }
    EGToastHost(toast, bottomInset = 24.dp)
  }

  deleteTarget?.let { target ->
    EGConfirmDialog(
      title = "게시물을 삭제할까요?",
      message = "커뮤니티에서 사라지고 되돌릴 수 없어요.\n공유했던 코스와 아카이브 원본은 그대로 남아요.",
      confirmTitle = "삭제",
      onConfirm = {
        deleteTarget = null
        scope.launch { if (viewModel.delete(target.postId)) toast.show("게시물을 삭제했어요") }
      },
      onDismiss = { deleteTarget = null },
    )
  }
}

/**
 * 마이페이지 → 좋아요한 게시물 (COMM-08 · COMM-19) — 디자인 캔버스 'LikedPosts' (iOS `LikedPostsView.swift`)
 * 위: 뒤로 · '좋아요한 게시물' · ♥ 개수 → '최근에 좋아요한 순서예요…'
 * 목록: 왼쪽 사진(없으면 빈 지도) · 글쓴이 · 지역 · 한마디 두 줄 · 좋아요 · 댓글, 오른쪽 위 하트
 * 하트를 누르면 바로 빠지고 '좋아요를 취소했어요 · 되돌리기' 토스트
 * 누르면 게시물 상세. 비었으면 '커뮤니티 둘러보기'(커뮤니티 탭으로)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LikedPostsScreen() {
  val viewModel = viewModel(key = "liked-posts") { MyPostListViewModel(MyPostListViewModel.Kind.LIKED) }
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val toast = rememberEGToastState()

  LaunchedEffect(viewModel) { viewModel.messages.collect { toast.show(it) } }
  LaunchedEffect(Unit) { RegionCatalog.shared.loadIfNeeded() }

  fun unlike(post: PostSummary) {
    scope.launch {
      val index = viewModel.unlike(post) ?: return@launch
      toast.show("좋아요를 취소했어요", actionTitle = "되돌리기") { viewModel.relike(post, index) }
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .egPixelBackground(EGPattern.MY)
      .windowInsetsPadding(WindowInsets.statusBars),
  ) {
    Column(Modifier.fillMaxSize()) {
      ScreenHeader("좋아요한 게시물", onBack = { backStack.removeLastOrNull() }, badge = {
        if (viewModel.phase == MyPostListViewModel.Phase.Loaded) {
          Row(
            Modifier
              .background(LikedTint, CircleShape)
              .padding(horizontal = 10.dp, vertical = 3.dp)
              .clearAndSetSemantics { contentDescription = "${viewModel.total}개" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            EGIcon(R.drawable.ic_heart_fill, tint = EG.buttonDanger, size = 13.dp)
            Text("${viewModel.total}", style = EGFont.body(13.sp, FontWeight.Bold), color = LikedText)
          }
        }
      })
      when (val phase = viewModel.phase) {
        MyPostListViewModel.Phase.Loading -> EGLoadingView(Modifier.fillMaxSize())
        is MyPostListViewModel.Phase.Failed ->
          EGErrorStateView(phase.error, Modifier.fillMaxSize(), retry = viewModel::retry, back = { backStack.removeLastOrNull() })
        MyPostListViewModel.Phase.Loaded -> PullToRefreshBox(viewModel.isRefreshing, viewModel::refresh, Modifier.fillMaxSize()) {
          if (viewModel.posts.isEmpty()) {
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
              EGEmptyStateView("아직 좋아요한 게시물이 없어요", "마음에 드는 여행 기록에 하트를 눌러보세요.", Modifier.padding(top = EGEmptyStateTop)) {
                EGButton("커뮤니티 둘러보기", {
                  TabRequests.select(GardenTab.COMMUNITY)
                  // 탭 화면까지 닫아요
                  while (backStack.size > 1 && backStack.last() != MainTabs) backStack.removeLastOrNull()
                })
              }
            }
          } else {
            LazyColumn(
              Modifier.fillMaxSize(),
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              item(key = "hint") {
                Text(
                  "최근에 좋아요한 순서예요. 하트를 다시 누르면 목록에서 빠져요.",
                  style = EGFont.body(13.sp),
                  color = EG.textSecondary,
                  modifier = Modifier.padding(horizontal = 6.dp).padding(bottom = 2.dp),
                )
              }
              itemsIndexed(viewModel.posts, key = { _, post -> post.postId }) { index, post ->
                if (index == viewModel.posts.lastIndex) LaunchedEffect(post.postId) { viewModel.loadMore() }
                LikedRow(post, onOpen = { backStack.add(PostDetailKey(post)) }, onUnlike = { unlike(post) })
              }
              if (viewModel.isLoadingMore) item(key = "more") { MoreSpinner() }
            }
          }
        }
      }
    }
    EGToastHost(toast, bottomInset = 24.dp)
  }
}

// 부품

@Composable
private fun CountBadge(text: String, color: Color, fill: Color) {
  Text(
    text,
    style = EGFont.body(13.sp, FontWeight.Bold),
    color = color,
    modifier = Modifier
      .background(fill, CircleShape)
      .padding(horizontal = 10.dp, vertical = 3.dp)
      .clearAndSetSemantics { contentDescription = "${text}개" },
  )
}

@Composable
private fun MoreSpinner() {
  Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
    CircularProgressIndicator(Modifier.size(22.dp), color = EG.textSecondary, strokeWidth = 2.dp)
  }
}

/** 받은 좋아요 · 받은 댓글 — 받아 온 글만 더해요. 더 있으면 '+' */
@Composable
private fun Totals(posts: List<PostSummary>, hasNext: Boolean) {
  val more = if (hasNext) "+" else ""
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    TotalCard("${posts.sumOf { it.likeCount }}$more", "받은 좋아요", R.drawable.ic_heart_fill, EG.buttonDanger, Modifier.weight(1f))
    TotalCard("${posts.sumOf { it.commentCount }}$more", "받은 댓글", R.drawable.ic_reply, EG.green, Modifier.weight(1f))
  }
}

@Composable
private fun TotalCard(value: String, label: String, icon: Int, tint: Color, modifier: Modifier = Modifier) {
  val shape = RoundedCornerShape(16.dp)
  Row(
    modifier
      .background(EG.surface, shape)
      .border(2.dp, TotalLine, shape)
      .padding(horizontal = 14.dp, vertical = 10.dp)
      .clearAndSetSemantics { contentDescription = "$label $value" },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    EGIcon(icon, tint = tint, size = 20.dp)
    Column {
      Text(value, style = EGFont.display(20.sp), color = EG.textBody)
      Text(label, style = EGFont.body(11.sp), color = EG.textSecondary)
    }
  }
}

@Composable
private fun MyPostCard(post: PostSummary, onOpen: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
  val shape = RoundedCornerShape(20.dp)
  var menuOpen by remember { mutableStateOf(false) }
  val region = regionText(post.regions)
  Box {
    Column(
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(EG.surface)
        .border(2.dp, EG.outline, shape)
        .clickable(role = Role.Button, onClick = onOpen)
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        listOfNotNull(region, RelativeTime.format(post.createdAt)).joinToString(" · "),
        style = EGFont.body(12.sp),
        color = EG.textSecondary,
        maxLines = 1,
        modifier = Modifier.padding(end = 44.dp),
      )
      post.thumbnailUrl?.let { RemotePhoto(it, Modifier.fillMaxWidth().height(130.dp)) }
      Text(post.content, style = EGFont.body(14.sp).copy(lineHeight = 20.sp), color = EG.textBody, maxLines = 2)
      Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
          EGIcon(R.drawable.ic_heart_fill, tint = EG.buttonDanger, size = 14.dp)
          Text("좋아요 ${post.likeCount}", style = EGFont.body(13.sp), color = EG.textSecondary)
        }
        Text("댓글 ${post.commentCount}", style = EGFont.body(13.sp), color = EG.textSecondary)
      }
    }
    Box(Modifier.align(Alignment.TopEnd).padding(end = 4.dp)) {
      Box(
        Modifier
          .size(44.dp)
          .clip(CircleShape)
          .clickable(role = Role.Button, onClickLabel = "${region ?: ""} 게시물 메뉴") { menuOpen = true }
          .semantics { contentDescription = "${region ?: ""} 게시물 메뉴" },
        contentAlignment = Alignment.Center,
      ) {
        EGIcon(R.drawable.ic_more, tint = EG.textBody, size = 20.dp)
      }
      EGMenu(
        menuOpen,
        { menuOpen = false },
        listOf(
          EGMenuItem("게시물 수정") { onEdit() },
          EGMenuItem("게시물 삭제", destructive = true) { onDelete() },
        ),
      )
    }
  }
}

@Composable
private fun LikedRow(post: PostSummary, onOpen: () -> Unit, onUnlike: () -> Unit) {
  val shape = RoundedCornerShape(20.dp)
  val region = regionText(post.regions)
  Box {
    Row(
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(EG.surface)
        .border(2.dp, EG.outline, shape)
        .clickable(role = Role.Button, onClick = onOpen)
        .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 56.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Thumbnail(post.thumbnailUrl)
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ProfileImage(post.author.profileImageUrl, 24.dp, lineWidth = 1.5.dp)
          Text(post.author.nickname, style = EGFont.body(13.sp, FontWeight.Bold), color = EG.textBody, maxLines = 1)
          if (region != null) Text(region, style = EGFont.body(12.sp), color = RegionColor, maxLines = 1)
        }
        Text(post.content, style = EGFont.body(14.sp).copy(lineHeight = 19.sp), color = EG.textBody, maxLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("좋아요 ${post.likeCount}", style = EGFont.body(12.sp), color = EG.textSecondary)
          Text("댓글 ${post.commentCount}", style = EGFont.body(12.sp), color = EG.textSecondary)
          Box(Modifier.weight(1f))
          Text(RelativeTime.format(post.createdAt), style = EGFont.body(12.sp), color = RegionColor)
        }
      }
    }
    HeartButton("${post.author.nickname}님 게시물 좋아요 취소", onUnlike, Modifier.align(Alignment.TopEnd).padding(10.dp))
  }
}

@Composable
private fun Thumbnail(url: String?) {
  val shape = RoundedCornerShape(14.dp)
  val modifier = Modifier.size(92.dp).clip(shape).border(2.dp, TotalLine, shape)
  if (url != null) {
    RemotePhoto(url, modifier, shape)
  } else {
    Box(modifier.background(EmptyThumb), contentAlignment = Alignment.Center) {
      EGIcon(R.drawable.ic_map, tint = EmptyThumbIcon, size = 28.dp)
    }
  }
}

/** 오른쪽 위 하트 — 누르면 좋아요 취소 */
@Composable
private fun HeartButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  Box(modifier) {
    Box(Modifier.matchParentSize().padding(top = 3.dp).background(EG.outline, CircleShape))
    Box(
      Modifier
        .padding(bottom = 3.dp)
        .offset(y = if (pressed) 3.dp else 0.dp)
        .size(40.dp)
        .background(LikedTint, CircleShape)
        .border(2.dp, EG.outline, CircleShape)
        .clip(CircleShape)
        .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = label, onClick = onClick)
        .semantics { contentDescription = label },
      contentAlignment = Alignment.Center,
    ) {
      EGIcon(R.drawable.ic_heart_fill, tint = EG.buttonDanger, size = 18.dp)
    }
  }
}
