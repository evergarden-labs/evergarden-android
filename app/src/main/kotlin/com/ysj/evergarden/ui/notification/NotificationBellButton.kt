package com.ysj.evergarden.ui.notification

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.notification.NotificationApi
import com.ysj.evergarden.notification.UnreadNotifications

/** 종 버튼 — 알림으로. 안 읽은 알림이 있으면 오른쪽 위 빨간 숫자 */
@Composable
fun NotificationBellButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
  val unread by UnreadNotifications.count.collectAsState()
  val badge = NotificationApi.badgeText(unread)
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  Box(modifier) {
    Box(Modifier.matchParentSize().padding(top = 3.dp).background(EG.outline, CircleShape))
    Box(
      Modifier
        .padding(bottom = 3.dp)
        .offset(y = if (pressed) 3.dp else 0.dp)
        .size(44.dp)
        .clip(CircleShape)
        .background(EG.surface)
        .border(2.dp, EG.outline, CircleShape)
        .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
        .semantics {
          contentDescription = if (badge != null) "알림, 안 읽은 알림 ${badge}개" else "알림"
        },
      contentAlignment = Alignment.Center,
    ) {
      EGIcon(R.drawable.ic_bell, tint = EG.textBody, size = 21.dp)
    }
    if (badge != null) {
      Text(
        badge,
        style = EGFont.body(11.sp, FontWeight.Bold),
        color = Color.White,
        textAlign = TextAlign.Center,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .offset(x = 4.dp, y = (-4).dp)
          .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
          .background(EG.badge, CircleShape)
          .border(2.dp, EG.surface, CircleShape)
          .padding(horizontal = 5.dp, vertical = 2.dp)
          .clearAndSetSemantics {},
      )
    }
  }
}
