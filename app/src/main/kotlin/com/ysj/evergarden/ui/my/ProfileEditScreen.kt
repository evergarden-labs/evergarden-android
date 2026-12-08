package com.ysj.evergarden.ui.my

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.app.AppSession
import com.ysj.evergarden.auth.MyProfile
import com.ysj.evergarden.auth.NicknameRule
import com.ysj.evergarden.auth.ProfileUpdateBody
import com.ysj.evergarden.auth.UserApi
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.media.ProfilePhotoDraft
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.community.ProfileImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** 프로필 수정에서 저장하고 돌아갈 때 마이 메뉴가 띄울 한 줄 */
internal object ProfileEditResult {
  private var message: String? = null

  fun saved() { message = "프로필을 바꿨어요" }

  fun take(): String? = message.also { message = null }
}

/** 닉네임 확인 상태 (iOS `ProfileEditModel.NicknameCheck`) */
private enum class NicknameCheck {
  /** 지금 쓰는 닉네임 그대로 */
  UNCHANGED,
  /** 바꿨는데 아직 확인 안 함 */
  NEEDS_CHECK,
  CHECKING,
  AVAILABLE,
  TAKEN,
}

private val CameraFill = Color(0xFFF4A9A3)
private val CountColor = Color(0xFF8C7360)
private val DisabledFill = Color(0xFFEADCCB)
private val DisabledText = Color(0xFFA8927C)
private val AccountFill = Color(0xFFF7F0E4)

/**
 * 프로필 수정 (MY-02) — 디자인 캔버스 'ProfileEdit' (iOS `ProfileEditView` · `ProfileEditModel`)
 * 위: 뒤로 + 제목 → 프로필 사진 (사진 바꾸기) → 닉네임 + 중복 확인 → 규칙 안내 → 로그인 계정 (읽기 전용)
 * 아래: 저장 (바뀐 게 있고, 닉네임은 그대로거나 확인을 통과했을 때만)
 * - 지금 내 닉네임으로 중복 확인을 부르면 '사용 중'이 와서, 같은 이름일 땐 부르지 않아요
 * - 사진은 고르면 미리 보여 주고, 저장할 때 올려서 profileMediaId로 보내요 (ADR-068)
 * - 저장 때 409 NICKNAME_DUPLICATED → 다시 '사용 중' (중복 확인은 미리보기라서, ADR-069)
 * - 디자인의 '기본 이미지로'는 서버에 되돌리는 방법이 없어 빼 두었어요
 */
@Composable
fun ProfileEditScreen(original: MyProfile) {
  val context = LocalContext.current
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val toast = rememberEGToastState()
  val photo = remember { ProfilePhotoDraft(context) }
  val signInLabel = remember { AppSession.signInLabel }

  var nickname by remember { mutableStateOf(original.nickname) }
  var check by remember { mutableStateOf(NicknameCheck.UNCHANGED) }
  var isSaving by remember { mutableStateOf(false) }

  val isFormatValid = NicknameRule.isValid(nickname)
  val nicknameChanged = nickname != original.nickname
  val canCheck = isFormatValid && check == NicknameCheck.NEEDS_CHECK && !isSaving
  val canSave = !isSaving && !photo.isLoading && (nicknameChanged || photo.hasPhoto) &&
    (check == NicknameCheck.UNCHANGED || check == NicknameCheck.AVAILABLE)

  // 저장 중에는 뒤로 가지 않아요
  BackHandler(enabled = isSaving) {}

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
  val openPicker = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

  fun checkNickname() {
    if (!canCheck) return
    val target = nickname
    check = NicknameCheck.CHECKING
    scope.launch {
      try {
        val result = Api.client.data(UserApi.nicknameAvailability(target))
        // 확인하는 사이 글자를 바꿨으면 결과를 버려요
        if (nickname == target) check = if (result.available) NicknameCheck.AVAILABLE else NicknameCheck.TAKEN
      } catch (error: CancellationException) {
        throw error
      } catch (error: ApiError) {
        if (nickname == target) {
          check = NicknameCheck.NEEDS_CHECK
          toast.show(error.userMessage)
        }
      }
    }
  }

  fun save() {
    if (!canSave) return
    scope.launch {
      isSaving = true
      try {
        val mediaId = photo.upload()
        val body = ProfileUpdateBody(nickname = nickname.takeIf { nicknameChanged }, profileMediaId = mediaId)
        val saved = Api.client.data(UserApi.updateMyProfile(body))
        AppSession.didUpdateProfile(saved)
        ProfileEditResult.saved()
        backStack.removeLastOrNull()
      } catch (error: CancellationException) {
        throw error
      } catch (error: ApiError) {
        when (error.code) {
          // 확인과 저장 사이에 다른 사람이 먼저 가져갔어요
          ApiErrorCode.NICKNAME_DUPLICATED -> check = NicknameCheck.TAKEN
          // 올린 사진을 서버가 못 쓰면 다음엔 새로 올려요
          ApiErrorCode.MEDIA_NOT_FOUND, ApiErrorCode.NOT_RESOURCE_OWNER, ApiErrorCode.INVALID_MEDIA_FORMAT -> {
            photo.forgetUpload()
            toast.show("사진을 저장하지 못했어요. 다른 사진으로 다시 시도해 주세요.")
          }
          else -> toast.show(error.fieldErrors["nickname"] ?: error.userMessage)
        }
      } catch (failure: ProfilePhotoDraft.Failure) {
        toast.show(failure.message)
      } finally {
        isSaving = false
      }
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .egPixelBackground(EGPattern.MY)
      .windowInsetsPadding(WindowInsets.statusBars)
      .windowInsetsPadding(WindowInsets.navigationBars)
      .imePadding(),
  ) {
    Column(Modifier.fillMaxSize()) {
      ScreenHeader("프로필 수정", onBack = { if (!isSaving) backStack.removeLastOrNull() })
      Column(
        Modifier
          .weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp),
      ) {
        PhotoSection(original, photo, enabled = !isSaving, onPick = openPicker, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 28.dp))
        NicknameSection(
          nickname = nickname,
          onChange = { value ->
            val next = value.take(NicknameRule.MAX_LENGTH)
            if (next != nickname) {
              nickname = next
              check = if (next == original.nickname) NicknameCheck.UNCHANGED else NicknameCheck.NEEDS_CHECK
            }
          },
          check = check,
          isFormatValid = isFormatValid,
          canCheck = canCheck,
          onCheck = ::checkNickname,
          enabled = !isSaving,
        )
        Text(
          "한글·영문·숫자만, 1~20자. 다른 사람이 쓰고 있는 닉네임은 쓸 수 없어요. 바꾼 닉네임은 중복 확인을 해야 저장할 수 있어요.",
          style = EGFont.body(12.sp).copy(lineHeight = 18.sp),
          color = EG.textSecondary,
          modifier = Modifier
            .padding(top = 14.dp)
            .fillMaxWidth()
            .background(EG.surfaceSunken, RoundedCornerShape(12.dp))
            .padding(12.dp),
        )
        if (signInLabel != null) AccountSection(signInLabel, Modifier.padding(top = 24.dp))
      }
      // 저장 중에는 화면이 잠겨 비활성 모양 위에 도는 표시가 떠요
      EGButton(
        onClick = ::save,
        role = EGButtonRole.PRIMARY,
        size = EGButtonSize.LARGE,
        enabled = canSave,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 12.dp),
      ) {
        if (isSaving) {
          CircularProgressIndicator(Modifier.size(22.dp), color = EG.textBody, strokeWidth = 2.dp)
        } else {
          Text("저장")
        }
      }
    }
    EGToastHost(toast, bottomInset = 96.dp)
  }
}

/** 뒤로 + 제목 (마이 메뉴에서 쌓이는 화면들이 같이 써요) */
@Composable
internal fun ScreenHeader(
  title: String,
  onBack: () -> Unit,
  badge: @Composable () -> Unit = {},
  trailing: @Composable () -> Unit = {},
) {
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    EGIconButton(R.drawable.ic_back, "뒤로", onBack)
    Text(title, style = EGFont.display(24.sp), color = EG.textBody, modifier = Modifier.semantics { heading() })
    badge()
    Box(Modifier.weight(1f))
    trailing()
  }
}

@Composable
private fun PhotoSection(original: MyProfile, photo: ProfilePhotoDraft, enabled: Boolean, onPick: () -> Unit, modifier: Modifier = Modifier) {
  Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Box(
      Modifier
        .clickable(enabled = enabled, role = Role.Button, onClickLabel = "프로필 사진 바꾸기", onClick = onPick)
        .semantics { contentDescription = "프로필 사진 바꾸기" },
    ) {
      val preview = photo.preview
      if (preview != null) {
        Image(
          bitmap = preview,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .size(112.dp)
            .clip(CircleShape)
            .background(EG.greenTint)
            .border(3.dp, EG.outline, CircleShape),
        )
      } else {
        Box {
          ProfileImage(original.profileImageUrl, 112.dp, lineWidth = 3.dp)
          if (photo.isLoading) {
            Box(Modifier.matchParentSize().clip(CircleShape).background(Color.Black.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
            }
          }
        }
      }
      Box(
        Modifier
          .align(Alignment.BottomEnd)
          .offset(x = 2.dp, y = 2.dp)
          .size(38.dp)
          .background(CameraFill, CircleShape)
          .border(2.dp, EG.outline, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        EGIcon(R.drawable.ic_camera, tint = EG.textBody, size = 18.dp)
      }
    }
    Text(
      "사진 바꾸기",
      style = EGFont.body(13.sp, FontWeight.Bold),
      color = EG.green,
      modifier = Modifier
        .clickable(enabled = enabled, onClick = onPick)
        .heightIn(min = 32.dp)
        .padding(horizontal = 8.dp, vertical = 6.dp),
    )
  }
}

@Composable
private fun NicknameSection(
  nickname: String,
  onChange: (String) -> Unit,
  check: NicknameCheck,
  isFormatValid: Boolean,
  canCheck: Boolean,
  onCheck: () -> Unit,
  enabled: Boolean,
) {
  val focus = remember { FocusRequester() }
  val hasFormatError = nickname.isNotEmpty() && !isFormatValid
  val (message, messageColor) = when {
    hasFormatError -> "✕ 한글·영문·숫자만 쓸 수 있어요" to EG.errorEmphasis
    check == NicknameCheck.UNCHANGED -> "지금 쓰고 있는 닉네임이에요" to EG.textSecondary
    check == NicknameCheck.AVAILABLE -> "✓ 사용할 수 있는 닉네임이에요" to EG.green
    check == NicknameCheck.TAKEN -> "✕ 이미 쓰이고 있는 닉네임이에요" to EG.errorEmphasis
    nickname.isEmpty() -> "닉네임을 입력해 주세요" to EG.textSecondary
    else -> "닉네임이 바뀌었어요. 중복 확인을 눌러 주세요" to EG.textSecondary
  }
  val border = when {
    hasFormatError || check == NicknameCheck.TAKEN -> EG.badge
    check == NicknameCheck.AVAILABLE -> EG.buttonConfirm
    else -> EG.outline
  }
  val fieldShape = RoundedCornerShape(14.dp)

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("닉네임", style = EGFont.body(13.sp, FontWeight.Bold), color = EG.textBody)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
      Row(
        Modifier
          .weight(1f)
          .height(50.dp)
          .background(Color.White, fieldShape)
          .border(2.dp, border, fieldShape)
          .clickable(indication = null, interactionSource = null) { focus.requestFocus() }
          .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        BasicTextField(
          value = nickname,
          onValueChange = onChange,
          enabled = enabled,
          singleLine = true,
          textStyle = EGFont.body(15.sp).merge(TextStyle(color = EG.textBody)),
          cursorBrush = SolidColor(EG.green),
          keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
          ),
          keyboardActions = KeyboardActions(onDone = { onCheck() }),
          modifier = Modifier
            .weight(1f)
            .focusRequester(focus)
            .semantics { contentDescription = "닉네임" },
        )
        Text(
          "${nickname.length}/${NicknameRule.MAX_LENGTH}",
          style = EGFont.body(12.sp),
          color = CountColor,
          modifier = Modifier.semantics { contentDescription = "${NicknameRule.MAX_LENGTH}자 중 ${nickname.length}자" },
        )
      }
      CheckButton(check, canCheck, onCheck)
    }
    Text(
      message,
      style = EGFont.body(12.sp, FontWeight.Bold),
      color = messageColor,
      modifier = Modifier.padding(horizontal = 4.dp),
    )
  }
}

/** 중복 확인 — 네모난 버튼. 비활성 색은 디자인이 따로 정해 둬서 흐리게 덮지 않아요 */
@Composable
private fun CheckButton(check: NicknameCheck, enabled: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(14.dp)
  if (check == NicknameCheck.AVAILABLE) {
    // 눌리는 버튼이 아니라 결과 표시
    Box(
      Modifier.padding(bottom = 3.dp).height(50.dp).background(EG.greenTint, shape).border(2.dp, EG.buttonConfirm, shape).padding(horizontal = 14.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text("확인 완료", style = EGFont.body(13.sp, FontWeight.Bold), color = EG.greenText)
    }
    return
  }
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  Box {
    if (enabled) Box(Modifier.matchParentSize().padding(top = 3.dp).background(EG.outline, shape))
    Box(
      Modifier
        .padding(bottom = 3.dp)
        .offset(y = if (pressed) 2.dp else 0.dp)
        .height(50.dp)
        .background(if (enabled) EG.buttonConfirm else DisabledFill, shape)
        .border(2.dp, if (enabled) EG.outline else EG.lineMuted, shape)
        .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp),
      contentAlignment = Alignment.Center,
    ) {
      if (check == NicknameCheck.CHECKING) {
        CircularProgressIndicator(Modifier.size(18.dp), color = EG.textBody, strokeWidth = 2.dp)
      } else {
        Text("중복 확인", style = EGFont.body(13.sp, FontWeight.Bold), color = if (enabled) EG.textBody else DisabledText)
      }
    }
  }
}

@Composable
private fun AccountSection(label: String, modifier: Modifier = Modifier) {
  val shape = RoundedCornerShape(14.dp)
  Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("로그인 계정", style = EGFont.body(13.sp, FontWeight.Bold), color = EG.textBody)
    Box(
      Modifier
        .fillMaxWidth()
        .heightIn(min = 50.dp)
        .background(AccountFill, shape)
        .border(2.dp, EG.lineSoft, shape)
        .padding(horizontal = 14.dp),
      contentAlignment = Alignment.CenterStart,
    ) {
      Text("$label 중", style = EGFont.body(15.sp), color = EG.textSecondary)
    }
  }
}
