package com.ysj.evergarden.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.ysj.evergarden.R
import com.ysj.evergarden.app.AppSession
import com.ysj.evergarden.auth.AccountNotice
import com.ysj.evergarden.auth.AuthService
import com.ysj.evergarden.auth.SocialLoginError
import com.ysj.evergarden.auth.SocialProvider
import com.ysj.evergarden.auth.SocialSignInFlow
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.EverGardenTheme
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.ApiDateCoding
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 계정 안내 · AUTH-05/06/07 — 디자인 캔버스 '1 인증 · 온보딩 › AuthNotice' (iOS `AccountNoticeView.swift`)
 * - 탈퇴 계정 복구 (30일 안): 같은 소셜 계정으로 다시 확인 → POST /auth/restore/{provider}
 * - 복구 기간 지남
 * - 차단 안내: 사유 · 차단 시점 · 해제될 때까지 (ADR-033)
 * - 세션 만료: 다시 로그인
 *
 * ⚠️ 시안과 다른 점: 복구 기간이 지난 계정의 '새로 시작하기' 버튼은 넣지 않았어요.
 *    백엔드는 같은 소셜 계정으로 로그인하면 기존 탈퇴 계정을 찾아 계속 USER_WITHDRAWN으로 막기 때문에,
 *    같은 계정으로는 새로 가입할 수 없어요. 다른 소셜 계정으로 로그인하도록 안내해요.
 */
@Composable
fun AccountNoticeScreen(notice: AccountNotice) {
  val activity = rememberComponentActivity()
  val scope = rememberCoroutineScope()
  val toast = rememberEGToastState()
  var working by remember { mutableStateOf<SocialProvider?>(null) }
  val content = remember(notice) { noticeContent(notice) }

  // 남색 머리 위라 상태 표시줄 글자를 밝게. 떠날 때 원래(어두운 글자)로
  val view = LocalView.current
  DisposableEffect(activity) {
    val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
    controller?.isAppearanceLightStatusBars = false
    onDispose { controller?.isAppearanceLightStatusBars = true }
  }

  fun restore(provider: SocialProvider) {
    val host = activity ?: return
    scope.launch {
      working = provider
      try {
        AppSession.didSignIn(AuthService.restore(host, provider))
      } catch (error: CancellationException) {
        throw error
      } catch (error: SocialLoginError) {
        error.userMessage?.let(toast::show)
      } catch (error: ApiError) {
        // 그사이 30일이 지남
        if (error.code == ApiErrorCode.RESTORE_PERIOD_EXPIRED) AppSession.showNotice(AccountNotice.RestoreExpired)
        else toast.show(error.userMessage)
      } finally {
        working = null
      }
    }
  }

  fun signIn(provider: SocialProvider) {
    val host = activity ?: return
    scope.launch {
      working = provider
      try {
        SocialSignInFlow.signIn(host, provider)?.let(toast::show)
      } finally {
        working = null
      }
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .egPixelBackground(EGPattern.GARDEN),
  ) {
    Column(
      Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState()),
    ) {
      Header(content)
      Card(
        content = content,
        notice = notice,
        working = working,
        onRestore = ::restore,
        onSignIn = ::signIn,
        modifier = Modifier
          .padding(horizontal = 16.dp)
          .offset(y = (-34).dp), // 남색 머리 위로 살짝 겹치게
      )
      Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
    }
    EGToastHost(toast, bottomInset = 24.dp)
  }
}

// 위: 남색 머리

@Composable
private fun Header(content: NoticeContent) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(EG.navy)
      .windowInsetsPadding(WindowInsets.statusBars)
      .padding(start = 30.dp, end = 30.dp, top = 34.dp, bottom = 70.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Image(
      bitmap = ImageBitmap.imageResource(R.drawable.mascot_fairy),
      contentDescription = null,
      filterQuality = FilterQuality.None,
      modifier = Modifier.width(96.dp),
    )
    Text(
      content.title,
      style = EGFont.display(27.sp),
      color = EG.textOnDark,
      textAlign = TextAlign.Center,
      modifier = Modifier.semantics { heading() },
    )
    Text(
      content.subtitle,
      style = EGType.bodyRegular.copy(lineHeight = 22.sp),
      color = EG.onNavySecondary,
      textAlign = TextAlign.Center,
    )
  }
}

// 아래: 안내 카드

@Composable
private fun Card(
  content: NoticeContent,
  notice: AccountNotice,
  working: SocialProvider?,
  onRestore: (SocialProvider) -> Unit,
  onSignIn: (SocialProvider) -> Unit,
  modifier: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(22.dp)
  Column(
    modifier = modifier
      .fillMaxWidth()
      .shadow(10.dp, shape, ambientColor = EG.softShadow, spotColor = EG.softShadow)
      .background(EG.surface, shape)
      .border(2.dp, EG.outline, shape)
      .padding(18.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    content.rows.forEach { row ->
      Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Top) {
        Text(row.label, style = EGType.bodyRegular, color = EG.textSecondary)
        Spacer(Modifier.weight(1f).width(12.dp))
        Text(
          row.value,
          style = EGType.bodyRegular.copy(fontWeight = FontWeight.Bold),
          color = row.color,
          textAlign = TextAlign.End,
        )
      }
    }

    content.note?.let { note ->
      Text(
        note.text,
        style = EGType.captionSmall.copy(lineHeight = 18.sp),
        color = if (note.isWarning) EG.errorText else EG.textSecondary,
        modifier = Modifier
          .fillMaxWidth()
          .background(if (note.isWarning) EG.errorTint else EG.surfaceSunken, RoundedCornerShape(14.dp))
          .padding(horizontal = 12.dp, vertical = 10.dp),
      )
    }

    when (notice) {
      is AccountNotice.Restorable -> EGButton(
        onClick = { onRestore(notice.provider) },
        role = EGButtonRole.CONFIRM,
        size = EGButtonSize.LARGE,
        enabled = working == null,
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 4.dp),
      ) {
        if (working == notice.provider) {
          CircularProgressIndicator(color = EG.onButtonConfirm, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        } else {
          Text("계정 복구하기")
        }
      }

      AccountNotice.SessionExpired -> Column(
        Modifier.padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        SocialProvider.entries.forEach { provider ->
          SocialLoginButton(
            provider = provider,
            title = "${provider.displayName}로 계속하기",
            onClick = { onSignIn(provider) },
            isLoading = working == provider,
            enabled = working == null,
          )
        }
      }

      AccountNotice.RestoreExpired, is AccountNotice.Blocked -> Unit
    }

    Box(
      Modifier
        .fillMaxWidth()
        .heightIn(min = 44.dp)
        .clickable(enabled = working == null, role = Role.Button) { AppSession.showLogin() },
      contentAlignment = Alignment.Center,
    ) {
      Text(content.secondaryTitle, style = EGFont.body(13.sp, FontWeight.Bold), color = EG.textSecondary)
    }
  }
}

// 상황별 문구

private data class NoticeRow(val label: String, val value: String, val color: Color)

private data class NoticeNote(val text: String, val isWarning: Boolean)

private data class NoticeContent(
  val title: String,
  val subtitle: String,
  val rows: List<NoticeRow> = emptyList(),
  val note: NoticeNote? = null,
  val secondaryTitle: String,
)

private fun noticeContent(notice: AccountNotice): NoticeContent = when (notice) {
  is AccountNotice.Restorable -> NoticeContent(
    title = "탈퇴한 계정이에요",
    subtitle = "30일 안이라 다시 되살릴 수 있어요.\n닉네임과 기록이 그대로 돌아와요.",
    rows = buildList {
      notice.until?.let { add(NoticeRow("복구 가능", restorableText(it), EG.green)) }
      add(NoticeRow("확인할 계정", "${notice.provider.displayName} 계정", EG.textTitle))
    },
    note = NoticeNote("종료된 공동 편집은 복구해도 다시 열리지 않아요.", isWarning = false),
    secondaryTitle = "다른 계정으로 로그인",
  )

  AccountNotice.RestoreExpired -> NoticeContent(
    title = "복구 기간이 지났어요",
    subtitle = "탈퇴 후 30일이 지나\n이 계정은 더 이상 쓸 수 없어요.",
    note = NoticeNote(
      "남아 있던 기록은 오늘 밤 모두 지워져요. 내일부터는 같은 소셜 계정으로 새로 시작할 수 있지만, 예전 정원과 기록은 이어지지 않아요.",
      isWarning = true,
    ),
    secondaryTitle = "로그인 화면으로",
  )

  is AccountNotice.Blocked -> NoticeContent(
    title = "이용이 제한된 계정이에요",
    subtitle = "운영 정책 위반으로\n서비스를 이용할 수 없어요.",
    rows = listOf(
      NoticeRow("사유", notice.reason ?: "운영 정책 위반", EG.textTitle),
      NoticeRow("차단된 날", notice.blockedAt?.let { format(it, "yyyy.MM.dd HH:mm") } ?: "-", EG.textTitle),
      NoticeRow("기간", "해제될 때까지", EG.errorEmphasis),
    ),
    secondaryTitle = "로그인 화면으로",
  )

  AccountNotice.SessionExpired -> NoticeContent(
    title = "다시 로그인해 주세요",
    subtitle = "오래 쉬어서 로그인이 풀렸어요.\n다시 로그인하면 이어서 쓸 수 있어요.",
    secondaryTitle = "처음 화면으로",
  )
}

// 날짜 표시 (한국 시간)

/** "2026.12.20까지 · 19일 남음" */
private fun restorableText(until: Instant): String {
  val seconds = Duration.between(Instant.now(), until).seconds
  val days = max(0, ceil(seconds / 86_400.0).toInt())
  return "${format(until, "yyyy.MM.dd")}까지 · ${days}일 남음"
}

private fun format(instant: Instant, pattern: String): String =
  DateTimeFormatter.ofPattern(pattern, Locale.KOREA).format(instant.atZone(ApiDateCoding.zone))

@Preview(widthDp = 390, heightDp = 844, name = "복구 가능")
@Composable
private fun RestorablePreview() {
  EverGardenTheme {
    AccountNoticeScreen(AccountNotice.Restorable(Instant.now().plus(Duration.ofDays(19)), SocialProvider.KAKAO))
  }
}

@Preview(widthDp = 390, heightDp = 844, name = "차단")
@Composable
private fun BlockedPreview() {
  EverGardenTheme { AccountNoticeScreen(AccountNotice.Blocked("스팸·광고 반복 게시", Instant.now())) }
}

@Preview(widthDp = 390, heightDp = 844, name = "세션 만료")
@Composable
private fun SessionExpiredPreview() {
  EverGardenTheme { AccountNoticeScreen(AccountNotice.SessionExpired) }
}
