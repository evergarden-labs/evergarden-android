package com.ysj.evergarden.ui.auth

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.auth.SocialProvider
import com.ysj.evergarden.designsystem.EGCapsuleButton
import com.ysj.evergarden.designsystem.EGFont

/**
 * 소셜 로그인 버튼 (로그인 화면 · 계정 안내의 세션 만료에서 같이 써요, iOS `SocialLoginButton.swift`)
 * 공통 버튼 규칙(갈색 테두리 + 단단한 그림자)에 제공자 브랜드 색을 입혀요.
 */
@Composable
fun SocialLoginButton(
  provider: SocialProvider,
  /** 보통 [loginLabel] (각 회사 버튼 가이드의 문구) */
  title: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  isLoading: Boolean = false,
  enabled: Boolean = true,
) {
  EGCapsuleButton(
    onClick = onClick,
    fill = provider.loginFill,
    contentColor = provider.loginForeground,
    modifier = modifier.fillMaxWidth(),
    enabled = enabled,
    textStyle = EGFont.body(16.sp, FontWeight.Bold),
    dimWhenDisabled = true,
  ) {
    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
      if (isLoading) {
        CircularProgressIndicator(color = provider.loginForeground, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
      } else {
        Image(
          painter = painterResource(provider.loginIcon),
          contentDescription = null,
          modifier = Modifier.size(provider.loginIconSize),
        )
      }
    }
    Spacer(Modifier.width(10.dp))
    Text(title)
  }
}

/** 지금 화면(Activity). 소셜 SDK가 로그인 창을 이 위에 띄워요 */
@Composable
fun rememberComponentActivity(): ComponentActivity? = LocalActivity.current as? ComponentActivity

private val SocialProvider.loginFill: Color
  get() = when (this) {
    SocialProvider.KAKAO -> Color(0xFFFEE500)
    SocialProvider.NAVER -> Color(0xFF03C75A)
    SocialProvider.GOOGLE -> Color.White
  }

/**
 * 버튼 문구 — 각 회사 버튼 가이드에 있는 문구로 맞춰요
 * - 카카오: "카카오 로그인" (가이드의 완성형 레이블)
 * - 네이버: "네이버 로그인"
 * - 구글: "Sign in with Google"의 한국어 "Google 계정으로 로그인"
 */
val SocialProvider.loginLabel: String
  get() = when (this) {
    SocialProvider.KAKAO -> "카카오 로그인"
    SocialProvider.NAVER -> "네이버 로그인"
    SocialProvider.GOOGLE -> "Google 계정으로 로그인"
  }

/** 글자 색 — 카카오: 검정 85%, 네이버: 흰색, 구글: #1F1F1F (각 가이드 값) */
private val SocialProvider.loginForeground: Color
  get() = when (this) {
    SocialProvider.KAKAO -> Color.Black.copy(alpha = 0.85f)
    SocialProvider.NAVER -> Color.White
    SocialProvider.GOOGLE -> Color(0xFF1F1F1F)
  }

@get:DrawableRes
private val SocialProvider.loginIcon: Int
  get() = when (this) {
    SocialProvider.KAKAO -> R.drawable.login_icon_kakao
    SocialProvider.NAVER -> R.drawable.login_icon_naver
    SocialProvider.GOOGLE -> R.drawable.login_icon_google
  }

private val SocialProvider.loginIconSize: Dp
  get() = when (this) {
    SocialProvider.KAKAO -> 22.dp
    SocialProvider.NAVER -> 18.dp
    SocialProvider.GOOGLE -> 20.dp
  }
