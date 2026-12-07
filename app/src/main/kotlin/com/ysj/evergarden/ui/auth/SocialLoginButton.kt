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
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGCapsuleButton
import com.ysj.evergarden.designsystem.EGFont

/**
 * 소셜 로그인 버튼 (로그인 화면 · 계정 안내의 세션 만료에서 같이 써요, iOS `SocialLoginButton.swift`)
 * 공통 버튼 규칙(갈색 테두리 + 단단한 그림자)에 제공자 브랜드 색을 입혀요.
 */
@Composable
fun SocialLoginButton(
  provider: SocialProvider,
  /** 예) "카카오로 시작하기", "카카오로 계속하기" */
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

private val SocialProvider.loginForeground: Color
  get() = when (this) {
    SocialProvider.KAKAO -> Color(0xFF191919)
    SocialProvider.NAVER -> Color(0xFF0B2A16)
    SocialProvider.GOOGLE -> EG.textTitle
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
