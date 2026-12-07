package com.ysj.evergarden.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

/**
 * 앱 전체 테마. 디자인이 크림 바탕 하나라 다크 모드 · 기기 색(dynamic color)은 쓰지 않아요 (iOS도 같음).
 * 화면에서는 Material 색 대신 `EG.xxx` · `EGType.xxx`를 바로 쓰고, 여기 연결은 Material 기본 부품
 * (스크롤 효과, 텍스트 선택 등)이 엉뚱한 보라색을 쓰지 않게 하려는 것이에요.
 */
private val colorScheme = lightColorScheme(
  primary = EG.green,
  onPrimary = EG.textOnDark,
  secondary = EG.buttonPrimary,
  onSecondary = EG.textTitle,
  background = EG.background,
  onBackground = EG.textBody,
  surface = EG.surface,
  onSurface = EG.textBody,
  surfaceVariant = EG.surfaceMuted,
  onSurfaceVariant = EG.textSecondary,
  outline = EG.outline,
  outlineVariant = EG.lineSoft,
  error = EG.errorEmphasis,
  onError = EG.onButtonDanger,
)

private val typography = Typography(
  headlineLarge = EGType.screenTitle,
  headlineMedium = EGType.pageTitle,
  titleLarge = EGType.sheetTitle,
  titleMedium = EGType.cardTitle,
  bodyLarge = EGType.bodyLarge,
  bodyMedium = EGType.bodyRegular,
  bodySmall = EGType.caption,
  labelLarge = EGType.label,
  labelMedium = EGType.captionSmall,
  labelSmall = EGType.micro,
)

@Composable
fun EverGardenTheme(content: @Composable () -> Unit) {
  MaterialTheme(colorScheme = colorScheme, typography = typography, content = content)
}
