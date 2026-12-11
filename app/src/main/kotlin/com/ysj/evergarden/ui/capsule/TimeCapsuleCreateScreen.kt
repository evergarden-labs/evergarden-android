package com.ysj.evergarden.ui.capsule

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.ysj.evergarden.R
import com.ysj.evergarden.app.AppSession
import com.ysj.evergarden.archive.MediaLimit
import com.ysj.evergarden.capsule.CapsuleArt
import com.ysj.evergarden.capsule.CapsulePlace
import com.ysj.evergarden.capsule.CapsuleReply
import com.ysj.evergarden.capsule.CapsuleText
import com.ysj.evergarden.capsule.CapsuleUnlockType
import com.ysj.evergarden.capsule.TimeCapsuleApi
import com.ysj.evergarden.capsule.TimeCapsuleCreateBody
import com.ysj.evergarden.capsule.TimeCapsuleDetail
import com.ysj.evergarden.community.PostAuthor
import com.ysj.evergarden.community.PublicProfile
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGCapsuleButton
import com.ysj.evergarden.designsystem.EGConfirmDialog
import com.ysj.evergarden.designsystem.EGFieldMessage
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGTextField
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.MainTabs
import com.ysj.evergarden.ui.TimeCapsuleDetailKey
import com.ysj.evergarden.ui.archive.ArchiveMediaUpload
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 타임캡슐 만들기 상태 (iOS `TimeCapsuleCreateModel`, TC-01)
 * - 제목(60자) · 누구에게(나 / 다른 사람 한 명 — 닉네임이 정확히 같은 사람을 찾아요) · 담을 사진(최대 20장) · 편지(5000자)
 * - 언제 열릴까요? 날짜(오늘보다 뒤) 또는 장소(반경 100m · 300m · 1km) — 하나만
 * - '봉인하고 묻기': 사진을 먼저 올리고(아카이브와 같은 방법) → POST /time-capsules
 * 사진은 봉인할 때 올려요. 고르기만 하고 나가면 서버에 아무것도 남지 않아요
 */
class TimeCapsuleCreateViewModel(context: Context, reply: CapsuleReply?) : ViewModel() {
  var title by mutableStateOf("")
  var content by mutableStateOf("")
  /** 고른 순서 그대로 */
  var photos by mutableStateOf<List<Uri>>(emptyList())
    private set
  var unlockType by mutableStateOf(CapsuleUnlockType.DATE)
  /** 기본은 고를 수 있는 가장 가까운 날(내일) — 오늘은 서버가 받지 않아요 */
  var unlockDate by mutableStateOf(CapsuleText.today().plusDays(1))
  var place by mutableStateOf<CapsulePlace?>(null)
  var radius by mutableStateOf(300)
  /** '다른 사람에게'를 골랐는지 (아니면 나에게) */
  var sendsToOther by mutableStateOf(false)
  /** 고른 받는 사람 — '다른 사람에게'인데 null이면 아직 안 고른 것 */
  var recipient by mutableStateOf<PostAuthor?>(null)
    private set
  var recipientQuery by mutableStateOf("")
    private set
  var searchResults by mutableStateOf<List<PublicProfile>>(emptyList())
    private set
  /** 마지막으로 찾아본 닉네임 (못 찾았을 때 안내용) */
  var searchedNickname by mutableStateOf<String?>(null)
    private set
  var isSearching by mutableStateOf(false)
    private set
  /** 내 id — 검색 결과에서 나를 고르지 않게 */
  var myUserId: Long? = null
  var isSubmitting by mutableStateOf(false)
    private set
  /** 봉인 버튼을 한 번 눌렀으면 빈칸을 빨갛게 */
  var triedSubmit by mutableStateOf(false)
    private set
  /** 서버가 돌려준 칸별 오류 */
  var serverFieldErrors by mutableStateOf<Map<String, String>>(emptyMap())
    private set
  /** 짧게 알릴 문장 (토스트) */
  var notice by mutableStateOf<String?>(null)

  val upload = ArchiveMediaUpload(context)
  private var searchJob: Job? = null

  init {
    // 답장 · 미리 정해진 받는 사람
    if (reply != null) {
      title = "${reply.title}에 보내는 답장".take(TITLE_LIMIT)
      reply.to?.let {
        sendsToOther = true
        recipient = it
      }
    }
  }

  private val trimmedTitle get() = title.trim()
  private val trimmedContent get() = content.trim()
  val trimmedRecipientQuery get() = recipientQuery.trim()

  /** 실제로 다른 사람에게 보내는지 */
  val isToOther get() = sendsToOther && recipient != null

  /** 편지 칸 이름 — "미래의 나에게" · 다른 사람을 고르면 "미래의 너에게", 찾은 뒤엔 "바다정원사에게" */
  val letterTitle: String
    get() {
      val to = recipient
      return when {
        !sendsToOther -> "미래의 나에게"
        to == null -> "미래의 너에게"
        else -> "${to.nickname}에게"
      }
    }

  /** 내일부터 고를 수 있어요 */
  val earliestDate: LocalDate get() = CapsuleText.today().plusDays(1)

  val titleError: String?
    get() = serverFieldErrors["title"] ?: if (triedSubmit && trimmedTitle.isEmpty()) "제목을 적어 주세요" else null

  val contentError: String?
    get() = serverFieldErrors["content"] ?: if (triedSubmit && trimmedContent.isEmpty()) "$letterTitle 남길 글을 적어 주세요" else null

  val recipientError: String?
    get() = serverFieldErrors["recipientUserId"] ?: if (triedSubmit && sendsToOther && recipient == null) "받을 사람을 골라 주세요" else null

  val conditionError: String?
    get() {
      (serverFieldErrors["unlockDate"] ?: serverFieldErrors["unlockLat"] ?: serverFieldErrors["unlockRadiusMeters"])?.let { return it }
      if (!triedSubmit) return null
      return when (unlockType) {
        CapsuleUnlockType.DATE -> if (unlockDate > CapsuleText.today()) null else "오늘보다 뒤의 날짜를 골라 주세요"
        CapsuleUnlockType.LOCATION -> if (place == null) "열릴 장소를 골라 주세요" else null
      }
    }

  private val isValid: Boolean
    get() = trimmedTitle.isNotEmpty() && trimmedContent.isNotEmpty() && trimmedContent.length <= CONTENT_LIMIT &&
      (if (unlockType == CapsuleUnlockType.DATE) unlockDate > CapsuleText.today() else place != null) &&
      (!sendsToOther || recipient != null)

  /** 쓰다 만 게 있으면 나갈 때 물어봐요 */
  val hasDraft get() = trimmedTitle.isNotEmpty() || trimmedContent.isNotEmpty() || photos.isNotEmpty() || place != null

  fun clearServerError(field: String) {
    if (field in serverFieldErrors) serverFieldErrors = serverFieldErrors - field
  }

  // 사진

  fun addPhotos(uris: List<Uri>) {
    photos = (photos + uris.filterNot { it in photos }).take(PHOTO_LIMIT)
  }

  fun removePhoto(uri: Uri) { photos = photos - uri }

  // 받는 사람

  fun choose(profile: PublicProfile) {
    if (isMe(profile.userId)) return
    recipient = PostAuthor(profile.userId, profile.nickname, profile.profileImageUrl)
    clearServerError("recipientUserId")
  }

  /** 고른 사람을 지우고 다시 찾기 */
  fun clearRecipient() {
    recipient = null
    recipientQuery = ""
    searchResults = emptyList()
    searchedNickname = null
  }

  fun isMe(userId: Long) = userId == myUserId

  /** 글자를 멈추고 잠깐 뒤에 찾아요 (정확히 같은 닉네임만 나와서 글자마다 찾을 필요 없음) */
  fun updateQuery(text: String, now: Boolean = false) {
    recipientQuery = text
    searchJob?.cancel()
    searchJob = viewModelScope.launch {
      if (!now) delay(450)
      searchRecipient()
    }
  }

  private suspend fun searchRecipient() {
    val nickname = trimmedRecipientQuery
    if (nickname.isEmpty()) {
      searchResults = emptyList()
      searchedNickname = null
      return
    }
    isSearching = true
    try {
      val found = Api.client.data(TimeCapsuleApi.searchUsers(nickname))
      if (nickname != trimmedRecipientQuery) return
      searchResults = found
      searchedNickname = nickname
    } catch (e: ApiError) {
      notice = e.userMessage
    } finally {
      isSearching = false
    }
  }

  // 봉인

  /** 만든 캡슐 (실패하면 null — 이유는 notice · 칸 오류에) */
  suspend fun submit(): TimeCapsuleDetail? {
    if (isSubmitting) return null
    triedSubmit = true
    serverFieldErrors = emptyMap()
    if (!isValid) {
      notice = "빈칸을 채워 주세요"
      return null
    }
    isSubmitting = true
    try {
      // 1. 사진 올리기
      var mediaIds = emptyList<Long>()
      if (photos.isNotEmpty()) {
        mediaIds = upload.upload(photos)
        if (mediaIds.isEmpty()) {
          notice = upload.failure ?: ArchiveMediaUpload.GENERIC_FAILURE
          return null
        }
      }
      // 2. 봉인
      val location = unlockType == CapsuleUnlockType.LOCATION
      val name = place?.name?.trim()?.takeIf { it.isNotEmpty() }?.take(TITLE_LIMIT)
      val body = TimeCapsuleCreateBody(
        title = trimmedTitle,
        content = trimmedContent,
        unlockType = unlockType,
        unlockDate = if (location) null else unlockDate,
        unlockLat = if (location) place?.lat else null,
        unlockLng = if (location) place?.lng else null,
        unlockRadiusMeters = if (location) radius else null,
        placeName = if (location) name else null,
        mediaIds = mediaIds,
        recipientUserId = if (isToOther) recipient?.userId else null,
      )
      return try {
        val created = Api.client.data(TimeCapsuleApi.create(body))
        val skipped = upload.skipped.size
        if (skipped > 0) notice = "사진 ${skipped}장은 넣지 못했어요"
        created
      } catch (e: ApiError) {
        if (e.code == ApiErrorCode.USER_NOT_FOUND && isToOther) {
          // 고른 사이에 탈퇴했거나 이용이 막힌 사람
          recipient = null
          serverFieldErrors = mapOf("recipientUserId" to "이 사람에게는 보낼 수 없어요. 다른 사람을 골라 주세요")
          notice = "받는 사람을 찾을 수 없어요"
          return null
        }
        serverFieldErrors = e.fieldErrors
        notice = e.userMessage
        null
      }
    } finally {
      isSubmitting = false
    }
  }

  companion object {
    const val TITLE_LIMIT = 60
    const val CONTENT_LIMIT = 5000
    const val PHOTO_LIMIT = MediaLimit.BATCH
    val RADII = listOf(100, 300, 1000)
  }
}

/**
 * 타임캡슐 만들기 (iOS `TimeCapsuleCreateView`, TC-01)
 * - 제목 · 누구에게(나에게 / 다른 사람에게 — 닉네임으로 찾기) · 담을 사진(n / 20) · 편지
 * - 언제 열릴까요? '날짜가 되면'(날짜 고르기) / '그 장소에 가면'(장소 고르기 · 반경)
 * - 아래: '봉인하면 열릴 때까지 내용을 볼 수 없어요' · '봉인하고 묻기'
 * 쓰던 게 있으면 나갈 때 한 번 물어봐요
 */
@Composable
fun TimeCapsuleCreateScreen(replyTo: CapsuleReply?) {
  val context = LocalContext.current
  val viewModel = viewModel { TimeCapsuleCreateViewModel(context, replyTo) }
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val toast = rememberEGToastState()
  val focus = LocalFocusManager.current
  val profile by AppSession.profile.collectAsState()
  var askLeave by rememberSaveable { mutableStateOf(false) }
  var pickingPlace by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(profile?.userId) { viewModel.myUserId = profile?.userId }
  LaunchedEffect(viewModel.notice) {
    viewModel.notice?.let {
      toast.show(it)
      viewModel.notice = null
    }
  }

  fun leave() {
    if (viewModel.isSubmitting) return
    if (viewModel.hasDraft) askLeave = true else backStack.removeLastOrNull()
  }
  BackHandler(enabled = !pickingPlace) { leave() }

  fun submit() {
    focus.clearFocus()
    scope.launch {
      val created = viewModel.submit() ?: return@launch
      // 만든 캡슐로 — 뒤로 가면 목록 (다른 사람에게 보냈으면 보낸 캡슐 탭, 아니면 봉인된 캡슐 탭)
      CapsuleListRequests.select(if (created.recipient == null) CapsuleListTab.SEALED else CapsuleListTab.SENT)
      while (backStack.size > 1 && backStack.last() != MainTabs) backStack.removeLastOrNull()
      backStack.add(TimeCapsuleDetailKey(created.capsuleId))
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .egPixelBackground(EGPattern.CAPSULE)
      .windowInsetsPadding(WindowInsets.statusBars)
      .imePadding(),
  ) {
    Column(Modifier.fillMaxSize()) {
      Header(::leave)
      Column(
        Modifier
          .weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 30.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
      ) {
        EGTextField(
          label = "제목",
          value = viewModel.title,
          onValueChange = {
            viewModel.title = it
            viewModel.clearServerError("title")
          },
          placeholder = "예) 해운대 노을",
          message = viewModel.titleError?.let { EGFieldMessage.Error(it) },
          maxLength = TimeCapsuleCreateViewModel.TITLE_LIMIT,
          enabled = !viewModel.isSubmitting,
        )
        RecipientSection(viewModel)
        PhotoSection(viewModel)
        LetterSection(viewModel)
        ConditionSection(viewModel) { pickingPlace = true }
      }
      BottomBar(viewModel, ::submit)
    }
    EGToastHost(toast, bottomInset = 140.dp)
  }

  if (pickingPlace) {
    CapsulePlacePicker(
      initial = viewModel.place,
      radius = viewModel.radius,
      onPick = { viewModel.place = it },
      onDismiss = { pickingPlace = false },
    )
  }

  if (askLeave) {
    EGConfirmDialog(
      title = "쓰던 캡슐을 두고 나갈까요?",
      message = "적은 글과 고른 사진이 사라져요.",
      confirmTitle = "나가기",
      onConfirm = {
        askLeave = false
        backStack.removeLastOrNull()
      },
      onDismiss = { askLeave = false },
    )
  }
}

@Composable
private fun Header(onBack: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    EGIconButton(R.drawable.ic_back, "뒤로", onBack)
    Text("캡슐 묻기", style = EGFont.display(24.sp), color = EG.textTitle, modifier = Modifier.weight(1f).semantics { heading() })
    Image(
      ImageBitmap.imageResource(CapsuleArt.SEED_CLEAR),
      contentDescription = null,
      filterQuality = FilterQuality.None,
      contentScale = ContentScale.Fit,
      modifier = Modifier.size(40.dp, 52.dp),
    )
  }
}

// 누구에게

@Composable
private fun RecipientSection(viewModel: TimeCapsuleCreateViewModel) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text("누구에게 보낼까요?", style = EGType.label, color = EG.textBody)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      ModeButton("나에게", !viewModel.sendsToOther, !viewModel.isSubmitting, Modifier.weight(1f)) { viewModel.sendsToOther = false }
      ModeButton("다른 사람에게", viewModel.sendsToOther, !viewModel.isSubmitting, Modifier.weight(1f)) { viewModel.sendsToOther = true }
    }
    if (viewModel.sendsToOther) {
      val shape = RoundedCornerShape(18.dp)
      Box(
        Modifier
          .fillMaxWidth()
          .background(CapsuleColor.card, shape)
          .border(2.dp, if (viewModel.recipientError == null) CapsuleColor.cardLine else EG.errorLine, shape)
          .padding(14.dp),
      ) {
        val chosen = viewModel.recipient
        if (chosen != null) ChosenRecipient(chosen, viewModel) else RecipientSearch(viewModel)
      }
    }
    viewModel.recipientError?.let { Text(it, style = EGType.caption, color = EG.errorText) }
  }
}

@Composable
private fun ChosenRecipient(recipient: PostAuthor, viewModel: TimeCapsuleCreateViewModel) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      InitialAvatar(recipient.nickname)
      Text(
        recipient.nickname,
        style = EGFont.body(15.sp, FontWeight.Bold),
        color = EG.textTitle,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Text(
        "바꾸기",
        style = EGFont.body(13.sp, FontWeight.Bold),
        color = CapsuleColor.settingsLink,
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .clickable(enabled = !viewModel.isSubmitting, role = Role.Button) { viewModel.clearRecipient() }
          .padding(horizontal = 6.dp, vertical = 8.dp),
      )
    }
    Text(
      "봉인하면 ${recipient.nickname}님에게 도착 알림이 가요. 받은 사람이 열기 전에는 나도 내용을 볼 수 없어요.",
      style = EGFont.body(12.sp).copy(lineHeight = 18.sp),
      color = EG.textSecondary,
    )
  }
}

@Composable
private fun RecipientSearch(viewModel: TimeCapsuleCreateViewModel) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      Modifier
        .fillMaxWidth()
        .height(48.dp)
        .background(EG.surfaceInput, CircleShape)
        .border(2.dp, EG.outline, CircleShape)
        .padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      EGIcon(R.drawable.ic_search, tint = EG.textSecondary, size = 16.dp)
      Box(Modifier.weight(1f)) {
        if (viewModel.recipientQuery.isEmpty()) Text("닉네임으로 찾기", style = EGFont.body(15.sp), color = EG.textPlaceholder)
        BasicTextField(
          value = viewModel.recipientQuery,
          onValueChange = { viewModel.updateQuery(it) },
          singleLine = true,
          textStyle = EGFont.body(15.sp).merge(TextStyle(color = EG.textTitle)),
          cursorBrush = SolidColor(EG.green),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
          keyboardActions = KeyboardActions(onSearch = { viewModel.updateQuery(viewModel.recipientQuery, now = true) }),
          modifier = Modifier.fillMaxWidth().semantics { contentDescription = "닉네임으로 찾기" },
        )
      }
      if (viewModel.isSearching) CircularProgressIndicator(Modifier.size(16.dp), color = EG.textSecondary, strokeWidth = 2.dp)
    }
    Text(
      "에버가든에 가입한 사람만 닉네임으로 찾을 수 있어요. 닉네임을 정확히 적어 주세요.",
      style = EGFont.body(12.sp),
      color = EG.textSecondary,
    )
    val searched = viewModel.searchedNickname
    if (viewModel.searchResults.isNotEmpty()) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        viewModel.searchResults.forEach { SearchRow(it, viewModel) }
      }
    } else if (searched != null && searched == viewModel.trimmedRecipientQuery) {
      Text(
        "'$searched' 닉네임을 찾지 못했어요.",
        style = EGFont.body(13.sp),
        color = EG.textSecondary,
        modifier = Modifier
          .fillMaxWidth()
          .background(EG.surfaceSunken, RoundedCornerShape(14.dp))
          .padding(12.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
      )
    }
  }
}

@Composable
private fun SearchRow(profile: PublicProfile, viewModel: TimeCapsuleCreateViewModel) {
  val isMe = viewModel.isMe(profile.userId)
  val shape = RoundedCornerShape(14.dp)
  Row(
    Modifier
      .fillMaxWidth()
      .background(EG.surface, shape)
      .border(2.dp, EG.lineSoft, shape)
      .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    InitialAvatar(profile.nickname)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
      Text(profile.nickname, style = EGFont.body(14.sp, FontWeight.Bold), color = EG.textTitle)
      if (isMe) Text("나예요 · '나에게'를 골라 주세요", style = EGFont.body(12.sp), color = EG.textPlaceholder)
    }
    if (!isMe) EGButton("고르기", onClick = { viewModel.choose(profile) }, size = EGButtonSize.SMALL)
  }
}

@Composable
private fun InitialAvatar(nickname: String) {
  Box(
    Modifier.size(34.dp).background(CapsuleColor.honey, CircleShape).border(2.dp, EG.outline, CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Text(nickname.take(1), style = EGFont.body(13.sp, FontWeight.Bold), color = EG.textTitle)
  }
}

@Composable
private fun ModeButton(title: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
  val shape = RoundedCornerShape(18.dp)
  Box(
    modifier
      .height(52.dp)
      .clip(shape)
      .background(if (selected) CapsuleColor.pink else CapsuleColor.card)
      .border(2.dp, if (selected) EG.outline else CapsuleColor.softLine, shape)
      .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
      .semantics { this.selected = selected },
    contentAlignment = Alignment.Center,
  ) {
    Text(title, style = EGFont.display(17.sp), color = CapsuleColor.ink, maxLines = 1)
  }
}

// 사진

@Composable
private fun PhotoSection(viewModel: TimeCapsuleCreateViewModel) {
  val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(TimeCapsuleCreateViewModel.PHOTO_LIMIT)) {
    viewModel.addPhotos(it)
  }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("담을 사진", style = EGType.label, color = EG.textBody)
      Text("${viewModel.photos.size} / ${TimeCapsuleCreateViewModel.PHOTO_LIMIT}", style = EGFont.body(12.sp), color = EG.textSecondary)
    }
    Row(
      Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp, end = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      viewModel.photos.forEach { uri -> PhotoTile(uri, !viewModel.isSubmitting) { viewModel.removePhoto(uri) } }
      if (viewModel.photos.size < TimeCapsuleCreateViewModel.PHOTO_LIMIT) {
        val dash = CapsuleColor.addLine
        Box(
          Modifier
            .size(76.dp)
            .clip(RoundedCornerShape(14.dp))
            .drawBehind {
              drawRoundRect(
                dash,
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
              )
            }
            .clickable(enabled = !viewModel.isSubmitting, role = Role.Button) {
              picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            .semantics { contentDescription = "사진 추가" },
          contentAlignment = Alignment.Center,
        ) { EGIcon(R.drawable.ic_plus, tint = EG.textSecondary, size = 24.dp) }
      }
    }
    Text("고르기만 해 두면 봉인할 때 올라가요.", style = EGFont.body(12.sp), color = EG.textSecondary)
  }
}

@Composable
private fun PhotoTile(uri: Uri, enabled: Boolean, onRemove: () -> Unit) {
  val shape = RoundedCornerShape(14.dp)
  Box {
    AsyncImage(
      model = uri,
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.size(76.dp).clip(shape).background(EG.surfaceMuted).border(2.dp, EG.outline, shape),
    )
    Box(
      Modifier
        .align(Alignment.TopEnd)
        .offset(x = 10.dp, y = (-10).dp)
        .size(36.dp)
        .clickable(enabled = enabled, role = Role.Button, onClick = onRemove)
        .semantics { contentDescription = "사진 빼기" },
      contentAlignment = Alignment.Center,
    ) {
      Box(Modifier.size(22.dp).background(EG.outline, CircleShape), contentAlignment = Alignment.Center) {
        EGIcon(R.drawable.ic_close, tint = Color.White, size = 10.dp)
      }
    }
  }
}

// 편지

@Composable
private fun LetterSection(viewModel: TimeCapsuleCreateViewModel) {
  val error = viewModel.contentError
  val over = viewModel.content.length > TimeCapsuleCreateViewModel.CONTENT_LIMIT
  var focused by rememberSaveable { mutableStateOf(false) }
  val shape = RoundedCornerShape(14.dp)
  val placeholder = if (viewModel.isToOther) {
    "열어 볼 날의 ${viewModel.recipient?.nickname.orEmpty()}님에게 하고 싶은 말을 적어 주세요"
  } else if (viewModel.sendsToOther) {
    "그날의 너에게 하고 싶은 말을 적어 주세요"
  } else {
    "그날의 나에게 하고 싶은 말을 적어 주세요"
  }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(viewModel.letterTitle, style = EGType.label, color = EG.textBody)
    Box(
      Modifier
        .fillMaxWidth()
        .heightIn(min = 120.dp)
        .background(if (error != null || over) EG.errorInput else EG.surfaceInput, shape)
        .border(2.dp, if (error != null || over) EG.errorLine else if (focused) EG.outline else EG.lineMuted, shape)
        .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
      if (viewModel.content.isEmpty()) Text(placeholder, style = EGFont.body(15.sp), color = EG.textPlaceholder)
      BasicTextField(
        value = viewModel.content,
        onValueChange = {
          viewModel.content = it
          viewModel.clearServerError("content")
        },
        enabled = !viewModel.isSubmitting,
        textStyle = EGFont.body(15.sp).merge(TextStyle(color = EG.textTitle, lineHeight = 24.sp)),
        cursorBrush = SolidColor(EG.green),
        minLines = 4,
        modifier = Modifier
          .fillMaxWidth()
          .onFocusChanged { focused = it.isFocused }
          .semantics { contentDescription = viewModel.letterTitle },
      )
    }
    Row(verticalAlignment = Alignment.Top) {
      if (error != null) Text(error, style = EGType.caption, color = EG.errorText)
      Spacer(Modifier.weight(1f))
      Text(
        "${viewModel.content.length}/${TimeCapsuleCreateViewModel.CONTENT_LIMIT}",
        style = EGType.caption,
        color = if (over) EG.errorText else EG.textSecondary,
      )
    }
  }
}

// 열리는 조건

@Composable
private fun ConditionSection(viewModel: TimeCapsuleCreateViewModel, pickPlace: () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("언제 열릴까요?", style = EGType.label, color = EG.textBody)
      Text("하나만 고를 수 있어요", style = EGFont.body(12.sp), color = EG.textSecondary)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      ModeButton("날짜가 되면", viewModel.unlockType == CapsuleUnlockType.DATE, !viewModel.isSubmitting, Modifier.weight(1f)) {
        viewModel.unlockType = CapsuleUnlockType.DATE
      }
      ModeButton("그 장소에 가면", viewModel.unlockType == CapsuleUnlockType.LOCATION, !viewModel.isSubmitting, Modifier.weight(1f)) {
        viewModel.unlockType = CapsuleUnlockType.LOCATION
      }
    }
    val shape = RoundedCornerShape(18.dp)
    Box(
      Modifier
        .fillMaxWidth()
        .background(CapsuleColor.card, shape)
        .border(2.dp, if (viewModel.conditionError == null) CapsuleColor.cardLine else EG.errorLine, shape)
        .padding(14.dp),
    ) {
      when (viewModel.unlockType) {
        CapsuleUnlockType.DATE -> DatePanel(viewModel)
        CapsuleUnlockType.LOCATION -> PlacePanel(viewModel, pickPlace)
      }
    }
    viewModel.conditionError?.let { Text(it, style = EGType.caption, color = EG.errorText) }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePanel(viewModel: TimeCapsuleCreateViewModel) {
  var open by rememberSaveable { mutableStateOf(false) }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("열리는 날짜", style = EGFont.body(13.sp, FontWeight.Bold), color = EG.textBody, modifier = Modifier.weight(1f))
      Text(
        CapsuleText.dotted(viewModel.unlockDate),
        style = EGFont.body(15.sp, FontWeight.Bold),
        color = CapsuleColor.wax,
        modifier = Modifier
          .clip(RoundedCornerShape(10.dp))
          .background(CapsuleColor.segment)
          .clickable(enabled = !viewModel.isSubmitting, role = Role.Button) { open = true }
          .padding(horizontal = 12.dp, vertical = 8.dp)
          .semantics { contentDescription = "열리는 날짜 ${CapsuleText.dotted(viewModel.unlockDate)}, 바꾸기" },
      )
    }
    val span = CapsuleText.span(CapsuleText.today(), viewModel.unlockDate)
    Text(
      "${if (viewModel.isToOther) "그날이 되면 받는 사람에게 알려 드려요" else "그날이 되면 알림으로 알려 드려요"} · $span 뒤",
      style = EGFont.body(12.sp),
      color = EG.textSecondary,
    )
  }

  if (open) {
    // 달력은 UTC 자정 기준 밀리초로 주고받아요 (시간대가 끼면 하루 밀림)
    val earliest = viewModel.earliestDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
      initialSelectedDateMillis = viewModel.unlockDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
      selectableDates = object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= earliest
        override fun isSelectableYear(year: Int) = year >= viewModel.earliestDate.year
      },
    )
    val colors = DatePickerDefaults.colors(
      containerColor = EG.background,
      selectedDayContainerColor = CapsuleColor.wax,
      todayDateBorderColor = CapsuleColor.wax,
      todayContentColor = CapsuleColor.wax,
    )
    DatePickerDialog(
      onDismissRequest = { open = false },
      confirmButton = {
        TextButton(onClick = {
          state.selectedDateMillis?.let { viewModel.unlockDate = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
          viewModel.clearServerError("unlockDate")
          open = false
        }) { Text("확인", style = EGFont.body(15.sp, FontWeight.Bold), color = CapsuleColor.wax) }
      },
      dismissButton = {
        TextButton(onClick = { open = false }) { Text("취소", style = EGFont.body(15.sp), color = EG.textSecondary) }
      },
      colors = colors,
    ) {
      // 맨 위 큰 날짜 대신 작은 안내 — 고를 때마다 '얼마 뒤에 열리는지'가 바로 바뀌어요
      val picked = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
      DatePicker(
        state = state,
        colors = colors,
        showModeToggle = false,
        title = null,
        headline = { if (picked != null) PickedDateInfo(picked) },
      )
    }
  }
}

/** 달력 위 안내 — "열리는 날 · 2027.12.12 (일) · 1년 뒤" */
@Composable
private fun PickedDateInfo(date: LocalDate) {
  val weekday = date.dayOfWeek.getDisplayName(DateTextStyle.SHORT, Locale.KOREAN)
  val span = CapsuleText.span(CapsuleText.today(), date)
  val shape = RoundedCornerShape(12.dp)
  Column(
    Modifier
      .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp)
      .fillMaxWidth()
      .background(CapsuleColor.segment, shape)
      .padding(horizontal = 14.dp, vertical = 10.dp)
      .clearAndSetSemantics { contentDescription = "열리는 날 ${CapsuleText.dotted(date)} ${weekday}요일, $span 뒤" },
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text("열리는 날", style = EGFont.body(12.sp), color = EG.textSecondary)
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("${CapsuleText.dotted(date)} ($weekday)", style = EGFont.body(18.sp, FontWeight.Bold), color = CapsuleColor.wax)
      Text("· $span 뒤", style = EGFont.body(13.sp), color = EG.textBody, modifier = Modifier.padding(bottom = 2.dp))
    }
  }
}

@Composable
private fun PlacePanel(viewModel: TimeCapsuleCreateViewModel, pickPlace: () -> Unit) {
  val place = viewModel.place
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val shape = RoundedCornerShape(14.dp)
    Row(
      Modifier
        .fillMaxWidth()
        .height(48.dp)
        .clip(shape)
        .background(CapsuleColor.segment)
        .border(2.dp, CapsuleColor.softLine, shape)
        .clickable(enabled = !viewModel.isSubmitting, role = Role.Button, onClick = pickPlace)
        .padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      EGIcon(R.drawable.ic_pin, tint = CapsuleColor.ink, size = 16.dp)
      Text(
        place?.let { it.name?.takeIf(String::isNotEmpty) ?: "지도에서 고른 곳" } ?: "장소 고르기",
        style = EGFont.body(15.sp, FontWeight.Bold),
        color = CapsuleColor.ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Text(if (place == null) "찾기" else "지도에서 변경", style = EGFont.body(12.sp), color = EG.textSecondary)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("반경", style = EGFont.body(13.sp, FontWeight.Bold), color = EG.textBody, modifier = Modifier.padding(end = 4.dp))
      TimeCapsuleCreateViewModel.RADII.forEach { meters ->
        val selected = viewModel.radius == meters
        Text(
          CapsuleText.meters(meters.toDouble()),
          style = EGFont.body(13.sp, FontWeight.Bold),
          color = CapsuleColor.ink,
          modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Color(0xFF8CC47E) else CapsuleColor.card)
            .border(BorderStroke(2.dp, if (selected) EG.outline else CapsuleColor.softLine), CircleShape)
            .clickable(enabled = !viewModel.isSubmitting, role = Role.RadioButton) { viewModel.radius = meters }
            .semantics { this.selected = selected }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        )
      }
    }
    Text(
      if (viewModel.isToOther) "받는 사람이 그 근처에서 앱을 열면 열려요. 백그라운드 위치는 쓰지 않아요."
      else "그 근처에서 앱을 열면 열려요. 백그라운드 위치는 쓰지 않아요.",
      style = EGFont.body(12.sp).copy(lineHeight = 18.sp),
      color = EG.textSecondary,
    )
  }
}

// 아래

@Composable
private fun BottomBar(viewModel: TimeCapsuleCreateViewModel, submit: () -> Unit) {
  val status = if (!viewModel.isSubmitting) {
    if (viewModel.isToOther) "봉인하면 받는 사람이 열 때까지 나도 내용을 볼 수 없어요" else "봉인하면 열릴 때까지 내용을 볼 수 없어요"
  } else {
    when (viewModel.upload.phase) {
      ArchiveMediaUpload.Phase.PREPARING, ArchiveMediaUpload.Phase.UPLOADING ->
        "사진 ${viewModel.upload.total}장 올리는 중 · ${Math.round(viewModel.upload.progress * 100)}%"
      else -> "캡슐을 봉인하는 중이에요"
    }
  }
  Column(
    Modifier
      .fillMaxWidth()
      .background(EG.background)
      .drawBehind { drawRect(CapsuleColor.cardLine, size = androidx.compose.ui.geometry.Size(size.width, 2.dp.toPx())) }
      .windowInsetsPadding(WindowInsets.navigationBars)
      .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(status, style = EGFont.body(12.sp), color = EG.textSecondary)
    EGCapsuleButton(
      onClick = submit,
      fill = CapsuleColor.pink,
      contentColor = CapsuleColor.ink,
      enabled = !viewModel.isSubmitting,
      dimWhenDisabled = true,
      height = 56.dp,
      shadowDepth = 4.dp,
      textStyle = EGFont.display(20.sp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      if (viewModel.isSubmitting) {
        CircularProgressIndicator(Modifier.size(18.dp), color = CapsuleColor.ink, strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
      }
      Text(
        if (viewModel.isSubmitting) {
          if (viewModel.isToOther) "보내는 중…" else "묻는 중…"
        } else {
          if (viewModel.isToOther) "봉인하고 보내기" else "봉인하고 묻기"
        },
      )
    }
  }
}
