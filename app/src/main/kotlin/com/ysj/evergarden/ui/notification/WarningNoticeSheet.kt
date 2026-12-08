package com.ysj.evergarden.ui.notification

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGSheet
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.network.ApiDateCoding
import com.ysj.evergarden.notification.AppNotification
import com.ysj.evergarden.notification.NotificationKind
import java.time.format.DateTimeFormatter

/** 백엔드 자동 차단 기준 (AdminReportService.BLOCK_THRESHOLD) */
private const val BLOCK_THRESHOLD = 3
private val ReceivedDate = DateTimeFormatter.ofPattern("yyyy년 M월 d일")

/**
 * 경고 안내 (NOTI-05, iOS `WarningNoticeSheet.swift`) — 알림 화면에서 경고 알림을 누르면 아래에서 올라와요
 * - 사유: 알림 내용 그대로 (자동 경고면 "누적된 신고로…", 관리자 경고면 관리자가 적은 사유)
 * - 받은 날 · 차단 기준(유효 신고 3회, ADR-033)
 * 시안의 '누적 N회'는 내 누적 신고 수를 받을 API가 없어 빼 두었어요
 */
@Composable
fun WarningNoticeSheet(notification: AppNotification, onDismiss: () -> Unit) {
  EGSheet(title = notification.title, onDismiss = onDismiss) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
      KindIcon(NotificationKind.WARNING)
      val shape = RoundedCornerShape(22.dp)
      Column(
        Modifier
          .fillMaxWidth()
          .background(EG.surface, shape)
          .border(2.dp, EG.outline, shape)
          .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        InfoRow("사유", notification.body)
        InfoRow("받은 날", notification.createdAt.atZone(ApiDateCoding.zone).format(ReceivedDate))
        Text(
          "유효한 신고가 ${BLOCK_THRESHOLD}번 쌓이면 이용이 차단돼요. 차단되면 해제될 때까지 로그인할 수 없어요. 커뮤니티 이용 규칙을 지켜 주세요.",
          style = EGType.captionSmall,
          color = EG.errorText,
          modifier = Modifier
            .fillMaxWidth()
            .background(EG.errorTint, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        )
      }
      EGButton("확인", onDismiss, Modifier.fillMaxWidth(), role = EGButtonRole.SECONDARY)
    }
  }
}

@Composable
private fun InfoRow(label: String, value: String) {
  Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
    Text(label, style = EGType.bodyRegular, color = EG.textSecondary)
    Text(
      value,
      style = EGType.bodyRegular.copy(fontWeight = FontWeight.Bold),
      color = EG.textBody,
      textAlign = TextAlign.End,
      modifier = Modifier.weight(1f),
    )
  }
}
