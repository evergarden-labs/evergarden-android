package com.ysj.evergarden.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ysj.evergarden.R

/*
 * 확인창 · 아래 시트 · 메뉴 (디자인 '모달 · 시트 · 토스트 틀', iOS `EGDialog.swift` · `EGSheet.swift`)
 */

/**
 * 되돌릴 수 없는 일 앞의 확인창 ('일정을 삭제할까요?').
 * 크림 카드 + 굵은 윤곽선, 버튼은 [취소(보조) · 확인(위험)] 순서
 */
@Composable
fun EGConfirmDialog(
  title: String,
  message: String,
  confirmTitle: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  cancelTitle: String = "취소",
  confirmRole: EGButtonRole = EGButtonRole.DANGER,
) {
  Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    Box(
      Modifier
        .fillMaxSize()
        .background(EG.dimStrong)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
      contentAlignment = Alignment.Center,
    ) {
      val shape = RoundedCornerShape(26.dp)
      Column(
        Modifier
          .padding(horizontal = 32.dp)
          .widthIn(max = 340.dp)
          .fillMaxWidth()
          .background(EG.surface, shape)
          .border(3.dp, EG.outline, shape)
          // 카드 안을 눌러도 닫히지 않게
          .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
          .padding(start = 22.dp, end = 22.dp, top = 26.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(title, style = EGType.sheetTitle, color = EG.textTitle, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text(
          message,
          style = EGType.caption.copy(lineHeight = 19.sp),
          color = EG.textSecondary,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          EGButton(cancelTitle, onDismiss, Modifier.weight(1f), role = EGButtonRole.SECONDARY)
          EGButton(confirmTitle, { onDismiss(); onConfirm() }, Modifier.weight(1f), role = confirmRole)
        }
      }
    }
  }
}

/** 아래에서 올라오는 시트. 제목과 닫기 버튼, 그 아래 [content]가 스크롤돼요 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EGSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = EG.background,
    contentColor = EG.textBody,
    scrimColor = EG.dim,
    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
  ) {
    Column(Modifier.imePadding()) {
      Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(title, style = EGType.sheetTitle, color = EG.textTitle, modifier = Modifier.weight(1f).semantics { heading() })
        EGIconButton(R.drawable.ic_close, "닫기", onDismiss, diameter = 38.dp)
      }
      Column(
        Modifier
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 16.dp)
          .navigationBarsPadding(),
        content = content,
      )
    }
  }
}

/** 메뉴 한 칸 */
data class EGMenuItem(
  val title: String,
  val enabled: Boolean = true,
  val destructive: Boolean = false,
  val onClick: () -> Unit,
)

/** 크림색 팝업 메뉴. [header]가 있으면 맨 위에 작은 제목 */
@Composable
fun EGMenu(expanded: Boolean, onDismiss: () -> Unit, items: List<EGMenuItem>, header: String? = null) {
  DropdownMenu(
    expanded = expanded,
    onDismissRequest = onDismiss,
    containerColor = EG.surface,
    shape = RoundedCornerShape(16.dp),
    border = androidx.compose.foundation.BorderStroke(2.dp, EG.outline),
  ) {
    if (header != null) {
      Text(header, style = EGType.captionSmall, color = EG.textSecondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
      HorizontalDivider(color = EG.divider)
    }
    items.forEach { item ->
      DropdownMenuItem(
        text = {
          Text(
            item.title,
            style = EGFont.body(15.sp, FontWeight.Medium),
            color = if (item.destructive) EG.errorEmphasis else Color.Unspecified,
          )
        },
        enabled = item.enabled,
        colors = MenuDefaults.itemColors(textColor = EG.textBody, disabledTextColor = EG.onButtonDisabled),
        onClick = { onDismiss(); item.onClick() },
      )
    }
  }
}

/** 가로로 늘어놓다 넘치면 다음 줄로 (iOS EGFlowRow) */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun EGFlowRow(modifier: Modifier = Modifier, spacing: androidx.compose.ui.unit.Dp = 6.dp, content: @Composable () -> Unit) {
  androidx.compose.foundation.layout.FlowRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(spacing),
    verticalArrangement = Arrangement.spacedBy(spacing),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) { content() }
}

@Composable
internal fun EGSpacer(height: androidx.compose.ui.unit.Dp) = Spacer(Modifier.size(height))
