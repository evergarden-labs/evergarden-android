package com.ysj.evergarden.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.network.ApiError

/*
 * 작은 공통 부품 모음 (iOS DesignSystem의 EGChip · EGBanner · EGCard · EGTextField · EGStatusView)
 */

// 태그 · 칩 (iOS EGChip.swift)

enum class EGTagTone(val fill: Color, val text: Color) {
  /** 초록 — 지역, 완료, 안내 (기본) */
  GREEN(EG.greenTint, EG.greenText),
  /** 빨강 바탕 흰 글자 — D-day 등 */
  ALERT(EG.badge, EG.textOnDark),
  /** 베이지 — 중립 정보 ('아카이브 없음') */
  NEUTRAL(EG.surfaceMuted, EG.textSecondary),
  /** 노랑 — 주의 */
  WARNING(EG.warningTint, EG.warningText),
}

/** 누를 수 없는 작은 꼬리표. [medium]은 화면 위쪽 상태 표시('처음 오셨네요') */
@Composable
fun EGTag(text: String, modifier: Modifier = Modifier, tone: EGTagTone = EGTagTone.GREEN, medium: Boolean = false) {
  Text(
    text,
    style = if (medium) EGFont.body(13.sp, FontWeight.Bold)
    else EGFont.body(12.sp, if (tone == EGTagTone.ALERT) FontWeight.Bold else FontWeight.Medium),
    color = tone.text,
    maxLines = 1,
    modifier = modifier
      .background(tone.fill, CircleShape)
      .padding(horizontal = if (medium) 12.dp else 8.dp, vertical = if (medium) 5.dp else 2.dp),
  )
}

enum class EGChipStyle {
  /** 고른 것 (초록, ✕로 빼기) */
  SELECTED,
  /** 추천 (점선) */
  SUGGESTION,
  /** 거르기 켜짐 */
  FILTER_ON,
  /** 거르기 꺼짐 */
  FILTER_OFF,
}

/** 누를 수 있는 칩. 고른 칩은 [onRemove]로 ✕ 버튼을 붙여요 */
@Composable
fun EGChip(
  title: String,
  modifier: Modifier = Modifier,
  style: EGChipStyle = EGChipStyle.SELECTED,
  onRemove: (() -> Unit)? = null,
  onClick: (() -> Unit)? = null,
) {
  val fill = when (style) {
    EGChipStyle.SELECTED -> EG.greenTint
    EGChipStyle.FILTER_ON -> EG.buttonConfirm
    EGChipStyle.SUGGESTION, EGChipStyle.FILTER_OFF -> EG.surface
  }
  val line = when (style) {
    EGChipStyle.SELECTED -> EG.green
    EGChipStyle.SUGGESTION -> EG.lineDashed
    EGChipStyle.FILTER_ON -> EG.outline
    EGChipStyle.FILTER_OFF -> EG.lineMuted
  }
  val hasRemove = onRemove != null && style == EGChipStyle.SELECTED
  Row(
    modifier = modifier
      .heightIn(min = 34.dp)
      .background(fill, CircleShape)
      .drawBehind {
        val stroke = 2.dp.toPx()
        drawRoundRect(
          color = line,
          topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
          size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
          cornerRadius = CornerRadius(size.height / 2),
          style = Stroke(
            width = stroke,
            pathEffect = if (style == EGChipStyle.SUGGESTION) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null,
          ),
        )
      }
      .let { if (onClick != null) it.clip(CircleShape).clickable(role = Role.Button, onClick = onClick) else it }
      .semantics { selected = style == EGChipStyle.SELECTED || style == EGChipStyle.FILTER_ON }
      .padding(start = 12.dp, end = if (hasRemove) 2.dp else 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      title,
      style = EGFont.body(13.sp, FontWeight.Bold),
      color = if (style == EGChipStyle.SELECTED) EG.greenText else EG.textBody,
      maxLines = 1,
    )
    if (hasRemove) {
      Box(
        Modifier
          .size(width = 30.dp, height = 34.dp)
          .clickable(role = Role.Button, onClick = onRemove!!)
          .semantics { contentDescription = "$title 빼기" },
        contentAlignment = Alignment.Center,
      ) {
        EGIcon(R.drawable.ic_close, tint = EG.green, size = 12.dp)
      }
    }
  }
}

// 배너 (iOS EGBanner.swift)

enum class EGBannerKind(val tint: Color, val line: Color, val text: Color) {
  WARNING(EG.warningTint, EG.warningLine, EG.warningText),
  SUCCESS(EG.successTint, EG.successLine, EG.successText),
  INFO(EG.infoTint, EG.infoLine, EG.infoText),
  ERROR(EG.errorTint, EG.errorLine, EG.errorText),
}

/** 화면 안에 머무는 안내 띠 (앞에 굵은 [title]을 붙일 수 있어요) */
@Composable
fun EGBanner(kind: EGBannerKind, message: String, modifier: Modifier = Modifier, title: String? = null) {
  val shape = RoundedCornerShape(14.dp)
  Text(
    buildAnnotatedString {
      if (title != null) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("$title ") }
      append(message)
    },
    style = EGType.captionSmall.copy(lineHeight = 18.sp),
    color = kind.text,
    modifier = modifier
      .fillMaxWidth()
      .background(kind.tint, shape)
      .border(2.dp, kind.line, shape)
      .padding(horizontal = 12.dp, vertical = 10.dp),
  )
}

// 카드 (iOS EGCard.swift) — 버튼이 아니라 '표면'이라 그림자가 없어요

enum class EGCardStyle(val fill: Color, val line: Color) {
  /** 크림 바탕 + 연한 테두리 */
  STANDARD(EG.surface, EG.lineSoft),
  /** 크림 바탕 + 진한 갈색 테두리 (다가오는 여행) */
  EMPHASIZED(EG.surface, EG.outline),
  /** 가라앉은 바탕 + 흐린 테두리 (지난 여행) */
  MUTED(EG.surfaceSunken, EG.lineMuted),
}

fun Modifier.egCard(style: EGCardStyle = EGCardStyle.STANDARD, padding: Dp = 12.dp, radius: Dp = 18.dp): Modifier {
  val shape = RoundedCornerShape(radius)
  return this
    .background(style.fill, shape)
    .border(2.dp, style.line, shape)
    .clip(shape)
    .padding(padding)
}

/** 카드를 눌러 들어갈 때 — 눌린 동안 살짝 흐려지기만 해요 (iOS `.egCard` 버튼 스타일) */
@Composable
fun Modifier.egCardClickable(onClick: () -> Unit): Modifier {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  return this
    .alpha(if (pressed) 0.75f else 1f)
    .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
}

// 아이콘

/** res/drawable의 선 아이콘을 원하는 색으로 */
@Composable
fun EGIcon(@DrawableRes id: Int, modifier: Modifier = Modifier, tint: Color = EG.textBody, size: Dp = 20.dp) {
  Image(
    painter = painterResource(id),
    contentDescription = null,
    colorFilter = ColorFilter.tint(tint),
    modifier = modifier.size(size),
  )
}

/** 동그란 아이콘 버튼 (뒤로 · 공유 · 연필) — 공통 버튼처럼 테두리 + 단단한 그림자 (iOS EGIconButtonStyle) */
@Composable
fun EGIconButton(
  @DrawableRes icon: Int,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  diameter: Dp = 44.dp,
  enabled: Boolean = true,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val depth = 3.dp
  Box(modifier.size(diameter, diameter + depth)) {
    if (enabled) Box(Modifier.offset(y = depth).size(diameter).background(EG.outline, CircleShape))
    Box(
      Modifier
        .offset(y = if (pressed && enabled) depth else 0.dp)
        .size(diameter)
        .background(if (enabled) EG.surface else EG.buttonDisabled, CircleShape)
        .border(2.dp, if (enabled) EG.outline else EG.buttonDisabledLine, CircleShape)
        .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { this.contentDescription = contentDescription },
      contentAlignment = Alignment.Center,
    ) {
      EGIcon(icon, tint = if (enabled) EG.textBody else EG.onButtonDisabled, size = diameter * 0.42f)
    }
  }
}

// 입력칸 (iOS EGTextField.swift)

sealed interface EGFieldMessage {
  data class Hint(val text: String) : EGFieldMessage
  data class Error(val text: String) : EGFieldMessage
  data class Success(val text: String) : EGFieldMessage
}

@Composable
fun EGTextField(
  label: String?,
  value: String,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  placeholder: String = "",
  message: EGFieldMessage? = null,
  maxLength: Int? = null,
  enabled: Boolean = true,
) {
  val shape = RoundedCornerShape(14.dp)
  val isError = message is EGFieldMessage.Error
  Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (label != null) Text(label, style = EGType.label, color = EG.textBody)
    Row(
      Modifier
        .fillMaxWidth()
        .heightIn(min = 50.dp)
        .background(if (isError) EG.errorInput else EG.surfaceInput, shape)
        .border(
          2.dp,
          when (message) {
            is EGFieldMessage.Error -> EG.errorLine
            is EGFieldMessage.Success -> EG.buttonConfirm
            else -> EG.outline
          },
          shape,
        )
        .padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(Modifier.weight(1f)) {
        if (value.isEmpty()) Text(placeholder, style = EGFont.body(15.sp), color = EG.textPlaceholder)
        BasicTextField(
          value = value,
          onValueChange = { onValueChange(if (maxLength != null) it.take(maxLength) else it) },
          enabled = enabled,
          singleLine = true,
          textStyle = EGFont.body(15.sp).merge(TextStyle(color = EG.textTitle)),
          cursorBrush = SolidColor(EG.green),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
          modifier = Modifier
            .fillMaxWidth()
            .semantics { if (label != null) contentDescription = label },
        )
      }
      if (maxLength != null) {
        Text("${value.length}/$maxLength", style = EGType.caption, color = EG.textSecondary)
      }
    }
    when (message) {
      is EGFieldMessage.Hint -> Text(message.text, style = EGType.captionSmall, color = EG.textSecondary, modifier = Modifier.padding(horizontal = 4.dp))
      is EGFieldMessage.Error -> Text("✕ ${message.text}", style = EGFont.body(12.sp, FontWeight.Bold), color = EG.errorEmphasis, modifier = Modifier.padding(horizontal = 4.dp))
      is EGFieldMessage.Success -> Text("✓ ${message.text}", style = EGFont.body(13.sp, FontWeight.Medium), color = EG.green, modifier = Modifier.padding(horizontal = 4.dp))
      null -> Unit
    }
  }
}

/** 돋보기가 붙은 검색칸. 글자가 있으면 ✕로 지워요 */
@Composable
fun EGSearchField(
  value: String,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  placeholder: String = "검색",
  onSubmit: () -> Unit = {},
) {
  val shape = RoundedCornerShape(14.dp)
  Row(
    modifier
      .fillMaxWidth()
      .heightIn(min = 46.dp)
      .background(EG.surfaceInput, shape)
      .border(2.dp, EG.lineMuted, shape)
      .padding(start = 12.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    EGIcon(R.drawable.ic_search, tint = EG.textSecondary, size = 18.dp)
    Box(Modifier.weight(1f)) {
      if (value.isEmpty()) Text(placeholder, style = EGFont.body(14.sp), color = EG.textPlaceholder)
      BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = EGFont.body(14.sp).merge(TextStyle(color = EG.textTitle)),
        cursorBrush = SolidColor(EG.green),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        modifier = Modifier
          .fillMaxWidth()
          .semantics { contentDescription = placeholder },
      )
    }
    if (value.isNotEmpty()) {
      Box(
        Modifier
          .size(38.dp)
          .clickable(role = Role.Button) { onValueChange("") }
          .semantics { contentDescription = "검색어 지우기" },
        contentAlignment = Alignment.Center,
      ) { EGIcon(R.drawable.ic_close, tint = EG.textSecondary, size = 14.dp) }
    } else {
      Spacer(Modifier.size(8.dp))
    }
  }
}

// 화면 전체 상태 (iOS EGStatusView.swift)

/** 배경을 가리지 않는 작은 오류 카드 — 정원처럼 그림이 바탕인 화면의 아래쪽에 띄워요 */
@Composable
fun EGErrorBanner(error: ApiError, modifier: Modifier = Modifier, retry: (() -> Unit)? = null) {
  val content = errorContent(error)
  Row(
    modifier
      .fillMaxWidth()
      .background(EG.surface, RoundedCornerShape(20.dp))
      .border(2.dp, EG.outline, RoundedCornerShape(20.dp))
      .padding(horizontal = 14.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      Modifier.size(40.dp).background(content.tint, CircleShape).border(2.dp, EG.outline, CircleShape),
      contentAlignment = Alignment.Center,
    ) { EGIcon(R.drawable.ic_alert, tint = EG.textTitle, size = 18.dp) }
    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(content.title, style = EGFont.body(15.sp, FontWeight.Bold), color = EG.textTitle)
      // 인터넷 끊김은 카드에 맞게 짧게
      val message = if (error.kind == ApiError.Kind.NETWORK) "와이파이나 데이터를 확인해 주세요." else content.message.replace("\n", " ")
      Text(message, style = EGFont.body(12.sp), color = EG.textSecondary)
    }
    if (content.canRetry && retry != null) {
      EGButton("다시 시도", retry, role = EGButtonRole.PRIMARY, size = EGButtonSize.SMALL)
    }
  }
}

/** 처음 불러오는 중 */
@Composable
fun EGLoadingView(modifier: Modifier = Modifier) {
  Box(modifier.fillMaxSize().semantics { contentDescription = "불러오는 중" }, contentAlignment = Alignment.Center) {
    CircularProgressIndicator(color = EG.textSecondary, strokeWidth = 3.dp)
  }
}

private data class ErrorContent(val tint: Color, val title: String, val message: String, val canRetry: Boolean)

private fun errorContent(error: ApiError): ErrorContent {
  return when (error.kind) {
    ApiError.Kind.NETWORK -> ErrorContent(EG.infoTint, "인터넷 연결이 끊겼어요", "와이파이나 데이터를 확인하고\n다시 시도해 주세요.", true)
    ApiError.Kind.EXTERNAL_UNAVAILABLE -> ErrorContent(EG.warningTint, "관광 정보를 잠깐 못 불러와요", "한국관광공사 서비스가\n응답하지 않아요.", true)
    ApiError.Kind.NOT_FOUND -> ErrorContent(EG.surfaceSunken, "찾을 수 없어요", "삭제됐거나 없는 페이지예요.", false)
    ApiError.Kind.FORBIDDEN -> ErrorContent(EG.surfaceSunken, "볼 수 없는 페이지예요", "다른 사람의 비공개 기록이거나\n권한이 없어요.", false)
    else -> ErrorContent(
      EG.errorTint,
      "잠시 문제가 생겼어요",
      (error as? ApiError.Server)?.error?.message ?: "저희 쪽 문제예요. 잠시 후\n다시 시도해 주세요.",
      true,
    )
  }
}

/** API 오류 종류에 맞는 그림 · 문구 · 버튼 */
@Composable
fun EGErrorStateView(error: ApiError, modifier: Modifier = Modifier, retry: (() -> Unit)? = null, back: (() -> Unit)? = null) {
  val content = errorContent(error)
  EGStateLayout(content.tint, content.title, content.message, grayMascot = true, modifier = modifier) {
    if (content.canRetry && retry != null) {
      EGButton("다시 시도", retry, Modifier.fillMaxWidth(), size = EGButtonSize.SMALL)
    } else if (back != null) {
      EGButton("이전 화면으로", back, Modifier.fillMaxWidth(), size = EGButtonSize.SMALL)
    }
  }
}

/**
 * 스크롤 목록이 비었을 때 빈 화면을 헤더 아래 이만큼 띄워서 위쪽에 둬요.
 * (높이를 크게 잡고 가운데 정렬하면 화면 아래로 내려가 보여요)
 */
val EGEmptyStateTop = 56.dp

/** 목록이 비었을 때 */
@Composable
fun EGEmptyStateView(title: String, message: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
  EGStateLayout(EG.greenTint, title, message, grayMascot = false, modifier = modifier, actions = actions)
}

@Composable
private fun EGStateLayout(
  tint: Color,
  title: String,
  message: String,
  grayMascot: Boolean,
  modifier: Modifier = Modifier,
  actions: @Composable () -> Unit,
) {
  Box(modifier.fillMaxSize().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
    Column(
      Modifier.widthIn(max = 260.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      val shape = RoundedCornerShape(26.dp)
      Box(
        Modifier
          .size(86.dp)
          .background(tint, shape)
          .border(2.dp, EG.outline, shape),
        contentAlignment = Alignment.Center,
      ) {
        Image(
          bitmap = ImageBitmap.imageResource(R.drawable.mascot_fairy),
          contentDescription = null,
          filterQuality = FilterQuality.None,
          colorFilter = if (grayMascot) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.3f) }) else null,
          modifier = Modifier.size(64.dp),
        )
      }
      Text(title, style = EGFont.display(19.sp), color = EG.textTitle, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
      Text(message, style = EGType.captionSmall.copy(lineHeight = 18.sp), color = EG.textSecondary, textAlign = TextAlign.Center)
      Box(Modifier.padding(top = 6.dp)) { actions() }
    }
  }
}

/** 한 줄 말줄임 텍스트 (자주 써서 짧게) */
@Composable
fun EGLineText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
  Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}
