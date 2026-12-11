package com.ysj.evergarden.ui.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import com.ysj.evergarden.app.AppSession
import com.ysj.evergarden.archive.Media
import com.ysj.evergarden.community.CommunityApi
import com.ysj.evergarden.community.PostAuthor
import com.ysj.evergarden.community.PostDetail
import com.ysj.evergarden.community.PostSummary
import com.ysj.evergarden.community.RelativeTime
import com.ysj.evergarden.community.SharedArchiveSummary
import com.ysj.evergarden.community.SharedCourseSummary
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGConfirmDialog
import com.ysj.evergarden.designsystem.EGEmptyStateView
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGMenu
import com.ysj.evergarden.designsystem.EGMenuItem
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.planner.TripFormatting
import com.ysj.evergarden.ui.AuthorProfileKey
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.PostEditKey
import com.ysj.evergarden.ui.SharedArchiveKey
import com.ysj.evergarden.ui.SharedCourseKey
import com.ysj.evergarden.ui.archive.ArchiveMediaViewer
import com.ysj.evergarden.ui.archive.ViewerPage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * 게시물 상세 상태 (COMM-03 · 05 · 06 · 07 · 19, iOS `PostDetailModel.swift`)
 * - 피드에서 받은 요약을 먼저 보여 주고, 상세가 오면 바꿔 끼워요 (공유 코스 · 아카이브는 상세에만 있어요)
 * - 좋아요는 누르자마자 바뀌고, 실패하면 되돌려요. 이미 눌렀다/안 눌렀다(409)는 서버 상태에 맞춰요
 * - 지워진 게시물(404)이면 '삭제된 게시물' 화면으로
 * - 좋아요 · 댓글 수 · 본문이 바뀌면 피드 카드도 바꿔요 ([CommunityEvents])
 */
class PostDetailViewModel(val preview: PostSummary) : ViewModel() {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
    /** 게시물이 지워졌어요 (404 POST_NOT_FOUND) */
    data object Deleted : Phase
  }

  val postId = preview.postId

  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  var detail by mutableStateOf<PostDetail?>(null)
    private set
  var isTogglingLike by mutableStateOf(false)
    private set
  var isDeleting by mutableStateOf(false)
    private set
  var isRefreshing by mutableStateOf(false)
    private set

  private val _messages = Channel<String>(Channel.BUFFERED)
  val messages = _messages.receiveAsFlow()

  val thread = CommentThread(postId, onCountChange = ::adjustCommentCount, message = { _messages.send(it) })

  init {
    // 방금 올린 글이면 받아 둔 상세로 바로 그려요
    CommunityEvents.takePosted(postId)?.let {
      detail = it
      phase = Phase.Loaded
    }
    viewModelScope.launch { load() }
    viewModelScope.launch { thread.reload() }
  }

  /** 지금 보여 줄 좋아요 상태 (상세 → 요약 순) */
  val likeCount get() = detail?.likeCount ?: preview.likeCount
  val likedByMe get() = detail?.likedByMe ?: preview.likedByMe

  private fun show(new: PostDetail) {
    val changed = detail != new
    detail = new
    if (changed) CommunityEvents.updated(new.summary)
  }

  suspend fun load() {
    if (detail == null) phase = Phase.Loading
    try {
      show(Api.client.data(CommunityApi.post(postId)))
      phase = Phase.Loaded
    } catch (e: ApiError) {
      when {
        e.code == ApiErrorCode.POST_NOT_FOUND -> markDeleted()
        detail == null -> phase = Phase.Failed(e)
        else -> _messages.send(e.userMessage)
      }
    }
  }

  fun retry() { viewModelScope.launch { load() } }

  fun refresh() {
    viewModelScope.launch {
      isRefreshing = true
      launch { thread.reload() }
      load()
      isRefreshing = false
    }
  }

  /** 상세로 돌아왔을 때 — 수정 화면에서 고친 결과 · 남겨 둔 안내 */
  suspend fun onResume() {
    CommunityEvents.takeEdited(postId)?.let {
      show(it)
      _messages.send("게시물을 고쳤어요")
    }
    CommunityEvents.takeDetailMessage()?.let { _messages.send(it) }
    if (CommunityEvents.takeShareGone(postId)) load()
  }

  private fun markDeleted() {
    if (phase == Phase.Deleted) return
    phase = Phase.Deleted
    CommunityEvents.deleted(postId, byMe = false)
  }

  // 좋아요

  fun toggleLike() {
    val current = detail ?: return
    if (isTogglingLike) return
    val wasLiked = current.likedByMe
    isTogglingLike = true
    // 먼저 바꿔 보여 줘요
    detail = current.copy(likedByMe = !wasLiked, likeCount = maxOf(0, current.likeCount + if (wasLiked) -1 else 1))
    viewModelScope.launch {
      try {
        val result = Api.client.data(if (wasLiked) CommunityApi.unlikePost(postId) else CommunityApi.likePost(postId))
        // 화면은 먼저 바꿔 둬서 show()로는 '바뀜'이 안 잡혀요 — 피드 · 좋아요 목록에 직접 알려요
        detail?.let {
          val confirmed = it.copy(likeCount = result.likeCount, likedByMe = result.likedByMe)
          detail = confirmed
          CommunityEvents.updated(confirmed.summary)
        }
      } catch (e: ApiError) {
        when (e.code) {
          // 다른 기기에서 이미 바뀐 상태 — 숫자까지 맞추려고 다시 받아요
          ApiErrorCode.ALREADY_LIKED, ApiErrorCode.NOT_LIKED -> load()
          ApiErrorCode.POST_NOT_FOUND -> markDeleted()
          else -> {
            // 되돌려요
            detail?.let { detail = it.copy(likedByMe = wasLiked, likeCount = maxOf(0, it.likeCount + if (wasLiked) 1 else -1)) }
            _messages.send(e.userMessage)
          }
        }
      } finally {
        isTogglingLike = false
      }
    }
  }

  /** 댓글을 달거나 답글을 지웠을 때 (피드 카드도 이걸로 바뀌어요) */
  private fun adjustCommentCount(delta: Int) {
    val current = detail ?: return
    show(current.copy(commentCount = maxOf(0, current.commentCount + delta)))
  }

  // 삭제 (내 글)

  /** 성공하면 true */
  suspend fun delete(): Boolean {
    if (isDeleting) return false
    isDeleting = true
    return try {
      Api.client.execute(CommunityApi.deletePost(postId))
      CommunityEvents.deleted(postId, byMe = true)
      true
    } catch (e: ApiError) {
      if (e.code == ApiErrorCode.POST_NOT_FOUND) {
        CommunityEvents.deleted(postId, byMe = true) // 이미 지워졌으면 지운 셈
        true
      } else {
        _messages.send(e.userMessage)
        false
      }
    } finally {
      isDeleting = false
    }
  }

  fun sendComment() { viewModelScope.launch { thread.send() } }
  fun loadMoreComments() { viewModelScope.launch { thread.loadMore() } }
  fun loadMoreReplies(commentId: Long) { viewModelScope.launch { thread.loadMoreReplies(commentId) } }
  fun retryComments() { viewModelScope.launch { thread.reload() } }
  fun deleteComment(target: CommentThread.DeleteTarget) { viewModelScope.launch { thread.delete(target) } }
}

/**
 * 게시물 상세 (COMM-03 · COMM-17) — 디자인 캔버스 'PostDetail'
 * 위: 뒤로 · 게시물 · 더보기(내 글이면 수정 · 삭제, 남의 글이면 신고)
 * 본문: 글쓴이 · 지역 · 시간 → 사진 → 한마디 → 좋아요 · 댓글 수 → 공유한 코스 · 아카이브 카드
 * 원본이 지워진 공유는 점선 '삭제된 …예요' 카드로 바뀌고 글은 그대로 보여요
 * 그 아래 댓글 · 답글, 맨 아래 입력창
 *
 * 코스 카드를 누르면 미리보기, 남의 글이면 카드 아래 '내 일정으로 가져오기'.
 * 글쓴이 줄 · 댓글 사진 · 닉네임을 누르면 작성자 프로필 (프로필에서 연 상세면 안 열어요)
 * 아카이브 미리보기 · 틀 가져오기는 아카이브 화면을 옮길 때 붙여요.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostDetailScreen(post: PostSummary, opensAuthor: Boolean = true) {
  val viewModel = viewModel(key = "post-${post.postId}") { PostDetailViewModel(post) }
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()
  val composerFocus = remember { FocusRequester() }
  val keyboard = LocalSoftwareKeyboardController.current
  val myUserId = AppSession.profile.collectAsState().value?.userId
  val thread = viewModel.thread

  var menuOpen by remember { mutableStateOf(false) }
  var askDelete by remember { mutableStateOf(false) }
  var deleteTarget by remember { mutableStateOf<CommentThread.DeleteTarget?>(null) }
  var reporting by remember { mutableStateOf<ReportTarget?>(null) }
  var importingCourse by remember { mutableStateOf(false) }
  var importingArchive by remember { mutableStateOf(false) }

  val isMine = myUserId != null && (viewModel.detail?.author?.userId ?: post.author.userId) == myUserId

  // 돌아올 때마다 (수정 화면에서 돌아오면 고친 글로)
  LaunchedEffect(viewModel) {
    viewModel.onResume()
    viewModel.messages.collect { toast.show(it) }
  }
  LaunchedEffect(Unit) { RegionCatalog.shared.loadIfNeeded() }
  // 방금 단 댓글 · 답글 자리로 (본문 1칸 + 댓글 머리 1칸 다음부터 댓글)
  LaunchedEffect(thread.lastSentKey) {
    val key = thread.lastSentKey ?: return@LaunchedEffect
    val id = key.drop(1).toLongOrNull() ?: return@LaunchedEffect
    val index = if (key.startsWith("c")) thread.comments.indexOfFirst { it.commentId == id }
    else thread.comments.indexOfFirst { c -> c.replies.any { it.replyId == id } }
    if (index >= 0) listState.animateScrollToItem(2 + index)
  }

  Box(Modifier.fillMaxSize().egPixelBackground(EGPattern.COMMUNITY)) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).imePadding()) {
      // 머리
      Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        EGIconButton(R.drawable.ic_back, "뒤로", { backStack.removeLastOrNull() })
        Text(
          "게시물",
          style = EGFont.display(20.sp),
          color = EG.textBody,
          textAlign = androidx.compose.ui.text.style.TextAlign.Center,
          modifier = Modifier.weight(1f).semantics { heading() },
        )
        Box {
          if (viewModel.phase == PostDetailViewModel.Phase.Loaded && viewModel.detail != null) {
            EGIconButton(R.drawable.ic_more, "더보기", { menuOpen = true })
          } else {
            Box(Modifier.size(44.dp))
          }
          val detail = viewModel.detail
          EGMenu(
            menuOpen,
            { menuOpen = false },
            if (isMine) listOf(
              EGMenuItem("수정") { if (detail != null) backStack.add(PostEditKey(detail.postId, detail.content)) },
              EGMenuItem("삭제", destructive = true) { askDelete = true },
            ) else listOf(
              EGMenuItem("신고") {
                if (detail != null) reporting = ReportTarget(ReportTarget.Kind.POST, detail.postId, detail.author.nickname, detail.content)
              },
            ),
          )
        }
      }

      when (val phase = viewModel.phase) {
        PostDetailViewModel.Phase.Deleted -> EGEmptyStateView(
          "삭제된 게시물이에요",
          "작성자가 지웠거나 더 이상 볼 수 없는 글이에요.",
          Modifier.fillMaxSize(),
        )
        is PostDetailViewModel.Phase.Failed -> if (viewModel.detail == null) {
          EGErrorStateView(phase.error, retry = viewModel::retry)
        }
        else -> {
          PullToRefreshBox(
            isRefreshing = viewModel.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.weight(1f).fillMaxWidth(),
          ) {
            LazyColumn(
              state = listState,
              contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.fillMaxSize(),
            ) {
              val detail = viewModel.detail
              item(key = "post-body") {
                PostBody(
                  viewModel,
                  detail,
                  post,
                  ShareActions(
                    openAuthor = if (opensAuthor) { author -> backStack.add(AuthorProfileKey(author.userId)) } else null,
                    openCourse = { d, course -> backStack.add(SharedCourseKey(d.postId, course, d.author.nickname, canImport = !isMine)) },
                    importCourse = if (isMine) null else { { importingCourse = true } },
                    openArchive = { d, archive -> backStack.add(SharedArchiveKey(d.postId, archive, d.author.nickname, canImport = !isMine)) },
                    importArchive = if (isMine) null else { { importingArchive = true } },
                  ),
                )
              }
              if (detail != null) {
                commentItems(
                  thread,
                  detail.commentCount,
                  detail.author.userId,
                  myUserId,
                  CommentActions(
                    retry = viewModel::retryComments,
                    loadMore = viewModel::loadMoreComments,
                    loadMoreReplies = viewModel::loadMoreReplies,
                    delete = { deleteTarget = it },
                    focusComposer = {
                      runCatching { composerFocus.requestFocus() }
                      keyboard?.show()
                    },
                    report = { reporting = it },
                    openAuthor = if (opensAuthor) { author -> backStack.add(AuthorProfileKey(author.userId)) } else null,
                  ),
                )
              } else {
                item(key = "body-loading") {
                  Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = EG.textSecondary, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
                  }
                }
              }
            }
          }
          if (viewModel.phase == PostDetailViewModel.Phase.Loaded && viewModel.detail != null && thread.phase == CommentThread.Phase.Loaded) {
            CommentComposer(thread, composerFocus, viewModel::sendComment)
          }
        }
      }
    }
    EGToastHost(toast, bottomInset = 100.dp)
  }

  if (askDelete) {
    EGConfirmDialog(
      title = "게시물을 삭제할까요?",
      message = "커뮤니티에서 사라지고 되돌릴 수 없어요.\n공유한 코스 · 아카이브는 내 기록에 그대로 남아요.",
      confirmTitle = "삭제",
      onConfirm = {
        scope.launch { if (viewModel.delete()) backStack.removeLastOrNull() }
      },
      onDismiss = { askDelete = false },
    )
  }

  deleteTarget?.let { target ->
    val isReply = target is CommentThread.DeleteTarget.Reply
    EGConfirmDialog(
      title = if (isReply) "답글을 삭제할까요?" else "댓글을 삭제할까요?",
      message = if ((target as? CommentThread.DeleteTarget.Comment)?.hasReplies == true)
        "달린 답글은 그대로 남고, 이 자리는 '삭제된 댓글이에요'로 보여요." else "되돌릴 수 없어요.",
      confirmTitle = "삭제",
      onConfirm = { viewModel.deleteComment(target) },
      onDismiss = { deleteTarget = null },
    )
  }

  val sharedArchive = viewModel.detail?.sharedArchive
  if (importingArchive && sharedArchive != null) {
    ArchiveImportSheet(
      viewModel.postId,
      sharedArchive,
      onDismiss = { importingArchive = false },
      onSourceGone = viewModel::retry,
    )
  }

  val sharedCourse = viewModel.detail?.sharedCourse
  if (importingCourse && sharedCourse != null) {
    CourseImportSheet(
      viewModel.postId,
      sharedCourse,
      onDismiss = { importingCourse = false },
      onSourceGone = viewModel::retry,
    )
  }

  reporting?.let { target ->
    ReportSheet(target, onDismiss = { reporting = null }) { toast.show("신고했어요. 운영자가 검토할게요") }
  }
}

/** 본문 — 상세가 오기 전에는 피드 요약으로 글만 먼저 */
@Composable
private fun PostBody(viewModel: PostDetailViewModel, detail: PostDetail?, preview: PostSummary, actions: ShareActions) {
  val author = detail?.author ?: preview.author
  val regions = detail?.regions ?: preview.regions
  val createdAt = detail?.createdAt ?: preview.createdAt
  val catalog = RegionCatalog.shared
  // 지역 목록이 오면 "제주 제주시"처럼 다시 그려요
  catalog.items.collectAsState().value
  // "제주 제주시 · 제주 서귀포시 · 2일 전" — 상세에서는 지역을 다 보여 줘요
  val meta = (regions.map { catalog.displayName(it) } + RelativeTime.format(createdAt)).joinToString(" · ")
  val photos = detail?.photoUrls ?: listOfNotNull(preview.thumbnailUrl)

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val openAuthor = actions.openAuthor
    AuthorLine(
      author.profileImageUrl,
      author.nickname,
      meta,
      40.dp,
      EGFont.body(15.sp, FontWeight.Bold),
      if (openAuthor == null) Modifier
      else Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = "프로필 보기") { openAuthor(author) },
    )
    if (detail != null && detail.media.isNotEmpty()) {
      PostPhotoPager(detail.media)
    } else if (photos.isNotEmpty()) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.clearAndSetSemantics {}) {
        photos.forEachIndexed { index, url ->
          val shape = when {
            photos.size == 1 -> RoundedCornerShape(14.dp)
            index == 0 -> RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp, topEnd = 4.dp, bottomEnd = 4.dp)
            else -> RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 14.dp, bottomEnd = 14.dp)
          }
          RemotePhoto(url, Modifier.weight(1f).height(if (photos.size > 1) 150.dp else 200.dp), shape)
        }
      }
    }
    SelectionContainer {
      Text(
        detail?.content ?: preview.content,
        style = EGFont.body(15.sp).copy(lineHeight = 23.sp),
        color = EG.textBody,
        modifier = Modifier.fillMaxWidth(),
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
      LikeButton(viewModel.likedByMe, viewModel.likeCount, enabled = detail != null, onClick = viewModel::toggleLike)
      Text("댓글 ${detail?.commentCount ?: preview.commentCount}", style = EGFont.body(14.sp), color = EG.textSecondary)
    }
    if (detail != null) Shares(detail, actions)
  }
}

/** 글에 붙인 사진 (ADR-080) — 옆으로 넘기고, 누르면 크게 봐요 */
@Composable
private fun PostPhotoPager(media: List<Media>) {
  val pager = rememberPagerState { media.size }
  var viewerStart by remember { mutableStateOf<Long?>(null) }
  Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(14.dp))) {
    HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
      val item = media[page]
      RemotePhoto(
        item.thumbnailUrl ?: item.url,
        Modifier
          .fillMaxSize()
          .clickable(onClickLabel = "크게 보기") { viewerStart = item.mediaId }
          .semantics { contentDescription = "사진 ${page + 1} / ${media.size}" },
        RoundedCornerShape(0.dp),
      )
    }
    if (media.size > 1) {
      Text(
        "${pager.currentPage + 1} / ${media.size}",
        style = EGFont.body(12.sp, FontWeight.Bold),
        color = Color.White,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(10.dp)
          .background(Color.Black.copy(alpha = 0.45f), CircleShape)
          .padding(horizontal = 9.dp, vertical = 3.dp)
          .clearAndSetSemantics {},
      )
    }
  }
  val start = viewerStart
  if (start != null) {
    ArchiveMediaViewer(media.map { ViewerPage(it.mediaId, it) }, start) { viewerStart = null }
  }
}

/** 디자인: 크림 알약 + 아래 갈색 그림자. 누르면 분홍으로 채워져요 */
@Composable
private fun LikeButton(liked: Boolean, count: Int, enabled: Boolean, onClick: () -> Unit) {
  Box(Modifier.height(43.dp)) {
    Row(
      Modifier.height(40.dp).offset(y = 3.dp).background(EG.outline, CircleShape).padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(Modifier.size(16.dp))
      Text("$count", style = EGFont.body(14.sp, FontWeight.Bold), color = Color.Transparent)
    }
    Row(
      Modifier
        .height(40.dp)
        .clip(CircleShape)
        .background(if (liked) EG.errorTint else EG.surface)
        .border(2.dp, EG.outline, CircleShape)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) {
          contentDescription = "좋아요 ${count}개"
          stateDescription = if (liked) "누름" else "안 누름"
        }
        .padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      EGIcon(if (liked) R.drawable.ic_heart_fill else R.drawable.ic_heart, tint = if (liked) EG.buttonDanger else EG.errorLine, size = 16.dp)
      Text("$count", style = EGFont.body(14.sp, FontWeight.Bold), color = EG.textTitle)
    }
  }
}

// 공유한 코스 · 아카이브

/** 본문에서 여는 것들 */
private class ShareActions(
  /** null이면 글쓴이 줄을 눌러도 아무 일 없어요 (프로필에서 연 상세) */
  val openAuthor: ((PostAuthor) -> Unit)?,
  val openCourse: (PostDetail, SharedCourseSummary) -> Unit,
  /** 내 글이면 null — 가져오기 버튼을 숨겨요 */
  val importCourse: (() -> Unit)?,
  val openArchive: (PostDetail, SharedArchiveSummary) -> Unit,
  /** 내 글이면 null */
  val importArchive: (() -> Unit)?,
)

private val CourseTint = Color(0xFFEAF3E0)
private val CourseLine = Color(0xFFCFE6C6)
private val ArchiveTint = Color(0xFF8E3B3B)
private val ArchiveLine = Color(0xFF2E1D12)
private val ShareSubText = Color(0xFF5E4636)

@Composable
private fun Shares(post: PostDetail, actions: ShareActions) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (post.shareType.includesCourse) {
      val course = post.sharedCourse
      if (course != null && !post.isCourseDeleted) CourseCard(course, { actions.openCourse(post, course) }, actions.importCourse)
      else DeletedShareCard(
        "삭제된 여행 코스예요",
        "작성자가 원본 일정을 지워서 볼 수도, 가져올 수도 없어요. 글과 댓글은 그대로 볼 수 있어요.",
      )
    }
    if (post.shareType.includesArchive) {
      val archive = post.sharedArchive
      if (archive != null && !post.isArchiveDeleted) ArchiveCard(archive, { actions.openArchive(post, archive) }, actions.importArchive)
      else DeletedShareCard(
        "삭제된 아카이브예요",
        "작성자가 원본 아카이브를 지워서 볼 수도, 틀을 가져올 수도 없어요. 글과 댓글은 그대로 볼 수 있어요.",
      )
    }
  }
}

@Composable
private fun ShareCardFrame(content: @Composable RowScope.() -> Unit) {
  val shape = RoundedCornerShape(18.dp)
  Row(
    Modifier.fillMaxWidth().background(EG.surface, shape).border(2.dp, EG.outline, shape).padding(12.dp)
      .semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) { content() }
}

/** 코스 카드 — 누르면 미리보기, 남의 글이면 아래에 '내 일정으로 가져오기' */
@Composable
private fun CourseCard(course: SharedCourseSummary, onOpen: () -> Unit, onImport: (() -> Unit)?) {
  val shape = RoundedCornerShape(18.dp)
  Column(
    Modifier.fillMaxWidth().background(EG.surface, shape).border(2.dp, EG.outline, shape).padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClickLabel = "코스 미리보기", onClick = onOpen)
        .semantics(mergeDescendants = true) {},
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) { CourseSummaryRow(course) }
    if (onImport != null) {
      EGButton(onImport, Modifier.fillMaxWidth(), role = EGButtonRole.PRIMARY, size = EGButtonSize.SMALL) {
        EGIcon(R.drawable.ic_download, tint = EG.textTitle, size = 16.dp)
        Text("내 일정으로 가져오기", modifier = Modifier.padding(start = 6.dp), maxLines = 1)
      }
    }
  }
}

@Composable
private fun RowScope.CourseSummaryRow(course: SharedCourseSummary) {
  ShareThumb(course.thumbnailUrl, R.drawable.ic_map, CourseTint, CourseLine)
  Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
    val meta = listOfNotNull(regionText(course.regions), TripFormatting.length(course.startDate, course.endDate), "${course.placeCount}곳")
      .joinToString(" ") { "· $it" }
    Text(
      buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp)) { append("여행 코스 ") }
        withStyle(SpanStyle(fontSize = 12.sp, color = EG.textSecondary)) { append(meta) }
      },
      style = EGFont.body(15.sp),
      color = EG.textBody,
    )
    Text(course.title, style = EGFont.body(13.sp), color = ShareSubText, maxLines = 2)
  }
  EGIcon(R.drawable.ic_chevron_right, tint = EG.lineDashed, size = 14.dp)
}

@Composable
private fun ArchiveCard(archive: SharedArchiveSummary, onOpen: () -> Unit, onImport: (() -> Unit)?) {
  val shape = RoundedCornerShape(18.dp)
  Column(
    Modifier.fillMaxWidth().background(EG.surface, shape).border(2.dp, EG.outline, shape).padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClickLabel = "아카이브 미리보기", onClick = onOpen)
        .semantics(mergeDescendants = true) {},
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ShareThumb(archive.coverImageUrl, R.drawable.ic_photo, ArchiveTint, ArchiveLine, iconColor = Color.White)
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp)) { append("아카이브 ") }
            withStyle(SpanStyle(fontSize = 12.sp, color = EG.textSecondary)) { append("· ${archive.theme.label} · 사진·영상 ${archive.itemCount}") }
          },
          style = EGFont.body(15.sp),
          color = EG.textBody,
        )
        Text("${archive.title}. 가져오면 사진은 빼고 틀만 복사돼요.", style = EGFont.body(13.sp), color = ShareSubText, maxLines = 2)
      }
      EGIcon(R.drawable.ic_chevron_right, tint = EG.lineDashed, size = 14.dp)
    }
    if (onImport != null) {
      EGButton(onImport, Modifier.fillMaxWidth(), role = EGButtonRole.PRIMARY, size = EGButtonSize.SMALL) {
        EGIcon(R.drawable.ic_download, tint = EG.textTitle, size = 16.dp)
        Text("이 틀로 내 아카이브 만들기", modifier = Modifier.padding(start = 6.dp), maxLines = 1)
      }
    }
  }
}

/** 원본이 지워진 공유 (COMM-17) — 점선 카드 */
@Composable
private fun DeletedShareCard(title: String, message: String) {
  Row(
    Modifier
      .fillMaxWidth()
      .background(EG.surfaceSunken, RoundedCornerShape(18.dp))
      .dashedBorder(EG.buttonDisabledLine, 18.dp)
      .padding(12.dp)
      .semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(Modifier.size(64.dp).background(EG.divider, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
      EGIcon(R.drawable.ic_trash, tint = EG.onButtonDisabled, size = 24.dp)
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(title, style = EGFont.body(15.sp, FontWeight.Bold), color = EG.textSecondary)
      Text(message, style = EGFont.body(13.sp).copy(lineHeight = 18.sp), color = EG.textPlaceholder)
    }
  }
}
