package com.ysj.evergarden.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.auth.SocialProvider
import com.ysj.evergarden.auth.SocialSignInFlow
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.EverGardenTheme
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import kotlinx.coroutines.launch

/**
 * 로그인 (소셜 전용) · AUTH-01/02 — 디자인 캔버스 '1 인증 · 온보딩 › Main' (iOS `LoginView.swift`)
 * - 처음이면 자동으로 가입돼요 (서버가 isNewUser로 알려줌)
 * - ID · 비밀번호 로그인, 회원가입 폼은 없어요 (ADR-010)
 */
@Composable
fun LoginScreen() {
  val activity = rememberComponentActivity()
  val scope = rememberCoroutineScope()
  val toast = rememberEGToastState()
  /** 지금 로그인 중인 제공자 (그 버튼에 진행 표시, 나머지 버튼은 잠금) */
  var signingIn by remember { mutableStateOf<SocialProvider?>(null) }

  fun signIn(provider: SocialProvider) {
    val host = activity ?: return
    scope.launch {
      signingIn = provider
      try {
        // 성공 → 탭/온보딩, 차단 · 탈퇴 → 계정 안내 화면, 그 밖의 실패 → 토스트
        SocialSignInFlow.signIn(host, provider)?.let(toast::show)
      } finally {
        signingIn = null
      }
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .egPixelBackground(EGPattern.GARDEN),
  ) {
    // 위: 정원 그림 + 로고 (상태 표시줄 뒤까지 그림)
    Image(
      bitmap = ImageBitmap.imageResource(R.drawable.login_garden_hero),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      filterQuality = FilterQuality.None,
      modifier = Modifier
        .fillMaxWidth()
        .height(420.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding()),
    )
    TitleBlock(
      Modifier
        .align(Alignment.TopCenter)
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(top = 52.dp),
    )

    // 아래: 로그인 시트
    LoginSheet(
      signingIn = signingIn,
      onSignIn = ::signIn,
      modifier = Modifier.align(Alignment.BottomCenter),
    )

    EGToastHost(toast, bottomInset = 24.dp)
  }
}

@Composable
private fun TitleBlock(modifier: Modifier = Modifier) {
  Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    OutlinedLogo()
    Text(
      "여행의 추억이 자라는 정원",
      style = EGFont.body(15.sp, FontWeight.Bold),
      color = EG.textTitle,
      modifier = Modifier
        .background(EG.surface.copy(alpha = 0.85f), CircleShape)
        .padding(horizontal = 14.dp, vertical = 6.dp),
    )
  }
}

/** 갈색 외곽선 로고 (시안의 text-shadow 6방향) */
@Composable
private fun OutlinedLogo() {
  val style = EGType.logo.copy(letterSpacing = (-1).sp)
  val offsets = listOf(0 to 3, 3 to 0, -3 to 0, 0 to -3, 3 to 5, -3 to 5)
  Box(Modifier.semantics { heading() }) {
    offsets.forEach { (x, y) ->
      Text("EverGarden", style = style, color = EG.outline, modifier = Modifier.offset(x.dp, y.dp))
    }
    Text("EverGarden", style = style, color = EG.textOnDark)
  }
}

@Composable
private fun LoginSheet(
  signingIn: SocialProvider?,
  onSignIn: (SocialProvider) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(EG.background, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(top = 72.dp, start = 28.dp, end = 28.dp, bottom = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        "소셜 계정으로 시작하기",
        style = EGType.pageTitle,
        color = EG.textBody,
        modifier = Modifier.padding(bottom = 6.dp),
      )
      SocialProvider.entries.forEach { provider ->
        Spacer(Modifier.height(14.dp))
        SocialLoginButton(
          provider = provider,
          title = "${provider.displayName}로 시작하기",
          onClick = { onSignIn(provider) },
          isLoading = signingIn == provider,
          enabled = signingIn == null,
        )
      }
      Text(
        buildAnnotatedString {
          append("처음이라면 자동으로 가입돼요.\n탈퇴 후 30일 안에는 같은 계정으로 ")
          withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("계정 복구") }
          append("가 가능해요.")
        },
        style = EGType.caption.copy(lineHeight = 20.sp),
        color = EG.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 24.dp),
      )
      Text(
        LegalLinks.consentNotice(),
        style = EGType.captionSmall,
        color = EG.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 14.dp),
      )
    }
    // 시트 위에 걸터앉은 마스코트
    Image(
      bitmap = ImageBitmap.imageResource(R.drawable.mascot_fairy),
      contentDescription = null,
      filterQuality = FilterQuality.None,
      modifier = Modifier
        .align(Alignment.TopCenter)
        .offset(y = (-64).dp)
        .width(104.dp),
    )
  }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun LoginScreenPreview() {
  EverGardenTheme { LoginScreen() }
}
