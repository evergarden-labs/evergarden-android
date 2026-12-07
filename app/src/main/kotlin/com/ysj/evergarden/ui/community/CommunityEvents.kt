package com.ysj.evergarden.ui.community

import com.ysj.evergarden.community.PostDetail
import com.ysj.evergarden.community.PostSummary
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 커뮤니티 화면끼리 주고받는 소식 (iOS의 onUpdate · onDelete · onPosted 콜백).
 * 상세에서 좋아요 · 댓글 · 수정 · 삭제가 생기면 피드가 듣고 카드를 바꿔요.
 */
object CommunityEvents {
  sealed interface Event {
    /** 좋아요 · 댓글 수 · 본문이 바뀐 카드 */
    data class Updated(val post: PostSummary) : Event
    /** 지워졌어요. 내가 지웠으면 [byMe] — 피드가 토스트를 띄워요 */
    data class Deleted(val postId: Long, val byMe: Boolean) : Event
    /** 방금 올린 글 — 피드 맨 위에 붙여요 */
    data class Posted(val post: PostSummary) : Event
  }

  private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 16)
  val events: SharedFlow<Event> = _events.asSharedFlow()

  fun updated(post: PostSummary) { _events.tryEmit(Event.Updated(post)) }
  fun deleted(postId: Long, byMe: Boolean) { _events.tryEmit(Event.Deleted(postId, byMe)) }
  fun posted(post: PostSummary) { _events.tryEmit(Event.Posted(post)) }

  /** 방금 올린 글 — 상세가 다시 받는 동안 빈 화면이 안 보이게 바로 넘겨요 */
  private var justPosted: PostDetail? = null

  fun rememberPosted(detail: PostDetail) { justPosted = detail }

  fun takePosted(postId: Long): PostDetail? = justPosted?.takeIf { it.postId == postId }?.also { justPosted = null }

  /** 수정 화면에서 고친 결과 — 상세로 돌아가면 바꿔 끼우고 토스트 */
  private var edited: PostDetail? = null

  fun rememberEdited(detail: PostDetail) { edited = detail }

  fun takeEdited(postId: Long): PostDetail? = edited?.takeIf { it.postId == postId }?.also { edited = null }

  /** 상세로 갔을 때 띄울 한 줄 ('게시물을 올렸어요') */
  private var detailMessage: String? = null

  fun messageForDetail(text: String) { detailMessage = text }

  fun takeDetailMessage(): String? = detailMessage.also { detailMessage = null }

  /** 미리보기에서 공유 원본이 지워진 걸 알았어요 — 상세로 돌아가면 다시 받아 '삭제된 …' 카드로 */
  private var shareGone: Long? = null

  fun markShareGone(postId: Long) { shareGone = postId }

  fun takeShareGone(postId: Long): Boolean = (shareGone == postId).also { if (it) shareGone = null }
}
