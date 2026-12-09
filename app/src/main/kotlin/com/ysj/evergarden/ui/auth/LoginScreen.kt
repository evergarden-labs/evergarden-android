package com.ysj.evergarden.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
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

  BoxWithConstraints(
    Modifier
      .fillMaxSize()
      .egPixelBackground(EGPattern.GARDEN),
  ) {
    // 세로가 짧은 폰(갤럭시 A 시리즈 · 3버튼 내비게이션 · 큰 글씨)에서는 시트 · 요정 · 로고를 조금씩 줄여요
    val compact = maxHeight < COMPACT_HEIGHT
    val metrics = if (compact) LoginMetrics.Compact else LoginMetrics.Regular

    Column(Modifier.fillMaxSize()) {
      // 위: 시트가 차지하고 남은 자리 전부. 정원 그림은 상태 표시줄 뒤부터 시트 아래까지 깔고,
      // 로고는 그 안에서(요정이 걸터앉는 자리를 빼고) 가운데에 둬요
      BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        Image(
          bitmap = ImageBitmap.imageResource(R.drawable.login_garden_hero),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          alignment = Alignment.BottomCenter,
          filterQuality = FilterQuality.None,
          modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight(Alignment.Top, unbounded = true)
            .height(maxHeight + SHEET_CORNER),
        )
        TitleBlock(
          metrics,
          Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = 8.dp, bottom = metrics.mascotOverhang + 8.dp),
        )
      }

      // 아래: 로그인 시트
      LoginSheet(
        metrics = metrics,
        signingIn = signingIn,
        onSignIn = ::signIn,
      )
    }

    EGToastHost(toast, bottomInset = 24.dp)
  }
}

/** 이보다 세로가 짧으면 줄인 배치 (Pixel 8은 약 915dp, 갤럭시 A7은 약 740dp) */
private val COMPACT_HEIGHT = 800.dp

/** 시트 위쪽 둥근 모서리 — 그 뒤로도 정원 그림이 보이게 그림을 이만큼 더 길게 */
private val SHEET_CORNER = 32.dp

/** 화면 높이에 따라 달라지는 크기 */
private enum class LoginMetrics(
  val logo: TextUnit,
  val sheetTop: Dp,
  val buttonGap: Dp,
  val captionTop: Dp,
  val mascotWidth: Dp,
  /** 요정이 시트 위로 튀어나온 높이 */
  val mascotOverhang: Dp,
) {
  Regular(logo = 58.sp, sheetTop = 72.dp, buttonGap = 14.dp, captionTop = 24.dp, mascotWidth = 104.dp, mascotOverhang = 64.dp),
  Compact(logo = 48.sp, sheetTop = 54.dp, buttonGap = 10.dp, captionTop = 16.dp, mascotWidth = 80.dp, mascotOverhang = 48.dp),
}

/** 한국어를 어절 단위로 줄바꿈 ("가능해 / 요."처럼 끊기지 않게, 안드로이드 13부터) */
private val PhraseBreak = LineBreak.Paragraph.copy(wordBreak = LineBreak.WordBreak.Phrase)

/** 어절 줄바꿈은 글의 언어를 알아야 해요 (폰 언어가 영어여도 한국어로) */
private val Korean = LocaleList("ko-KR")

@Composable
private fun TitleBlock(metrics: LoginMetrics, modifier: Modifier = Modifier) {
  Column(
    modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
  ) {
    OutlinedLogo(metrics.logo)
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
private fun OutlinedLogo(size: TextUnit) {
  val style = EGType.logo.copy(fontSize = size, letterSpacing = (-1).sp)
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
  metrics: LoginMetrics,
  signingIn: SocialProvider?,
  onSignIn: (SocialProvider) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(EG.background, RoundedCornerShape(topStart = SHEET_CORNER, topEnd = SHEET_CORNER))
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(top = metrics.sheetTop, start = 28.dp, end = 28.dp, bottom = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        "소셜 계정으로 시작하기",
        style = EGType.pageTitle,
        color = EG.textBody,
        modifier = Modifier.padding(bottom = 6.dp),
      )
      SocialProvider.entries.forEach { provider ->
        Spacer(Modifier.height(metrics.buttonGap))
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
        style = EGType.caption.copy(lineHeight = 20.sp, lineBreak = PhraseBreak, localeList = Korean),
        color = EG.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = metrics.captionTop),
      )
      Text(
        LegalLinks.consentNotice(),
        style = EGType.captionSmall.copy(lineBreak = PhraseBreak, localeList = Korean),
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
        .offset(y = -metrics.mascotOverhang)
        .width(metrics.mascotWidth),
    )
  }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun LoginScreenPreview() {
  EverGardenTheme { LoginScreen() }
}
