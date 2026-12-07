package com.ysj.evergarden.ui.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.community.CommunityApi
import com.ysj.evergarden.community.ReportBody
import com.ysj.evergarden.community.ReportReason
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGSheet
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import kotlinx.coroutines.launch

/** 무엇을 신고하는지 */
data class ReportTarget(val kind: Kind, val id: Long, val author: String, val excerpt: String) {
  enum class Kind(val title: String, val noun: String) {
    POST("게시물 신고", "글"),
    COMMENT("댓글 신고", "댓글"),
    REPLY("답글 신고", "답글"),
  }

  /** '바다정원사님의 게시물 · 국밥에서 노을까지' · '…님의 댓글 · "좋아요"' */
  val subject: String
    get() = when (kind) {
      Kind.POST -> "${author}님의 게시물 · ${short(excerpt)}"
      Kind.COMMENT -> "${author}님의 댓글 · \"${short(excerpt)}\""
      Kind.REPLY -> "${author}님의 답글 · \"${short(excerpt)}\""
    }

  companion object {
    fun short(text: String): String {
      val line = text.lineSequence().firstOrNull { it.isNotBlank() } ?: text
      return if (line.length > 24) line.take(24) + "…" else line
    }
  }
}

/** 신고 사유 고르기 상태 (iOS `ReportModel`) */
class ReportState(val target: ReportTarget) {
  var reason by mutableStateOf<ReportReason?>(null)
  var detail by mutableStateOf("")
  var isWorking by mutableStateOf(false)
    private set
  /** 이미 신고했어요 — 고르기를 막아요 */
  var alreadyReported by mutableStateOf(false)
    private set
  /** 신고 대상이 그 사이 지워졌어요 */
  var targetGone by mutableStateOf(false)
    private set
  var problem by mutableStateOf<String?>(null)
    private set

  private val trimmedDetail get() = detail.trim()

  val detailProblem: String?
    get() = when {
      reason != ReportReason.ETC -> null
      trimmedDetail.isEmpty() -> "기타를 고르면 설명을 꼭 적어 주세요"
      trimmedDetail.length > MAX_DETAIL -> "${MAX_DETAIL}자까지 쓸 수 있어요"
      else -> null
    }

  val canSubmit get() = reason != null && detailProblem == null && !isWorking && !alreadyReported && !targetGone

  /** 접수되면 true */
  suspend fun submit(): Boolean {
    val reason = reason
    if (!canSubmit || reason == null) return false
    isWorking = true
    problem = null
    val body = ReportBody(reason, if (reason == ReportReason.ETC) trimmedDetail else null)
    return try {
      when (target.kind) {
        ReportTarget.Kind.POST -> Api.client.data(CommunityApi.reportPost(target.id, body))
        ReportTarget.Kind.COMMENT -> Api.client.data(CommunityApi.reportComment(target.id, body))
        ReportTarget.Kind.REPLY -> Api.client.data(CommunityApi.reportReply(target.id, body))
      }
      true
    } catch (e: ApiError) {
      when (e.code) {
        ApiErrorCode.ALREADY_REPORTED -> alreadyReported = true
        ApiErrorCode.POST_NOT_FOUND, ApiErrorCode.COMMENT_NOT_FOUND -> {
          targetGone = true
          problem = "이미 지워진 ${target.kind.noun}이라 신고할 수 없어요."
        }
        else -> problem = e.fieldErrors["detail"] ?: e.userMessage
      }
      false
    } finally {
      isWorking = false
    }
  }

  companion object {
    const val MAX_DETAIL = 200
  }
}

private val RadioFill = Color(0xFFFFFAF2)
private val RowFill = Color(0xFFF7F0E4)
private val RowLine = Color(0xFFE2D3C1)

/**
 * 게시물 · 댓글 · 답글 신고 (COMM-10 · COMM-18, iOS `ReportSheet.swift`)
 * - 무엇을 신고하는지 한 줄 → 사유 고르기 → 기타면 설명(필수, 200자) → 신고하기
 * - 이미 신고한 것(409 ALREADY_REPORTED)이면 노란 안내를 띄우고 고르기를 막아요
 * - 접수되면 시트를 닫고 [onDone] (상세가 토스트를 띄워요)
 */
@Composable
fun ReportSheet(target: ReportTarget, onDismiss: () -> Unit, onDone: () -> Unit) {
  val state = remember(target) { ReportState(target) }
  val scope = rememberCoroutineScope()
  val detailFocus = remember { FocusRequester() }

  EGSheet(target.kind.title, onDismiss) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(target.subject, style = EGFont.body(13.sp), color = EG.textSecondary, maxLines = 2)

      if (state.alreadyReported) {
        val noun = target.kind.noun
        Text(
          buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("이미 신고한 ${noun}이에요.") }
            append(" 같은 ${noun}은 한 번만 신고할 수 있어요. 운영자가 검토하고 있어요.")
          },
          style = EGFont.body(12.sp).copy(lineHeight = 18.sp),
          color = Color(0xFF7A4E0E),
          modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFFFF1C9), RoundedCornerShape(14.dp))
            .border(2.dp, Color(0xFFC98A2E), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        )
      }

      val locked = state.alreadyReported || state.targetGone
      Column(Modifier.alpha(if (state.alreadyReported) 0.45f else 1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ReportReason.entries.forEach { reason ->
          val picked = state.reason == reason
          val shape = RoundedCornerShape(14.dp)
          Row(
            Modifier
              .fillMaxWidth()
              .height(46.dp)
              .clip(shape)
              .background(if (picked) RadioFill else RowFill)
              .border(2.dp, if (picked) EG.outline else RowLine, shape)
              .clickable(enabled = !locked, role = Role.RadioButton) { state.reason = reason }
              .semantics { selected = picked }
              .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(
              Modifier.size(20.dp).background(RadioFill, CircleShape).border(2.dp, EG.outline, CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              if (picked) Box(Modifier.size(10.dp).background(EG.buttonDanger, CircleShape))
            }
            Text(reason.label, style = EGFont.body(14.sp, FontWeight.Bold), color = EG.textTitle)
          }
        }
      }

      if (state.reason == ReportReason.ETC && !state.alreadyReported) {
        LaunchedEffect(Unit) { runCatching { detailFocus.requestFocus() } }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          val shape = RoundedCornerShape(14.dp)
          Column(
            Modifier
              .fillMaxWidth()
              .heightIn(min = 70.dp)
              .background(Color.White, shape)
              .border(2.dp, EG.outline, shape)
              .padding(horizontal = 12.dp, vertical = 10.dp),
          ) {
            BasicTextField(
              value = state.detail,
              onValueChange = { state.detail = it.take(ReportState.MAX_DETAIL) },
              textStyle = EGFont.body(14.sp).copy(color = EG.textTitle),
              cursorBrush = SolidColor(EG.textTitle),
              minLines = 3,
              maxLines = 5,
              modifier = Modifier.fillMaxWidth().focusRequester(detailFocus),
              decorationBox = { inner ->
                Box {
                  if (state.detail.isEmpty()) Text("어떤 점이 문제인지 적어 주세요", style = EGFont.body(14.sp), color = EG.textPlaceholder)
                  inner()
                }
              },
            )
            Text(
              "${state.detail.length}/${ReportState.MAX_DETAIL}",
              style = EGFont.body(12.sp),
              color = EG.textSecondary,
              modifier = Modifier.align(Alignment.End),
            )
          }
          state.detailProblem?.let { Text(it, style = EGFont.body(12.sp), color = Color(0xFFA0521A)) }
        }
      }

      state.problem?.let {
        Row(
          Modifier.fillMaxWidth().background(EG.errorTint, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          EGIcon(R.drawable.ic_alert, tint = EG.errorEmphasis, size = 16.dp)
          Text(it, style = EGFont.body(13.sp), color = EG.textBody)
        }
      }

      EGButton(
        if (state.isWorking) "신고하는 중…" else "신고하기",
        {
          scope.launch {
            if (state.submit()) {
              onDismiss()
              onDone()
            }
          }
        },
        Modifier.fillMaxWidth().padding(top = 2.dp).alpha(if (state.alreadyReported) 0.45f else 1f),
        role = EGButtonRole.PRIMARY,
        size = EGButtonSize.LARGE,
        enabled = state.canSubmit,
      )
      Text(
        "신고한 사람은 상대에게 알려지지 않아요",
        style = EGFont.body(12.sp),
        color = EG.textSecondary,
        modifier = Modifier.align(Alignment.CenterHorizontally),
      )
    }
  }
}
