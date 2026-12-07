package com.ysj.evergarden.ui.community

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.community.CommunityApi
import com.ysj.evergarden.community.PostSummary
import com.ysj.evergarden.community.PublicProfile
import com.ysj.evergarden.community.RelativeTime
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGEmptyStateView
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.PostDetailKey
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 작성자 프로필 상태 (COMM-20, iOS `AuthorProfileModel`)
 * 프로필과 첫 쪽 게시물을 같이 받고, 끝에 닿으면 다음 쪽을 더 받아요.
 * 탈퇴 · 차단 회원이면(404 USER_NOT_FOUND) '볼 수 없는 프로필'
 */
class AuthorProfileViewModel(val userId: Long) : ViewModel() {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
    /** 탈퇴했거나 볼 수 없는 회원 */
    data object Gone : Phase
  }

  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  var profile by mutableStateOf<PublicProfile?>(null)
    private set
  var posts by mutableStateOf<List<PostSummary>>(emptyList())
    private set
  var hasNext by mutableStateOf(false)
    private set
  var isLoadingMore by mutableStateOf(false)
    private set
  var isRefreshing by mutableStateOf(false)
    private set
  private var page = 1

  init {
    viewModelScope.launch { load() }
    // 상세에서 좋아요 · 수정 · 삭제가 생기면 타일도 바꿔요
    viewModelScope.launch {
      CommunityEvents.events.collect { event ->
        when (event) {
          is CommunityEvents.Event.Updated -> posts = posts.map { if (it.postId == event.post.postId) event.post else it }
          is CommunityEvents.Event.Deleted -> remove(event.postId)
          is CommunityEvents.Event.Posted -> Unit
        }
      }
    }
  }

  private suspend fun load() {
    if (profile == null) phase = Phase.Loading
    try {
      val (p, first) = coroutineScope {
        val profileCall = async { Api.client.data(CommunityApi.userProfile(userId)) }
        val firstCall = async { Api.client.page(CommunityApi.userPosts(userId, 1)) }
        profileCall.await() to firstCall.await()
      }
      profile = p
      posts = first.items
      page = first.meta.page
      hasNext = first.meta.hasNext
      phase = Phase.Loaded
    } catch (e: ApiError) {
      when {
        e.code == ApiErrorCode.USER_NOT_FOUND -> phase = Phase.Gone
        profile == null -> phase = Phase.Failed(e)
      }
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
        val next = Api.client.page(CommunityApi.userPosts(userId, page + 1))
        val known = posts.map { it.postId }.toSet()
        posts = posts + next.items.filterNot { it.postId in known }
        page = next.meta.page
        hasNext = next.meta.hasNext
      } catch (_: ApiError) {
        // 다시 내리면 또 받아요
      } finally {
        isLoadingMore = false
      }
    }
  }

  private fun remove(postId: Long) {
    if (posts.none { it.postId == postId }) return
    posts = posts.filterNot { it.postId == postId }
    profile = profile?.let { it.copy(postCount = maxOf(0, it.postCount - 1)) }
  }
}

private val DashColor = Color(0xFFE2D3C1)
private val TileEmpty = Color(0xFFEADCCB)

/**
 * 작성자 프로필 (COMM-20) — 디자인 캔버스 'AuthorProfile'
 * 가운데 큰 사진 · 닉네임 · '공개 게시물 n개' → 점선 → 그 사람이 올린 게시물 2열(사진 · 한마디 · ♥ · 시간)
 * 누르면 게시물 상세 (거기서는 글쓴이를 다시 눌러도 프로필이 또 쌓이지 않아요)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthorProfileScreen(userId: Long) {
  val viewModel = viewModel(key = "author-$userId") { AuthorProfileViewModel(userId) }
  val backStack = LocalBackStack.current

  Column(Modifier.fillMaxSize().egPixelBackground(EGPattern.COMMUNITY).windowInsetsPadding(WindowInsets.statusBars)) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
      EGIconButton(R.drawable.ic_back, "뒤로", { backStack.removeLastOrNull() })
    }
    when (val phase = viewModel.phase) {
      AuthorProfileViewModel.Phase.Loading -> EGLoadingView(Modifier.fillMaxSize())
      is AuthorProfileViewModel.Phase.Failed -> EGErrorStateView(phase.error, Modifier.fillMaxSize(), retry = viewModel::retry)
      AuthorProfileViewModel.Phase.Gone -> EGEmptyStateView(
        "볼 수 없는 프로필이에요",
        "탈퇴했거나 더 이상 볼 수 없는 회원이에요.",
        Modifier.fillMaxSize(),
      ) {
        EGButton("돌아가기", { backStack.removeLastOrNull() }, role = EGButtonRole.SECONDARY)
      }
      AuthorProfileViewModel.Phase.Loaded -> viewModel.profile?.let { profile ->
        PullToRefreshBox(viewModel.isRefreshing, viewModel::refresh, Modifier.fillMaxSize()) {
          LazyVerticalGrid(
            GridCells.Fixed(2),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            item(span = { GridItemSpan(2) }, key = "header") { ProfileHeader(profile) }
            item(span = { GridItemSpan(2) }, key = "dash") { DashedRule() }
            if (viewModel.posts.isEmpty()) {
              item(span = { GridItemSpan(2) }, key = "empty") {
                Text(
                  "아직 올린 게시물이 없어요.",
                  style = EGFont.body(14.sp),
                  color = EG.textSecondary,
                  modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                  textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
              }
            }
            itemsIndexed(viewModel.posts, key = { _, post -> post.postId }) { index, post ->
              if (index == viewModel.posts.lastIndex) LaunchedEffect(post.postId) { viewModel.loadMore() }
              PostTile(post) { backStack.add(PostDetailKey(post, opensAuthor = false)) }
            }
            if (viewModel.isLoadingMore) {
              item(span = { GridItemSpan(2) }, key = "more") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                  CircularProgressIndicator(Modifier.size(22.dp), color = EG.textSecondary, strokeWidth = 2.dp)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ProfileHeader(profile: PublicProfile) {
  Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    ProfileImage(profile.profileImageUrl, 92.dp, lineWidth = 3.dp)
    Text(profile.nickname, style = EGFont.display(26.sp), color = EG.textBody, modifier = Modifier.semantics { heading() })
    Text("공개 게시물 ${profile.postCount}개", style = EGFont.body(13.sp), color = EG.textSecondary)
  }
}

/** 가로 점선 */
@Composable
private fun DashedRule() {
  Canvas(Modifier.fillMaxWidth().height(2.dp)) {
    drawLine(
      DashColor,
      Offset(0f, size.height / 2),
      Offset(size.width, size.height / 2),
      strokeWidth = 2.dp.toPx(),
      pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
    )
  }
}

/** 게시물 한 칸 — 사진 · 한마디 두 줄 · ♥ · 시간 */
@Composable
private fun PostTile(post: PostSummary, onClick: () -> Unit) {
  val time = RelativeTime.format(post.createdAt)
  val shape = RoundedCornerShape(14.dp)
  Column(
    Modifier
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick)
      .semantics(mergeDescendants = true) { contentDescription = "${post.content}, 좋아요 ${post.likeCount}, $time" },
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    val url = post.thumbnailUrl
    if (url != null) {
      RemotePhoto(url, Modifier.fillMaxWidth().height(120.dp).border(2.dp, EG.outline, shape), shape)
    } else {
      Box(
        Modifier.fillMaxWidth().height(120.dp).background(TileEmpty, shape).border(2.dp, EG.outline, shape),
        contentAlignment = Alignment.Center,
      ) { EGIcon(R.drawable.ic_leaf, tint = EG.textSecondary, size = 24.dp) }
    }
    Text(
      post.content,
      style = EGFont.body(13.sp, FontWeight.Bold).copy(lineHeight = 18.sp),
      color = EG.textBody,
      maxLines = 2,
      overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    )
    Text("♥ ${post.likeCount} · $time", style = EGFont.body(11.sp), color = EG.textSecondary)
  }
}
