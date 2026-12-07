package com.ysj.evergarden.ui.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.community.PostAuthor
import com.ysj.evergarden.community.PostComment
import com.ysj.evergarden.community.PostReply
import com.ysj.evergarden.community.RelativeTime
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.ui.community.CommentThread.Compose
import com.ysj.evergarden.ui.community.CommentThread.DeleteTarget

/** 내 댓글 카드 (연두) */
private val MineFill = Color(0xFFF4FAEF)
private val MineLine = Color(0xFFBFD9B0)

/** 댓글 화면이 바깥에 맡기는 일 */
class CommentActions(
  val retry: () -> Unit,
  val loadMore: () -> Unit,
  val loadMoreReplies: (Long) -> Unit,
  val delete: (DeleteTarget) -> Unit,
  /** 답글 달기 · 고치기를 누르면 입력창에 커서를 줘요 */
  val focusComposer: () -> Unit,
  val report: (ReportTarget) -> Unit,
  /** 사진 · 닉네임을 누르면 그 사람 프로필. 프로필에서 연 상세면 null (프로필이 또 쌓이지 않게) */
  val openAuthor: ((PostAuthor) -> Unit)? = null,
)

/**
 * 게시물 상세 아래 댓글 (iOS `PostCommentsView.swift`). 상세의 LazyColumn 안에 줄줄이 넣어요
 * - 머리: 점선 구분 → '댓글' + 개수 배지
 * - 댓글 카드: 사진 · 닉네임 · (글쓴이면 '작성자') · 시간 · 수정됨 → 본문 → 답글 달기 · (내 것) 수정 · 삭제 · (남의 것) 신고
 * - 답글: 왼쪽 세로줄로 들여 쓴 작은 카드. 안 보인 답글이 있으면 '답글 N개 더 보기'
 */
fun LazyListScope.commentItems(
  thread: CommentThread,
  commentCount: Int,
  postAuthorId: Long,
  myUserId: Long?,
  actions: CommentActions,
) {
  item(key = "comments-header") { CommentsHeader(commentCount) }
  when (thread.phase) {
    CommentThread.Phase.Loading -> item(key = "comments-loading") {
      Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = EG.textSecondary, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
      }
    }
    is CommentThread.Phase.Failed -> item(key = "comments-failed") {
      Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("댓글을 불러오지 못했어요.", style = EGType.caption, color = EG.textSecondary)
        EGButton("다시 시도", actions.retry, role = EGButtonRole.SECONDARY, size = EGButtonSize.SMALL)
      }
    }
    CommentThread.Phase.Loaded -> {
      if (thread.comments.isEmpty()) {
        item(key = "comments-empty") {
          Text(
            "아직 댓글이 없어요. 첫 댓글을 남겨 보세요.",
            style = EGFont.body(14.sp),
            color = EG.textSecondary,
            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
          )
        }
      }
      items(thread.comments, key = { "c${it.commentId}" }) { comment ->
        CommentBlock(comment, thread, postAuthorId, myUserId, actions)
      }
      if (thread.hasNext) {
        item(key = "comments-more") {
          Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            MoreButton("댓글 더 보기", thread.isLoadingMore, actions.loadMore)
          }
        }
      }
    }
  }
}

@Composable
private fun CommentsHeader(count: Int) {
  Row(
    Modifier
      .fillMaxWidth()
      .padding(top = 10.dp)
      .drawBehind {
        val stroke = 2.dp.toPx()
        drawLine(
          EG.lineSoft, Offset(0f, stroke / 2), Offset(size.width, stroke / 2), stroke,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
        )
      }
      .padding(top = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("댓글", style = EGFont.display(20.sp), color = EG.textBody, modifier = Modifier.semantics { heading() })
    Text(
      "$count",
      style = EGFont.body(13.sp, FontWeight.Bold),
      color = EG.greenText,
      modifier = Modifier
        .background(EG.greenTint, CircleShape)
        .padding(horizontal = 10.dp, vertical = 2.dp)
        .semantics { contentDescription = "${count}개" },
    )
  }
}

@Composable
private fun CommentBlock(comment: PostComment, thread: CommentThread, postAuthorId: Long, myUserId: Long?, actions: CommentActions) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (comment.isDeleted) DeletedCommentCard() else CommentCard(comment, thread, postAuthorId, myUserId, actions)
    val hidden = comment.hiddenReplyCount
    if (comment.replies.isNotEmpty() || hidden > 0) {
      // 왼쪽 세로줄로 들여 쓴 답글들
      Row(Modifier.padding(start = 20.dp).height(IntrinsicSize.Min)) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(EG.lineMuted))
        Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          comment.replies.forEach { reply -> ReplyCard(reply, postAuthorId, myUserId, thread, actions) }
          if (hidden > 0) {
            MoreButton("답글 ${hidden}개 더 보기", comment.commentId in thread.loadingReplies) {
              actions.loadMoreReplies(comment.commentId)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CommentCard(comment: PostComment, thread: CommentThread, postAuthorId: Long, myUserId: Long?, actions: CommentActions) {
  val mine = comment.author.userId == myUserId
  val replying = (thread.compose as? Compose.Reply)?.commentId == comment.commentId
  val shape = RoundedCornerShape(18.dp)
  Row(
    Modifier
      .fillMaxWidth()
      .background(if (mine) MineFill else EG.surface, shape)
      .border(2.dp, if (mine) MineLine else EG.lineSoft, shape)
      .padding(12.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    ProfileImage(comment.author.profileImageUrl, 40.dp, Modifier.authorClick(comment.author, actions.openAuthor))
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      NameRow(comment.author, comment.createdAt, comment.isEdited, postAuthorId, small = false, actions.openAuthor)
      BodyText(comment.content.orEmpty())
      Row(Modifier.offset(x = (-8).dp)) {
        ActionButton(if (replying) "답글 다는 중" else "답글 달기", if (replying) EG.green else EG.textSecondary, icon = R.drawable.ic_reply) {
          thread.startReply(comment)
          if (thread.compose != Compose.Comment) actions.focusComposer()
        }
        if (mine) {
          ActionButton("수정", EG.textSecondary) {
            thread.startEdit(comment)
            actions.focusComposer()
          }
          ActionButton("삭제", EG.errorEmphasis) {
            actions.delete(DeleteTarget.Comment(comment.commentId, comment.replyCount > 0))
          }
        } else {
          ActionButton("신고", EG.textSecondary) {
            actions.report(ReportTarget(ReportTarget.Kind.COMMENT, comment.commentId, comment.author.nickname, comment.content.orEmpty()))
          }
        }
      }
    }
  }
}

@Composable
private fun DeletedCommentCard() {
  Row(
    Modifier
      .fillMaxWidth()
      .background(EG.surfaceMuted, RoundedCornerShape(18.dp))
      .dashedBorder(EG.lineMuted, 18.dp)
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    EGIcon(R.drawable.ic_minus_circle, tint = EG.textPlaceholder, size = 16.dp)
    Text("삭제된 댓글이에요", style = EGFont.body(13.sp), color = EG.textPlaceholder)
  }
}

@Composable
private fun ReplyCard(reply: PostReply, postAuthorId: Long, myUserId: Long?, thread: CommentThread, actions: CommentActions) {
  val mine = reply.author.userId == myUserId
  val shape = RoundedCornerShape(16.dp)
  Box {
    // 세로줄에서 카드로 이어지는 짧은 가로줄 (디자인)
    Box(Modifier.offset(x = (-16).dp, y = 20.dp).size(14.dp, 3.dp).background(EG.lineMuted))
    Row(
      Modifier
        .fillMaxWidth()
        .background(if (mine) MineFill else EG.surface, shape)
        .border(2.dp, if (mine) MineLine else EG.lineSoft, shape)
        .padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ProfileImage(reply.author.profileImageUrl, 32.dp, Modifier.authorClick(reply.author, actions.openAuthor))
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        NameRow(reply.author, reply.createdAt, reply.isEdited, postAuthorId, small = true, actions.openAuthor)
        BodyText(reply.content.orEmpty())
        Row(Modifier.offset(x = (-8).dp)) {
          if (mine) {
            ActionButton("수정", EG.textSecondary, height = 28.dp) {
              thread.startEdit(reply)
              actions.focusComposer()
            }
            ActionButton("삭제", EG.errorEmphasis, height = 28.dp) {
              actions.delete(DeleteTarget.Reply(reply.parentCommentId, reply.replyId))
            }
          } else {
            ActionButton("신고", EG.textSecondary, height = 28.dp) {
              actions.report(ReportTarget(ReportTarget.Kind.REPLY, reply.replyId, reply.author.nickname, reply.content.orEmpty()))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun NameRow(
  author: PostAuthor,
  createdAt: java.time.Instant,
  edited: Boolean,
  postAuthorId: Long,
  small: Boolean,
  openAuthor: ((PostAuthor) -> Unit)?,
) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      author.nickname,
      style = EGFont.body(if (small) 13.sp else 14.sp, FontWeight.Bold),
      color = EG.textBody,
      maxLines = 1,
      modifier = Modifier.weight(1f, fill = false).authorClick(author, openAuthor),
    )
    if (author.userId == postAuthorId) {
      Text(
        "작성자",
        style = EGFont.body(if (small) 10.sp else 11.sp, FontWeight.Bold),
        color = EG.textTitle,
        modifier = Modifier.background(EG.buttonPrimary, CircleShape).padding(horizontal = if (small) 7.dp else 8.dp, vertical = 1.dp),
      )
    }
    Text(
      RelativeTime.format(createdAt) + if (edited) " · 수정됨" else "",
      style = EGFont.body(12.sp),
      color = EG.textPlaceholder,
      maxLines = 1,
    )
  }
}

@Composable
private fun BodyText(text: String) {
  SelectionContainer {
    Text(text, style = EGFont.body(14.sp).copy(lineHeight = 20.sp), color = EG.textBody, modifier = Modifier.fillMaxWidth())
  }
}

@Composable
private fun ActionButton(title: String, color: Color, height: Dp = 32.dp, icon: Int? = null, onClick: () -> Unit) {
  Row(
    Modifier
      .heightIn(min = height)
      .clip(RoundedCornerShape(8.dp))
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (icon != null) EGIcon(icon, tint = color, size = 13.dp)
    Text(title, style = EGFont.body(12.sp, FontWeight.Bold), color = color)
  }
}

/** 크림 알약 + 아래 갈색 그림자 ('댓글 더 보기' · '답글 N개 더 보기') */
@Composable
private fun MoreButton(title: String, loading: Boolean, onClick: () -> Unit) {
  Box(Modifier.height(43.dp)) {
    Box(
      Modifier
        .height(40.dp)
        .offset(y = 3.dp)
        .background(EG.outline, CircleShape)
        .padding(horizontal = 18.dp),
      contentAlignment = Alignment.Center,
    ) { Text(title, style = EGFont.body(13.sp, FontWeight.Bold), color = Color.Transparent) }
    Box(
      Modifier
        .height(40.dp)
        .clip(CircleShape)
        .background(EG.surface)
        .border(2.dp, EG.outline, CircleShape)
        .clickable(enabled = !loading, role = Role.Button, onClick = onClick)
        .padding(horizontal = 18.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(title, style = EGFont.body(13.sp, FontWeight.Bold), color = if (loading) Color.Transparent else EG.textSecondary)
      if (loading) CircularProgressIndicator(color = EG.textSecondary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
    }
  }
}

/** 점선 둥근 테두리 */
fun Modifier.dashedBorder(color: Color, radius: Dp, width: Dp = 2.dp): Modifier = drawBehind {
  val stroke = width.toPx()
  drawRoundRect(
    color = color,
    topLeft = Offset(stroke / 2, stroke / 2),
    size = Size(size.width - stroke, size.height - stroke),
    cornerRadius = CornerRadius(radius.toPx()),
    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
  )
}

/** 아래 입력창 — 답글 · 고치기 중이면 위에 띠 (× 로 취소) */
@Composable
fun CommentComposer(thread: CommentThread, focusRequester: FocusRequester, onSend: () -> Unit) {
  Column(
    Modifier
      .fillMaxWidth()
      .background(EG.background)
      .drawBehind { drawRect(EG.lineSoft, size = Size(size.width, 2.dp.toPx())) }
      .navigationBarsPadding()
      .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    val mode = thread.compose
    if (mode != Compose.Comment) {
      Row(
        Modifier.fillMaxWidth().background(EG.greenTint, RoundedCornerShape(14.dp)).padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        EGIcon(if (mode is Compose.Reply) R.drawable.ic_reply else R.drawable.ic_pencil, tint = EG.greenText, size = 14.dp)
        val text = when (mode) {
          is Compose.Reply -> buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(mode.to) }
            append("님에게 답글 남기는 중")
          }
          is Compose.EditComment -> buildAnnotatedString { append("댓글 고치는 중") }
          else -> buildAnnotatedString { append("답글 고치는 중") }
        }
        Text(text, style = EGFont.body(13.sp), color = EG.greenText, maxLines = 1, modifier = Modifier.weight(1f))
        Box(
          Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button) { thread.cancelCompose() }
            .semantics { contentDescription = if (thread.isEditing) "고치기 취소" else "답글 취소" },
          contentAlignment = Alignment.Center,
        ) { EGIcon(R.drawable.ic_close, tint = EG.greenText, size = 13.dp) }
      }
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      val shape = RoundedCornerShape(24.dp)
      val placeholder = when (mode) {
        Compose.Comment -> "댓글을 남겨보세요"
        is Compose.Reply -> "답글을 남겨보세요"
        else -> "고칠 내용을 써 주세요"
      }
      BasicTextField(
        value = thread.draft,
        onValueChange = { thread.draft = it },
        textStyle = EGFont.body(15.sp).copy(color = EG.textTitle),
        cursorBrush = SolidColor(EG.textTitle),
        maxLines = 4,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .background(EG.surfaceMuted, shape)
          .border(2.dp, if (thread.isOverLimit) EG.errorLine else EG.lineMuted, shape)
          .focusRequester(focusRequester)
          .semantics { contentDescription = "댓글 입력" },
        decorationBox = { inner ->
          Box(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
            if (thread.draft.isEmpty()) Text(placeholder, style = EGFont.body(15.sp), color = EG.textPlaceholder)
            inner()
          }
        },
      )
      EGButton(
        onClick = onSend,
        role = EGButtonRole.PRIMARY,
        size = EGButtonSize.MEDIUM,
        enabled = thread.canSend,
      ) {
        if (thread.isSending) CircularProgressIndicator(color = EG.onButtonDisabled, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        else Text(if (thread.isEditing) "저장" else "등록")
      }
    }
    if (thread.draft.length > CommentThread.MAX_LENGTH - 50) {
      Text(
        "${thread.draft.length}/${CommentThread.MAX_LENGTH}",
        style = EGType.caption,
        color = if (thread.isOverLimit) EG.errorText else EG.textSecondary,
        modifier = Modifier.align(Alignment.End),
      )
    }
  }
}

/** 사진 · 닉네임을 누르면 그 사람 프로필 */
private fun Modifier.authorClick(author: PostAuthor, open: ((PostAuthor) -> Unit)?): Modifier =
  if (open == null) this else clickable(onClickLabel = "${author.nickname} 프로필 보기", role = Role.Button) { open(author) }
