package com.ysj.evergarden.designsystem

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 버튼 규칙 (디자인 캔버스 '버튼 규칙', iOS `EGButtonStyle.swift`)
 * - 2dp 진한 갈색 테두리 + 아래로 떨어지는 단단한 그림자 (큰 버튼 4dp, 작은 버튼 3dp)
 * - 색으로 역할 구분: 주요(분홍) · 확인/진행(초록) · 보조(크림) · 위험(빨강)
 * - 비활성: 그림자 없음, 바탕 #E8D9C7 · 테두리 #C9B49B
 * - 누르면 그림자 깊이만큼 아래로 눌려요
 */
enum class EGButtonRole { PRIMARY, CONFIRM, SECONDARY, DANGER }

enum class EGButtonSize(val height: Dp, val shadowDepth: Dp, val horizontalPadding: Dp, val textStyle: TextStyle) {
  /** 56 · 화면 맨 아래 주 버튼 */
  LARGE(56.dp, 4.dp, 20.dp, EGFont.display(19.sp)),
  /** 50 · 시트 · 확인창 버튼 */
  MEDIUM(50.dp, 4.dp, 20.dp, EGFont.display(17.sp)),
  /** 44 · 헤더 버튼, 다시 시도 */
  SMALL(44.dp, 3.dp, 16.dp, EGFont.display(16.sp)),
}

/** 바탕 · 글자색을 직접 정하는 캡슐 버튼 (소셜 로그인 버튼처럼 브랜드 색이 필요할 때) */
@Composable
fun EGCapsuleButton(
  onClick: () -> Unit,
  fill: Color,
  contentColor: Color,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  height: Dp = EGButtonSize.LARGE.height,
  shadowDepth: Dp = EGButtonSize.LARGE.shadowDepth,
  horizontalPadding: Dp = EGButtonSize.LARGE.horizontalPadding,
  textStyle: TextStyle = EGButtonSize.LARGE.textStyle,
  /** 비활성일 때 iOS처럼 반투명으로만 (소셜 버튼). false면 공통 비활성 색으로 */
  dimWhenDisabled: Boolean = false,
  content: @Composable RowScope.() -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val press by animateDpAsState(if (pressed && enabled) shadowDepth else 0.dp, tween(80), label = "press")
  val plainDisabled = !enabled && !dimWhenDisabled

  Box(
    // 폭은 글자만큼 (부르는 쪽이 fillMaxWidth를 주면 꽉 차게) — Row 안에서 weight 칸을 빼앗지 않게
    modifier = modifier
      .width(IntrinsicSize.Max)
      .height(height + shadowDepth),
  ) {
    // 단단한 그림자: 원래 자리에서 depth만큼 내려간 갈색 캡슐
    if (!plainDisabled) {
      Box(
        Modifier
          .matchParentSize()
          .padding(top = shadowDepth)
          .background(EG.outline.copy(alpha = if (enabled) 1f else 0.6f), CircleShape),
      )
    }
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(height)
        .offset(y = press)
        .background(
          when {
            plainDisabled -> EG.buttonDisabled
            !enabled -> fill.copy(alpha = 0.6f).compositeOverSurface()
            else -> fill
          },
          CircleShape,
        )
        .border(2.dp, if (plainDisabled) EG.buttonDisabledLine else EG.outline, CircleShape)
        .clickable(
          interactionSource = interaction,
          indication = null,
          enabled = enabled,
          role = Role.Button,
          onClick = onClick,
        )
        .padding(horizontal = horizontalPadding),
      horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      CompositionLocalProvider(
        LocalContentColor provides if (plainDisabled) EG.onButtonDisabled else contentColor,
        LocalTextStyle provides textStyle,
      ) { content() }
    }
  }
}

/** 공통 버튼. 글자만 있으면 [text]를, 진행 표시 등 직접 그리려면 [content]를 써요 */
@Composable
fun EGButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  role: EGButtonRole = EGButtonRole.PRIMARY,
  size: EGButtonSize = EGButtonSize.MEDIUM,
  enabled: Boolean = true,
  content: @Composable RowScope.() -> Unit,
) {
  EGCapsuleButton(
    onClick = onClick,
    fill = role.fill,
    contentColor = role.foreground,
    modifier = modifier,
    enabled = enabled,
    height = size.height,
    shadowDepth = size.shadowDepth,
    horizontalPadding = size.horizontalPadding,
    textStyle = size.textStyle,
    content = content,
  )
}

@Composable
fun EGButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  role: EGButtonRole = EGButtonRole.PRIMARY,
  size: EGButtonSize = EGButtonSize.MEDIUM,
  enabled: Boolean = true,
) {
  EGButton(onClick, modifier, role, size, enabled) {
    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

val EGButtonRole.fill: Color
  get() = when (this) {
    EGButtonRole.PRIMARY -> EG.buttonPrimary
    EGButtonRole.CONFIRM -> EG.buttonConfirm
    EGButtonRole.SECONDARY -> EG.surface
    EGButtonRole.DANGER -> EG.buttonDanger
  }

val EGButtonRole.foreground: Color
  get() = when (this) {
    EGButtonRole.PRIMARY -> EG.textTitle
    EGButtonRole.CONFIRM -> EG.onButtonConfirm
    EGButtonRole.SECONDARY -> EG.textBody
    EGButtonRole.DANGER -> EG.onButtonDanger
  }

/** 반투명 색을 크림 바탕 위에 겹친 불투명 색으로 (그림자가 비쳐 보이지 않게) */
private fun Color.compositeOverSurface(): Color {
  val a = alpha
  val base = EG.background
  return Color(
    red = red * a + base.red * (1 - a),
    green = green * a + base.green * (1 - a),
    blue = blue * a + base.blue * (1 - a),
  )
}
