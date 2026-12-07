package com.ysj.evergarden.ui.community

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ysj.evergarden.community.CommentStatus
import com.ysj.evergarden.community.CommunityApi
import com.ysj.evergarden.community.PostComment
import com.ysj.evergarden.community.PostReply
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode

/**
 * 게시물 상세의 댓글 · 대댓글 (COMM-03 · COMM-11~16, iOS `CommentThreadModel.swift`)
 * - 댓글은 작성 순, 커서로 이어 받아요. 각 댓글엔 답글이 앞의 3개만 미리 와요
 * - '답글 더 보기'는 처음부터 다시 받아 겹친 것은 빼고 이어 붙여요 (미리 온 답글 뒤 커서는 알 수 없어서)
 * - 아래 입력창 하나로 댓글 달기 · 답글 달기 · 고치기를 다 해요 (무엇을 하는 중인지 위에 띠로 보여 줘요)
 * - 지운 댓글은 자리가 남아 '삭제된 댓글이에요', 지운 답글은 목록에서 빠져요
 *
 * 상세 뷰모델이 들고 있고, 비동기 일은 그쪽 viewModelScope에서 불러요.
 */
class CommentThread(
  val postId: Long,
  /** 게시물의 댓글 수가 바뀌었을 때 (+1 달기 · -1 답글 지우기). 댓글을 지우면 자리가 남아 그대로예요 */
  private val onCountChange: (Int) -> Unit,
  /** 토스트로 보여줄 한 줄 */
  private val message: suspend (String) -> Unit,
) {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
  }

  /** 입력창이 지금 하는 일 */
  sealed interface Compose {
    data object Comment : Compose
    data class Reply(val commentId: Long, val to: String) : Compose
    data class EditComment(val commentId: Long) : Compose
    data class EditReply(val commentId: Long, val replyId: Long) : Compose
  }

  /** 지우기 확인창에 띄울 대상 */
  sealed interface DeleteTarget {
    data class Comment(val commentId: Long, val hasReplies: Boolean) : DeleteTarget
    data class Reply(val commentId: Long, val replyId: Long) : DeleteTarget
  }

  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  var comments by mutableStateOf<List<PostComment>>(emptyList())
    private set
  var hasNext by mutableStateOf(false)
    private set
  var isLoadingMore by mutableStateOf(false)
    private set
  /** 답글을 더 받는 중인 댓글 */
  var loadingReplies by mutableStateOf<Set<Long>>(emptySet())
    private set

  var draft by mutableStateOf("")
  var compose by mutableStateOf<Compose>(Compose.Comment)
    private set
  var isSending by mutableStateOf(false)
    private set
  /** 방금 단 댓글 · 답글 ("c12" · "r34") — 화면이 그 자리로 스크롤해요 */
  var lastSentKey by mutableStateOf<String?>(null)
    private set

  private var cursor: String? = null
  /** 답글 이어 받기 커서. 값이 있으면 그 뒤부터, 없으면 처음부터 */
  private val replyCursors = mutableMapOf<Long, String>()

  // 불러오기

  suspend fun reload() {
    if (comments.isEmpty()) phase = Phase.Loading
    try {
      val first = Api.client.cursorPage(CommunityApi.comments(postId, null))
      comments = first.items
      cursor = first.meta.nextCursor
      hasNext = first.meta.hasNext && first.meta.nextCursor != null
      replyCursors.clear()
      phase = Phase.Loaded
    } catch (e: ApiError) {
      if (comments.isEmpty()) phase = Phase.Failed(e) else message(e.userMessage)
    }
  }

  suspend fun loadMore() {
    if (!hasNext || isLoadingMore) return
    isLoadingMore = true
    try {
      val next = Api.client.cursorPage(CommunityApi.comments(postId, cursor))
      val known = comments.map { it.commentId }.toSet()
      comments = comments + next.items.filterNot { it.commentId in known }
      cursor = next.meta.nextCursor
      hasNext = next.meta.hasNext && next.meta.nextCursor != null
    } catch (e: ApiError) {
      message(e.userMessage)
    } finally {
      isLoadingMore = false
    }
  }

  suspend fun loadMoreReplies(commentId: Long) {
    if (commentId in loadingReplies) return
    loadingReplies = loadingReplies + commentId
    try {
      val page = Api.client.cursorPage(CommunityApi.replies(commentId, replyCursors[commentId]))
      val next = page.meta.nextCursor
      update(commentId) { comment ->
        val known = comment.replies.map { it.replyId }.toSet()
        val replies = (comment.replies + page.items.filterNot { it.replyId in known }).sortedBy { it.replyId }
        // 다 받았으면 개수를 실제에 맞춰요 (그사이 지워진 답글이 있을 수 있어요)
        val done = !(page.meta.hasNext && next != null)
        comment.copy(replies = replies, replyCount = if (done) replies.size else comment.replyCount)
      }
      if (page.meta.hasNext && next != null) replyCursors[commentId] = next else replyCursors.remove(commentId)
    } catch (e: ApiError) {
      if (e.code == ApiErrorCode.COMMENT_NOT_FOUND) reload() else message(e.userMessage)
    } finally {
      loadingReplies = loadingReplies - commentId
    }
  }

  // 입력창

  fun startReply(comment: PostComment) {
    val current = compose
    if (current is Compose.Reply && current.commentId == comment.commentId) {
      cancelCompose() // 같은 '답글 달기'를 다시 누르면 꺼요 (디자인)
      return
    }
    if (isEditing) draft = ""
    compose = Compose.Reply(comment.commentId, comment.author.nickname)
  }

  fun startEdit(comment: PostComment) {
    compose = Compose.EditComment(comment.commentId)
    draft = comment.content.orEmpty()
  }

  fun startEdit(reply: PostReply) {
    compose = Compose.EditReply(reply.parentCommentId, reply.replyId)
    draft = reply.content.orEmpty()
  }

  fun cancelCompose() {
    if (isEditing) draft = ""
    compose = Compose.Comment
  }

  val isEditing get() = compose is Compose.EditComment || compose is Compose.EditReply
  private val trimmedDraft get() = draft.trim()
  val isOverLimit get() = draft.length > MAX_LENGTH
  val canSend get() = trimmedDraft.isNotEmpty() && !isOverLimit && !isSending

  suspend fun send() {
    if (!canSend) return
    val content = trimmedDraft
    isSending = true
    try {
      when (val mode = compose) {
        Compose.Comment -> {
          val comment = Api.client.data(CommunityApi.createComment(postId, content))
          comments = comments + comment
          lastSentKey = "c${comment.commentId}"
          onCountChange(1)
        }
        is Compose.Reply -> {
          val reply = Api.client.data(CommunityApi.createReply(mode.commentId, content))
          // 가장 새 답글이라 끝에 붙여요. 가운데 안 받은 답글은 '더 보기'로 받을 때 id 순으로 끼워져요
          update(mode.commentId) { it.copy(replies = it.replies + reply, replyCount = it.replyCount + 1) }
          lastSentKey = "r${reply.replyId}"
          onCountChange(1)
        }
        is Compose.EditComment -> {
          val updated = Api.client.data(CommunityApi.updateComment(mode.commentId, content))
          update(mode.commentId) { it.copy(content = updated.content, updatedAt = updated.updatedAt) }
        }
        is Compose.EditReply -> {
          val updated = Api.client.data(CommunityApi.updateReply(mode.replyId, content))
          update(mode.commentId) { c -> c.copy(replies = c.replies.map { if (it.replyId == mode.replyId) updated else it }) }
        }
      }
      draft = ""
      compose = Compose.Comment
    } catch (e: ApiError) {
      when (e.code) {
        ApiErrorCode.COMMENT_NOT_FOUND -> {
          message("이미 지워진 댓글이에요.")
          compose = Compose.Comment
          reload()
        }
        ApiErrorCode.NOT_RESOURCE_OWNER -> message("내 댓글만 고칠 수 있어요.")
        // 쓴 글은 입력창에 그대로 남겨요
        else -> message(e.userMessage)
      }
    } finally {
      isSending = false
    }
  }

  // 지우기

  suspend fun delete(target: DeleteTarget) {
    try {
      when (target) {
        is DeleteTarget.Comment -> {
          Api.client.execute(CommunityApi.deleteComment(target.commentId))
          update(target.commentId) { it.copy(status = CommentStatus.DELETED, content = null) }
          val mode = compose
          if ((mode is Compose.EditComment && mode.commentId == target.commentId) ||
            (mode is Compose.Reply && mode.commentId == target.commentId)
          ) cancelCompose()
        }
        is DeleteTarget.Reply -> {
          Api.client.execute(CommunityApi.deleteReply(target.replyId))
          update(target.commentId) { c ->
            c.copy(replies = c.replies.filterNot { it.replyId == target.replyId }, replyCount = maxOf(0, c.replyCount - 1))
          }
          if (compose == Compose.EditReply(target.commentId, target.replyId)) cancelCompose()
          onCountChange(-1)
        }
      }
    } catch (e: ApiError) {
      // 이미 지워졌으면 지금 상태로 맞춰요
      if (e.code == ApiErrorCode.COMMENT_NOT_FOUND) reload() else message(e.userMessage)
    }
  }

  private fun update(commentId: Long, change: (PostComment) -> PostComment) {
    comments = comments.map { if (it.commentId == commentId) change(it) else it }
  }

  companion object {
    const val MAX_LENGTH = 500
  }
}
