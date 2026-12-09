package com.ysj.evergarden.ui.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.app.AppSession
import com.ysj.evergarden.auth.NicknameRule
import com.ysj.evergarden.auth.UserApi
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.EverGardenTheme
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.media.ProfilePhotoDraft
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 온보딩 · ONB-01/02/03 — 디자인 캔버스 '1 인증 · 온보딩 › Onboarding' (iOS `OnboardingView.swift`)
 * - 닉네임: 한글 · 영문 · 숫자 1~20자, 중복 불가 (ADR-025 · ADR-053)
 * - '중복 확인'을 통과해야 입장할 수 있어요. 글자를 바꾸면 확인이 풀려요
 * - 중복 확인은 미리보기라 저장 때 409 NICKNAME_DUPLICATED가 올 수 있어요 → 다시 '사용 중' 상태로 (ADR-069)
 * - 건너뛰기: 서버가 '여행자####' 닉네임을 정해 줘요 (ADR-050). 고른 사진도 쓰지 않아요
 * - 프로필 사진(선택): 고르면 동그라미에 미리 보여 주고, '정원 입장하기' 때 올려서 profileMediaId로 보내요 (ADR-068)
 */
private enum class NicknameCheck { IDLE, CHECKING, AVAILABLE, TAKEN }

@Composable
fun OnboardingScreen() {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val toast = rememberEGToastState()
  val photo = remember { ProfilePhotoDraft(context) }

  var nickname by remember { mutableStateOf("") }
  var check by remember { mutableStateOf(NicknameCheck.IDLE) }
  var isSubmitting by remember { mutableStateOf(false) }
  var isSkipping by remember { mutableStateOf(false) }
  val busy = isSubmitting || isSkipping

  val isFormatValid = NicknameRule.isValid(nickname)
  val canCheck = isFormatValid && check == NicknameCheck.IDLE

  val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      try {
        photo.pick(uri)
      } catch (failure: ProfilePhotoDraft.Failure) {
        toast.show(failure.message)
      }
    }
  }

  fun checkNickname() {
    if (!canCheck) return
    val target = nickname
    check = NicknameCheck.CHECKING
    scope.launch {
      try {
        val result = Api.client.data(UserApi.nicknameAvailability(target))
        // 확인하는 사이 글자를 바꿨으면 결과를 버림
        if (nickname == target) check = if (result.available) NicknameCheck.AVAILABLE else NicknameCheck.TAKEN
      } catch (error: CancellationException) {
        throw error
      } catch (error: ApiError) {
        if (nickname == target) {
          check = NicknameCheck.IDLE
          toast.show(error.userMessage)
        }
      }
    }
  }

  suspend fun handle(error: ApiError) {
    when (error.code) {
      // 확인과 저장 사이에 다른 사람이 먼저 가져감
      ApiErrorCode.NICKNAME_DUPLICATED -> check = NicknameCheck.TAKEN
      // 올린 사진을 서버가 못 쓰면 다음엔 새로 올림
      ApiErrorCode.MEDIA_NOT_FOUND, ApiErrorCode.NOT_RESOURCE_OWNER, ApiErrorCode.INVALID_MEDIA_FORMAT -> {
        photo.forgetUpload()
        toast.show("사진을 저장하지 못했어요. 다른 사진으로 다시 시도하거나 사진 없이 입장해 주세요.")
      }
      // 다른 기기 등에서 이미 마침 → 내 정보를 다시 받아 그대로 입장
      ApiErrorCode.ONBOARDING_ALREADY_COMPLETED -> runCatching { Api.client.data(UserApi.myProfile()) }
        .getOrNull()?.let(AppSession::didFinishOnboarding)
      else -> toast.show(error.fieldErrors["nickname"] ?: error.userMessage)
    }
  }

  fun submit() {
    if (check != NicknameCheck.AVAILABLE) return
    scope.launch {
      isSubmitting = true
      try {
        val mediaId = photo.upload()
        AppSession.didFinishOnboarding(Api.client.data(UserApi.completeOnboarding(nickname, mediaId)))
      } catch (error: CancellationException) {
        throw error
      } catch (error: ApiError) {
        handle(error)
      } catch (failure: ProfilePhotoDraft.Failure) {
        toast.show(failure.message)
      } finally {
        isSubmitting = false
      }
    }
  }

  fun skip() {
    scope.launch {
      isSkipping = true
      try {
        AppSession.didFinishOnboarding(Api.client.data(UserApi.skipOnboarding()))
      } catch (error: CancellationException) {
        throw error
      } catch (error: ApiError) {
        handle(error)
      } finally {
        isSkipping = false
      }
    }
  }

  BoxWithConstraints(
    Modifier
      .fillMaxSize()
      .background(EG.green),
  ) {
    val screenHeight = maxHeight
    // 아래쪽 정원 그림 — 화면 폭에 맞춰 바닥에 붙이고, 위쪽은 크림색 판(화면의 55%)이 덮어요.
    // 그림 높이 = 화면의 절반 이상: 판의 둥근 아래 모서리까지 덮어 초록 바탕이 비치지 않게
    Image(
      bitmap = ImageBitmap.imageResource(R.drawable.login_garden_hero),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      filterQuality = FilterQuality.None,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .height(max(maxWidth.value, screenHeight.value * 0.5f).dp),
    )

    Column(Modifier.fillMaxSize()) {
      Panel(
        nickname = nickname,
        onNicknameChange = { value ->
          nickname = value.take(NicknameRule.MAX_LENGTH)
          // 글자를 바꾸면 확인 결과가 풀림
          check = NicknameCheck.IDLE
        },
        check = check,
        isFormatValid = isFormatValid,
        canCheck = canCheck && !busy,
        onCheck = ::checkNickname,
        photo = photo,
        onPickPhoto = {
          pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        isSkipping = isSkipping,
        onSkip = ::skip,
        enabled = !busy,
        modifier = Modifier.heightIn(min = screenHeight * 0.55f),
      )
      Spacer(Modifier.weight(1f).heightIn(min = 24.dp))
      BottomActions(
        isSubmitting = isSubmitting,
        enabled = check == NicknameCheck.AVAILABLE && !photo.isLoading && !busy,
        onSubmit = ::submit,
      )
    }

    EGToastHost(toast, bottomInset = 24.dp)
  }
}

// 위: 크림색 판

@Composable
private fun Panel(
  nickname: String,
  onNicknameChange: (String) -> Unit,
  check: NicknameCheck,
  isFormatValid: Boolean,
  canCheck: Boolean,
  onCheck: () -> Unit,
  photo: ProfilePhotoDraft,
  onPickPhoto: () -> Unit,
  isSkipping: Boolean,
  onSkip: () -> Unit,
  enabled: Boolean,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(EG.background, RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
      .windowInsetsPadding(WindowInsets.statusBars)
      .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 32.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        "처음 오셨네요",
        style = EGFont.body(13.sp, FontWeight.Bold),
        color = EG.greenText,
        modifier = Modifier
          .background(EG.greenTint, CircleShape)
          .padding(horizontal = 12.dp, vertical = 5.dp),
      )
      Spacer(Modifier.weight(1f))
      Box(
        Modifier
          .size(width = 72.dp, height = 44.dp)
          .clickable(enabled = enabled, role = Role.Button, onClick = onSkip),
        contentAlignment = Alignment.Center,
      ) {
        if (isSkipping) {
          CircularProgressIndicator(color = EG.textSecondary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        } else {
          Text("건너뛰기", style = EGFont.body(14.sp, FontWeight.Bold), color = EG.textSecondary)
        }
      }
    }

    Text(
      "정원사님의 이름을\n알려주세요",
      style = EGType.screenTitle.copy(lineHeight = 38.sp),
      color = EG.textBody,
      modifier = Modifier.semantics { heading() },
    )

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
      Avatar(photo)
      EGButton(
        onClick = onPickPhoto,
        role = EGButtonRole.SECONDARY,
        size = EGButtonSize.SMALL,
        enabled = enabled && !photo.isLoading,
      ) {
        Image(
          painter = painterResource(R.drawable.ic_camera),
          contentDescription = null,
          colorFilter = ColorFilter.tint(EG.textBody),
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        // 좁은 폰에서는 두 줄로 깨지지 않게 한 줄 안에서 글자를 조금 줄여요
        Text(
          if (photo.hasPhoto) "사진 바꾸기" else "프로필 사진 선택 (선택)",
          style = EGFont.body(14.sp, FontWeight.Bold),
          maxLines = 1,
          autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
        )
      }
    }

    NicknameField(nickname, onNicknameChange, check, isFormatValid, canCheck, onCheck, enabled)
  }
}

@Composable
private fun Avatar(photo: ProfilePhotoDraft) {
  val preview = photo.preview
  Box(
    Modifier
      .size(92.dp)
      .clip(CircleShape)
      .background(EG.surfaceMuted)
      .border(3.dp, EG.outline, CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    if (preview != null) {
      Image(
        bitmap = preview,
        contentDescription = "고른 프로필 사진",
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxSize()
          .clip(CircleShape)
          .border(3.dp, EG.outline, CircleShape),
      )
    } else {
      Image(
        bitmap = ImageBitmap.imageResource(R.drawable.mascot_fairy),
        contentDescription = "기본 프로필 이미지",
        filterQuality = FilterQuality.None,
        modifier = Modifier
          .width(80.dp)
          .offset(y = 14.dp),
      )
      if (photo.isLoading) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        }
      }
    }
  }
}

@Composable
private fun NicknameField(
  nickname: String,
  onNicknameChange: (String) -> Unit,
  check: NicknameCheck,
  isFormatValid: Boolean,
  canCheck: Boolean,
  onCheck: () -> Unit,
  enabled: Boolean,
) {
  val focus = remember { FocusRequester() }
  val hasFormatError = nickname.isNotEmpty() && !isFormatValid
  val border = when {
    hasFormatError || check == NicknameCheck.TAKEN -> EG.errorEmphasis
    check == NicknameCheck.AVAILABLE -> EG.buttonConfirm
    else -> EG.lineMuted
  }
  val (message, messageColor) = when {
    hasFormatError -> "한글·영문·숫자만 쓸 수 있어요 (공백·특수문자, 자음·모음 단독 불가)" to EG.errorEmphasis
    check == NicknameCheck.TAKEN -> "이미 사용 중인 닉네임이에요. 다른 이름을 입력해 주세요" to EG.errorEmphasis
    check == NicknameCheck.AVAILABLE -> "✓ 사용할 수 있는 닉네임이에요" to EG.green
    else -> "한글·영문·숫자 1~20자. 다 쓰면 중복 확인을 눌러 주세요" to EG.textSecondary
  }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("닉네임", style = EGFont.body(15.sp, FontWeight.Bold), color = EG.textBody)

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier
          .weight(1f)
          .height(56.dp)
          .background(EG.surfaceMuted, CircleShape)
          .border(2.dp, border, CircleShape)
          .clickable(indication = null, interactionSource = null) { focus.requestFocus() }
          .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Box(Modifier.weight(1f)) {
          if (nickname.isEmpty()) {
            Text("예) 바다정원사", style = EGFont.body(16.sp), color = EG.textPlaceholder)
          }
          BasicTextField(
            value = nickname,
            onValueChange = onNicknameChange,
            enabled = enabled,
            singleLine = true,
            textStyle = EGFont.body(16.sp).merge(TextStyle(color = EG.textTitle)),
            cursorBrush = SolidColor(EG.green),
            keyboardOptions = KeyboardOptions(
              capitalization = KeyboardCapitalization.None,
              autoCorrectEnabled = false,
              imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onCheck() }),
            modifier = Modifier
              .fillMaxWidth()
              .focusRequester(focus)
              .semantics { contentDescription = "닉네임" },
          )
        }
        Text(
          "${nickname.length}/${NicknameRule.MAX_LENGTH}",
          style = EGType.caption,
          color = EG.textSecondary,
          modifier = Modifier.semantics {
            contentDescription = "${NicknameRule.MAX_LENGTH}자 중 ${nickname.length}자"
          },
        )
      }

      if (check == NicknameCheck.AVAILABLE) {
        Box(
          Modifier
            .height(56.dp)
            .background(EG.greenTint, CircleShape)
            .border(2.dp, EG.buttonConfirm, CircleShape)
            .padding(horizontal = 16.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text("확인 완료", style = EGFont.body(14.sp, FontWeight.Bold), color = EG.greenText)
        }
      } else {
        EGButton(
          onClick = onCheck,
          role = EGButtonRole.CONFIRM,
          size = EGButtonSize.LARGE,
          enabled = canCheck,
          modifier = Modifier.widthIn(min = 96.dp),
        ) {
          if (check == NicknameCheck.CHECKING) {
            CircularProgressIndicator(color = EG.onButtonConfirm, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
          } else {
            Text("중복 확인", style = EGFont.body(14.sp, FontWeight.Bold))
          }
        }
      }
    }

    Text(
      message,
      style = EGFont.body(13.sp, FontWeight.Medium),
      color = messageColor,
      modifier = Modifier.padding(horizontal = 6.dp),
    )
  }
}

// 아래: 입장 버튼

@Composable
private fun BottomActions(isSubmitting: Boolean, enabled: Boolean, onSubmit: () -> Unit) {
  Column(
    Modifier
      .fillMaxWidth()
      .windowInsetsPadding(WindowInsets.navigationBars)
      .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    EGButton(
      onClick = onSubmit,
      role = EGButtonRole.PRIMARY,
      size = EGButtonSize.LARGE,
      enabled = enabled,
      modifier = Modifier.fillMaxWidth(),
    ) {
      if (isSubmitting) {
        CircularProgressIndicator(color = EG.textTitle, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
      } else {
        Text("정원 입장하기", style = EGFont.display(22.sp))
      }
    }
    // 뒤가 하늘 · 구름 그림이라 흰 글씨가 묻혀요 → 반투명 갈색 바탕을 깔아요
    Text(
      "건너뛰면 ‘여행자1234’ 같은 이름이 자동으로 정해져요.\n마이페이지에서 언제든 바꿀 수 있어요.",
      style = EGType.caption.copy(lineHeight = 19.sp),
      color = EG.textOnDark,
      textAlign = TextAlign.Center,
      modifier = Modifier
        .background(EG.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
        .padding(horizontal = 14.dp, vertical = 8.dp),
    )
  }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun OnboardingPreview() {
  EverGardenTheme { OnboardingScreen() }
}
