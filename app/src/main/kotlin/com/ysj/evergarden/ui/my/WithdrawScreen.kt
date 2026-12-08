package com.ysj.evergarden.ui.my

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.app.AppSession
import com.ysj.evergarden.auth.MyProfile
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.ui.LocalBackStack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val FinalTint = Color(0xFFFBE1DD)
private val CheckOn = Color(0xFFE07A72)
private val CheckText = Color(0xFF3B2A1E)
private val Divider = Color(0xFFEADCCB)

/** 탈퇴하면 생기는 일. 두꺼운 글씨는 **…** 로 표시해요. 마지막은 되돌릴 수 없는 일이라 붉은 동그라미 */
private val consequences = listOf(
  "바로 로그아웃되고, 30일 동안은 **같은 소셜 계정으로 다시 로그인하면 복구**할 수 있어요.",
  "올린 게시물과 댓글은 30일 동안 남고 작성자가 \"**탈퇴한 사용자**\"로 보여요.",
  "내가 만든 공동 편집 아카이브는 **편집이 종료**되고, 참여자는 계속 보고 복제할 수 있어요.",
  "참여 중이던 남의 아카이브에서는 나가게 돼요.",
  "30일이 지나면 여행·아카이브·사진·타임캡슐·게시물·정원 기록이 **모두 지워지고 더 이상 복구할 수 없어요.**",
)

/** "**굵게**" 부분만 굵게 */
internal fun boldMarked(text: String): AnnotatedString = buildAnnotatedString {
  text.split("**").forEachIndexed { index, part ->
    if (index % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part)
  }
}

/**
 * 회원 탈퇴 (AUTH-04) — 디자인 캔버스 'Withdraw' (iOS `WithdrawView.swift`)
 * 위: 뒤로 + 제목 → 내 정원 한 줄 → '탈퇴하면 이렇게 돼요' 5가지 → '위 내용을 모두 확인했어요'
 * 아래: 그만두기 · 탈퇴하기 (확인에 체크해야 눌려요)
 * 탈퇴하면 기기의 로그인을 지우고 로그인 화면으로 가요. 30일 안에는 같은 소셜 계정으로 복구 (ADR-054)
 */
@Composable
fun WithdrawScreen(profile: MyProfile) {
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val toast = rememberEGToastState()
  var confirmed by remember { mutableStateOf(false) }
  var isWithdrawing by remember { mutableStateOf(false) }

  BackHandler(enabled = isWithdrawing) {}

  fun withdraw() {
    if (!confirmed || isWithdrawing) return
    scope.launch {
      isWithdrawing = true
      try {
        // 성공하면 로그인 화면으로 바뀌어 이 화면은 사라져요
        AppSession.withdraw()
      } catch (error: CancellationException) {
        throw error
      } catch (error: ApiError) {
        toast.show(error.userMessage)
      } catch (_: Exception) {
        toast.show("잠시 문제가 생겼어요. 잠시 후 다시 시도해 주세요.")
      } finally {
        isWithdrawing = false
      }
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .egPixelBackground(EGPattern.MY)
      .windowInsetsPadding(WindowInsets.statusBars)
      .windowInsetsPadding(WindowInsets.navigationBars),
  ) {
    Column(Modifier.fillMaxSize()) {
      ScreenHeader("회원 탈퇴", onBack = { if (!isWithdrawing) backStack.removeLastOrNull() })
      Column(
        Modifier
          .weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        GardenSummary(profile)
        Text(
          "탈퇴하면 이렇게 돼요",
          style = EGFont.body(14.sp, FontWeight.Bold),
          color = EG.textBody,
          modifier = Modifier.padding(top = 6.dp).semantics { heading() },
        )
        Column {
          consequences.forEachIndexed { index, text ->
            ConsequenceRow(index + 1, boldMarked(text), isFinal = index == consequences.lastIndex)
            HorizontalDivider(thickness = 1.dp, color = Divider)
          }
        }
        ConfirmCheck(confirmed, enabled = !isWithdrawing) { confirmed = it }
      }
      Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        EGButton(
          "그만두기",
          { backStack.removeLastOrNull() },
          Modifier.weight(1f),
          role = EGButtonRole.SECONDARY,
          size = EGButtonSize.LARGE,
          enabled = !isWithdrawing,
        )
        EGButton(
          onClick = ::withdraw,
          modifier = Modifier.weight(1f),
          role = EGButtonRole.DANGER,
          size = EGButtonSize.LARGE,
          enabled = confirmed && !isWithdrawing,
        ) {
          if (isWithdrawing) {
            CircularProgressIndicator(Modifier.size(22.dp), color = EG.textSecondary, strokeWidth = 2.dp)
          } else {
            Text("탈퇴하기")
          }
        }
      }
    }
    EGToastHost(toast, bottomInset = 96.dp)
  }
}

/** "**바다정원사**님의 정원에는 식물 14개가 자라고 있어요." — 아직 없으면 기록 개수로 */
@Composable
private fun GardenSummary(profile: MyProfile) {
  val plants = profile.stats?.gardenUnlockedCount ?: 0
  val archives = profile.stats?.archiveCount ?: 0
  val rest = when {
    plants > 0 -> "님의 정원에는 식물 ${plants}개가 자라고 있어요."
    archives > 0 -> "님이 남긴 아카이브 ${archives}개가 정원에 있어요."
    else -> "님의 정원이 첫 기록을 기다리고 있어요."
  }
  val shape = RoundedCornerShape(18.dp)
  Row(
    Modifier
      .fillMaxWidth()
      .background(EG.surface, shape)
      .border(2.dp, EG.lineSoft, shape)
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Image(
      bitmap = ImageBitmap.imageResource(R.drawable.withdraw_sprout),
      contentDescription = null,
      filterQuality = FilterQuality.None,
      modifier = Modifier.size(56.dp),
    )
    Text(
      buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(profile.nickname) }
        append(rest)
      },
      style = EGFont.body(14.sp).copy(lineHeight = 21.sp),
      color = EG.textBody,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun ConsequenceRow(number: Int, text: AnnotatedString, isFinal: Boolean) {
  Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Box(
      Modifier
        .size(24.dp)
        .background(if (isFinal) FinalTint else EG.surfaceSunken, CircleShape)
        .border(2.dp, EG.outline, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Text("$number", style = EGFont.body(12.sp, FontWeight.Bold), color = EG.textBody)
    }
    Text(text, style = EGFont.body(13.sp).copy(lineHeight = 20.sp), color = EG.textBody, modifier = Modifier.weight(1f))
  }
}

@Composable
private fun ConfirmCheck(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
  val shape = RoundedCornerShape(6.dp)
  Row(
    Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
      .padding(horizontal = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      Modifier
        .size(24.dp)
        .background(if (checked) CheckOn else Color.White, shape)
        .border(2.dp, EG.outline, shape),
      contentAlignment = Alignment.Center,
    ) {
      if (checked) EGIcon(R.drawable.ic_check, tint = Color.White, size = 14.dp)
    }
    Text("위 내용을 모두 확인했어요", style = EGFont.body(14.sp, FontWeight.Bold), color = CheckText)
  }
}
