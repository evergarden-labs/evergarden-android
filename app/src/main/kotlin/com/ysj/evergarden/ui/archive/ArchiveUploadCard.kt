package com.ysj.evergarden.ui.archive

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.ImageBitmap
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon

/**
 * 사진 올리기 진행 카드 (iOS `ArchiveUploadCard`) — 꾸미기 화면 아래쪽에 떠 있어요.
 * 올리는 중엔 칸 막대, 끝나면 결과와 못 넣은 이유, 실패하면 다시 시도 버튼
 */
@Composable
fun ArchiveUploadCard(upload: ArchiveMediaUpload, onRetry: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
  val shape = RoundedCornerShape(18.dp)
  Box(modifier) {
    // 아래로 3dp 어긋난 그림자 판
    Box(Modifier.matchParentSize().padding(top = 3.dp).background(EG.outline.copy(alpha = 0.18f), shape))
    Column(
      Modifier
        .padding(bottom = 3.dp)
        .fillMaxWidth()
        .background(EG.surface, shape)
        .border(2.dp, EG.outline, shape)
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when (upload.phase) {
          ArchiveMediaUpload.Phase.FINISHED ->
            if (upload.skipped.isEmpty()) {
              EGIcon(R.drawable.ic_check, tint = EG.green, size = 20.dp)
            } else {
              EGIcon(R.drawable.ic_alert, tint = EG.warningLine, size = 20.dp)
            }
          ArchiveMediaUpload.Phase.FAILED -> EGIcon(R.drawable.ic_alert, tint = EG.errorLine, size = 20.dp)
          else -> Image(
            ImageBitmap.imageResource(R.drawable.pixel_icon_archive),
            null,
            Modifier.size(22.dp),
            filterQuality = FilterQuality.None,
          )
        }
        Text(
          upload.statusText,
          style = EGFont.body(14.sp, FontWeight.Bold),
          color = EG.textBody,
          modifier = Modifier.weight(1f),
        )
        if (!upload.isRunning) {
          Box(
            Modifier.size(32.dp).clickable(role = Role.Button, onClick = onClose).semantics { contentDescription = "닫기" },
            contentAlignment = Alignment.Center,
          ) { EGIcon(R.drawable.ic_close, tint = EG.textSecondary, size = 13.dp) }
        }
      }

      if (upload.isRunning) PixelProgressBar(upload.progress)

      // 이유가 같은 건 한 줄로
      val reasons = upload.skipped.groupingBy { it }.eachCount()
      if (!upload.isRunning && reasons.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          reasons.keys.sorted().forEach { reason ->
            val count = reasons[reason] ?: 0
            Text(
              "· $reason${if (count > 1) " (${count}장)" else ""}",
              style = EGFont.body(12.sp),
              color = EG.textSecondary,
            )
          }
        }
      }

      if (upload.phase == ArchiveMediaUpload.Phase.FAILED) {
        EGButton("다시 시도", onRetry, role = EGButtonRole.SECONDARY, size = EGButtonSize.SMALL)
      }
    }
  }
}

/** 칸이 나뉜 픽셀 진행 막대 */
@Composable
private fun PixelProgressBar(value: Double) {
  val cells = 20
  val filled = (value.coerceIn(0.0, 1.0) * cells).toInt()
  Row(
    Modifier
      .fillMaxWidth()
      .background(EG.surfaceInput)
      .border(2.dp, EG.outline)
      .padding(5.dp)
      .semantics(mergeDescendants = true) {
        contentDescription = "올리는 중"
        stateDescription = "${(value * 100).toInt()}퍼센트"
      },
    horizontalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    repeat(cells) { index ->
      Box(
        Modifier
          .weight(1f)
          .height(10.dp)
          .background(if (index < filled) EG.buttonConfirm else EG.surfaceMuted)
          .clearAndSetSemantics {},
      )
    }
  }
}
