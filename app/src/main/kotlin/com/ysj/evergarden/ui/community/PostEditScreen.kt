package com.ysj.evergarden.ui.community

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.community.CommunityApi
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGBanner
import com.ysj.evergarden.designsystem.EGBannerKind
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGConfirmDialog
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.ui.LocalBackStack
import kotlinx.coroutines.launch

/**
 * 게시물 수정 (COMM-05, iOS `PostEditView.swift`) — 본문만 고쳐요
 * 공유한 코스 · 아카이브와 지역은 바꿀 수 없어요 (ADR-045). 잘못 올렸으면 지우고 다시 올려요
 * 고친 내용이 있는데 뒤로 가면 버릴지 먼저 물어요. 저장하면 상세가 고친 글로 바꿔 끼워요
 */
@Composable
fun PostEditScreen(postId: Long, original: String) {
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()
  val scope = rememberCoroutineScope()
  val focus = remember { FocusRequester() }
  var text by rememberSaveable { mutableStateOf(original) }
  var isSaving by remember { mutableStateOf(false) }
  var askDiscard by remember { mutableStateOf(false) }
  var focused by remember { mutableStateOf(false) }

  val maxLength = PostComposeViewModel.MAX_CONTENT
  val trimmed = text.trim()
  val isChanged = trimmed != original.trim()
  val isOver = text.length > maxLength
  val canSave = isChanged && trimmed.isNotEmpty() && !isOver && !isSaving

  val close = { if (isChanged) askDiscard = true else backStack.removeLastOrNull() }
  BackHandler(enabled = !isSaving) { close() }
  LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

  val save: () -> Unit = save@{
    if (!canSave) return@save
    isSaving = true
    scope.launch {
      try {
        val updated = Api.client.data(CommunityApi.updatePost(postId, trimmed))
        CommunityEvents.rememberEdited(updated)
        backStack.removeLastOrNull()
      } catch (e: ApiError) {
        toast.show(if (e.code == ApiErrorCode.NOT_RESOURCE_OWNER) "내 게시물만 고칠 수 있어요." else e.userMessage)
      } finally {
        isSaving = false
      }
    }
  }

  Box(Modifier.fillMaxSize().egPixelBackground(EGPattern.COMMUNITY)) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).imePadding()) {
      Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        EGIconButton(R.drawable.ic_back, "뒤로", { close() })
        Text(
          "게시물 수정",
          style = EGType.pageTitle,
          color = EG.textBody,
          modifier = Modifier.padding(start = 8.dp).weight(1f).semantics { heading() },
        )
      }
      Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        val shape = RoundedCornerShape(18.dp)
        BasicTextField(
          value = text,
          onValueChange = { text = it },
          textStyle = EGFont.body(15.sp).copy(color = EG.textBody, lineHeight = 22.sp),
          cursorBrush = SolidColor(EG.textTitle),
          minLines = 8,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 220.dp)
            .background(EG.surfaceInput, shape)
            .border(2.dp, if (isOver) EG.errorLine else if (focused) EG.outline else EG.lineMuted, shape)
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = "게시물 본문" },
          decorationBox = { inner ->
            Box(Modifier.padding(14.dp)) {
              if (text.isEmpty()) Text("여행 이야기를 들려주세요", style = EGFont.body(15.sp), color = EG.textPlaceholder)
              inner()
            }
          },
        )
        Row(Modifier.fillMaxWidth()) {
          if (isOver) Text("${maxLength}자까지 쓸 수 있어요", style = EGType.caption, color = EG.errorText)
          Spacer(Modifier.weight(1f))
          Text("${text.length}/$maxLength", style = EGType.caption, color = if (isOver) EG.errorText else EG.textSecondary)
        }
        EGBanner(EGBannerKind.INFO, "공유한 코스 · 아카이브와 지역은 바꿀 수 없어요. 잘못 올렸다면 지우고 다시 올려 주세요.")
      }
      EGButton(
        onClick = save,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp).navigationBarsPadding(),
        role = EGButtonRole.PRIMARY,
        size = EGButtonSize.LARGE,
        enabled = canSave,
      ) {
        if (isSaving) CircularProgressIndicator(color = EG.onButtonDisabled, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        else Text("저장")
      }
    }
    EGToastHost(toast, bottomInset = 96.dp)
  }

  if (askDiscard) {
    EGConfirmDialog(
      title = "고친 내용을 버릴까요?",
      message = "저장하지 않고 나가면 고친 내용이 사라져요.",
      confirmTitle = "버리기",
      onConfirm = { backStack.removeLastOrNull() },
      onDismiss = { askDiscard = false },
    )
  }
}
