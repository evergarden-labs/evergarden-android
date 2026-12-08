package com.ysj.evergarden.ui.my

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.app.AppSession
import com.ysj.evergarden.auth.MyProfile
import com.ysj.evergarden.auth.MyStats
import com.ysj.evergarden.auth.UserApi
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.ui.LikedPostsKey
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.MyPostsKey
import com.ysj.evergarden.ui.NotificationListKey
import com.ysj.evergarden.ui.NotificationSettingsKey
import com.ysj.evergarden.notification.NotificationApi
import com.ysj.evergarden.notification.UnreadNotifications
import androidx.compose.runtime.collectAsState
import com.ysj.evergarden.ui.ProfileEditKey
import com.ysj.evergarden.ui.WithdrawKey
import com.ysj.evergarden.ui.community.ProfileImage
import com.ysj.evergarden.ui.tabs.GardenTab
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * 마이페이지 상태 (MY-01, iOS `MyPageModel`) — GET /users/me 의 프로필 · 기록 현황 (ADR-034)
 * - 탭에 들어올 때마다 새로 받아요 (다른 탭에서 아카이브 · 캡슐이 늘었을 수 있어서)
 * - 처음 실패 → 화면 전체 오류, 이미 보이는 중 실패 → 토스트
 */
class MyMenuViewModel : ViewModel() {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
  }

  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  var profile by mutableStateOf<MyProfile?>(null)
    private set
  var isRefreshing by mutableStateOf(false)
    private set
  var isSigningOut by mutableStateOf(false)
    private set

  private val _messages = Channel<String>(Channel.BUFFERED)
  val messages = _messages.receiveAsFlow()

  suspend fun load() {
    if (profile == null) phase = Phase.Loading
    try {
      val loaded = Api.client.data(UserApi.myProfile())
      profile = loaded
      AppSession.didUpdateProfile(loaded)
      phase = Phase.Loaded
    } catch (error: ApiError) {
      if (profile == null) phase = Phase.Failed(error) else _messages.send(error.userMessage)
    }
  }

  fun retry() { viewModelScope.launch { load() } }

  fun refresh() {
    viewModelScope.launch {
      isRefreshing = true
      load()
      isRefreshing = false
    }
  }

  /** 로그아웃 — 끝나면 로그인 화면으로 바뀌어요 */
  fun signOut() {
    if (isSigningOut) return
    viewModelScope.launch {
      isSigningOut = true
      try {
        AppSession.signOut()
      } finally {
        isSigningOut = false
      }
    }
  }
}

private val Divider = Color(0xFFEADCCB)
private val StatTitle = Color(0xFF2F6E55)
private val CapsuleTitle = Color(0xFF7A4E0E)
private val Unlockable = Color(0xFFA0521A)
private val GardenBar = Color(0xFF8CC47E)

/**
 * 마이페이지 (MY-01) — 디자인 캔버스 '마이페이지' (iOS `MyPageView.swift`)
 * 위: 정원 그림 → 프로필(사진 · 닉네임 · 로그인 방식 · 프로필 수정)
 * 가운데: 기록 현황 카드 4개 (기록 · 정원 · 커뮤니티 · 타임캡슐). 타임캡슐 카드는 타임캡슐 탭으로
 * 오른쪽 위: 종 버튼 (알림 · 안 읽은 개수)
 * 아래: 메뉴 (내 게시물 · 좋아요한 게시물 · 알림 설정 · 로그아웃 · 회원 탈퇴)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyMenuScreen(onSelectTab: (GardenTab) -> Unit) {
  val viewModel: MyMenuViewModel = viewModel()
  val toast = rememberEGToastState()

  // 탭에 들어올 때 · 쌓인 화면에서 돌아올 때마다 새로 받아요
  LaunchedEffect(viewModel) {
    launch { viewModel.load() }
    viewModel.messages.collect { toast.show(it) }
  }
  // 프로필 수정에서 저장하고 돌아오면
  LaunchedEffect(Unit) { ProfileEditResult.take()?.let { toast.show(it) } }

  Box(Modifier.fillMaxSize().egPixelBackground(EGPattern.MY)) {
    when (val phase = viewModel.phase) {
      MyMenuViewModel.Phase.Loading -> EGLoadingView(Modifier.fillMaxSize())
      is MyMenuViewModel.Phase.Failed -> EGErrorStateView(phase.error, Modifier.fillMaxSize(), retry = viewModel::retry)
      MyMenuViewModel.Phase.Loaded -> viewModel.profile?.let { profile ->
        PullToRefreshBox(viewModel.isRefreshing, viewModel::refresh, Modifier.fillMaxSize()) {
          MyMenuPage(profile, viewModel, onCapsule = { onSelectTab(GardenTab.TIME_CAPSULE) })
        }
      }
    }
    EGToastHost(toast)
  }
}

@Composable
private fun MyMenuPage(profile: MyProfile, viewModel: MyMenuViewModel, onCapsule: () -> Unit) {
  val backStack = LocalBackStack.current
  val signInLabel = AppSession.signInLabel

  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
    Header(onBell = { backStack.add(NotificationListKey) })
    ProfileRow(
      profile,
      signInLabel,
      onEdit = { backStack.add(ProfileEditKey(profile)) },
      modifier = Modifier.padding(horizontal = 20.dp).pullUp(40.dp),
    )
    StatsGrid(profile.stats, onCapsule, Modifier.padding(horizontal = 20.dp).padding(top = 18.dp))
    MenuCard(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp)) {
      MenuRow("내 게시물") { backStack.add(MyPostsKey) }
      HorizontalDivider(thickness = 1.dp, color = Divider)
      MenuRow("좋아요한 게시물") { backStack.add(LikedPostsKey) }
      HorizontalDivider(thickness = 1.dp, color = Divider)
      MenuRow("알림 설정") { backStack.add(NotificationSettingsKey) }
      HorizontalDivider(thickness = 1.dp, color = Divider)
      MenuRow("로그아웃", isLoading = viewModel.isSigningOut, showsChevron = false, enabled = !viewModel.isSigningOut) {
        viewModel.signOut()
      }
      HorizontalDivider(thickness = 1.dp, color = Divider)
      // 회원 탈퇴 (AUTH-04). 30일 안에는 같은 소셜 계정으로 복구 (ADR-054)
      MenuRow("회원 탈퇴", hint = "30일 안에 복구 가능", color = EG.errorEmphasis) { backStack.add(WithdrawKey(profile)) }
    }
    // 하단 탭 바에 가리지 않게
    Spacer(Modifier.height(130.dp))
  }
}

/** 위로 [amount]만큼 끌어올려 겹쳐요 (iOS의 음수 padding). 차지하는 높이도 그만큼 줄어요 */
private fun Modifier.pullUp(amount: Dp) = layout { measurable, constraints ->
  val placeable = measurable.measure(constraints)
  val shift = amount.roundToPx()
  layout(placeable.width, maxOf(0, placeable.height - shift)) { placeable.place(0, -shift) }
}

// 위: 정원 그림

@Composable
private fun Header(onBell: () -> Unit) {
  Box(Modifier.fillMaxWidth().height(190.dp)) {
    Image(
      bitmap = ImageBitmap.imageResource(R.drawable.mypage_header),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      filterQuality = FilterQuality.None,
      modifier = Modifier.matchParentSize(),
    )
    Box(
      Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .height(64.dp)
        .background(Brush.verticalGradient(listOf(EG.background.copy(alpha = 0f), EG.background))),
    )
    BellButton(onBell, Modifier.align(Alignment.TopEnd).padding(top = 52.dp, end = 16.dp))
  }
}

/** 종 버튼 — 알림으로. 안 읽은 알림이 있으면 오른쪽 위 빨간 숫자 */
@Composable
private fun BellButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
  val unread by UnreadNotifications.count.collectAsState()
  val badge = NotificationApi.badgeText(unread)
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  Box(modifier) {
    Box(Modifier.matchParentSize().padding(top = 3.dp).background(EG.outline, CircleShape))
    Box(
      Modifier
        .padding(bottom = 3.dp)
        .offset(y = if (pressed) 3.dp else 0.dp)
        .size(44.dp)
        .clip(CircleShape)
        .background(EG.surface)
        .border(2.dp, EG.outline, CircleShape)
        .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
        .semantics {
          contentDescription = if (badge != null) "알림, 안 읽은 알림 ${badge}개" else "알림"
        },
      contentAlignment = Alignment.Center,
    ) {
      EGIcon(R.drawable.ic_bell, tint = EG.textBody, size = 21.dp)
    }
    if (badge != null) {
      Text(
        badge,
        style = EGFont.body(11.sp, FontWeight.Bold),
        color = Color.White,
        textAlign = TextAlign.Center,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .offset(x = 4.dp, y = (-4).dp)
          .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
          .background(EG.badge, CircleShape)
          .border(2.dp, EG.surface, CircleShape)
          .padding(horizontal = 5.dp, vertical = 2.dp)
          .clearAndSetSemantics {},
      )
    }
  }
}

// 프로필

@Composable
private fun ProfileRow(profile: MyProfile, signInLabel: String?, onEdit: () -> Unit, modifier: Modifier = Modifier) {
  Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    ProfileImage(profile.profileImageUrl, 88.dp, lineWidth = 3.dp)
    Column(Modifier.weight(1f).offset(y = 4.dp)) {
      Text(
        profile.nickname,
        style = EGFont.display(24.sp),
        color = EG.textBody,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() },
      )
      if (signInLabel != null) {
        Text(signInLabel, style = EGFont.body(13.sp), color = EG.textSecondary)
      }
    }
    PillButton("프로필 수정", onEdit, Modifier.padding(bottom = 1.dp))
  }
}

/** 디자인 '프로필 수정' 버튼 — 높이 40 알약, 크림 바탕, 2px 테두리, 아래 3px 그림자 */
@Composable
private fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  Box(modifier) {
    Box(
      Modifier
        .matchParentSize()
        .padding(top = 3.dp)
        .background(EG.outline, CircleShape),
    )
    Box(
      Modifier
        .padding(bottom = 3.dp)
        .offset(y = if (pressed) 3.dp else 0.dp)
        .height(40.dp)
        .clip(CircleShape)
        .background(EG.surface)
        .border(2.dp, EG.outline, CircleShape)
        .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(text, style = EGFont.body(13.sp, FontWeight.Bold), color = EG.textBody)
    }
  }
}

// 기록 현황

@Composable
private fun StatsGrid(stats: MyStats?, onCapsule: () -> Unit, modifier: Modifier = Modifier) {
  val s = stats
  Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      StatCard("기록", Modifier.weight(1f)) {
        Numbers(listOf(s?.archiveCount to "아카이브", s?.tripCount to "일정", s?.visitedRegionCount to "방문 지역"))
      }
      StatCard("정원", Modifier.weight(1f)) { GardenProgress(s) }
    }
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      StatCard("커뮤니티", Modifier.weight(1f)) {
        Numbers(listOf(s?.postCount to "게시물", s?.receivedLikeCount to "받은 좋아요"))
      }
      StatCard(
        "타임캡슐",
        Modifier
          .weight(1f)
          .clip(RoundedCornerShape(18.dp))
          .clickable(role = Role.Button, onClickLabel = "타임캡슐 탭으로 가기", onClick = onCapsule),
        titleColor = CapsuleTitle,
        fill = EG.warningTint,
        border = EG.outline,
      ) {
        Numbers(
          listOf(s?.sealedCapsuleCount to "봉인 중", s?.unlockableCapsuleCount to "열 수 있음"),
          highlightLast = (s?.unlockableCapsuleCount ?: 0) > 0,
        )
      }
    }
  }
}

@Composable
private fun StatCard(
  title: String,
  modifier: Modifier = Modifier,
  titleColor: Color = StatTitle,
  fill: Color = EG.surface,
  border: Color = EG.lineSoft,
  content: @Composable () -> Unit,
) {
  val shape = RoundedCornerShape(18.dp)
  Column(
    modifier
      .fillMaxHeight()
      .background(fill, shape)
      .border(2.dp, border, shape)
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(title, style = EGFont.body(13.sp, FontWeight.Bold), color = titleColor, modifier = Modifier.semantics { heading() })
    content()
  }
}

@Composable
private fun Numbers(items: List<Pair<Int?, String>>, highlightLast: Boolean = false) {
  Row(Modifier.fillMaxWidth()) {
    items.forEachIndexed { index, (value, label) ->
      val text = value?.toString() ?: "–"
      Column(
        Modifier.weight(1f).clearAndSetSemantics { contentDescription = "$label $text" },
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text,
          style = EGFont.display(22.sp),
          color = if (highlightLast && index == items.lastIndex) Unlockable else EG.textBody,
        )
        Text(label, style = EGFont.body(11.sp), color = EG.textBody, maxLines = 1)
      }
    }
  }
}

@Composable
private fun GardenProgress(stats: MyStats?) {
  val unlocked = stats?.gardenUnlockedCount ?: 0
  val totalCount = stats?.gardenTotalCount ?: 0
  val fraction = (unlocked.toFloat() / maxOf(totalCount, 1)).coerceIn(0f, 1f)
  Column(
    Modifier.clearAndSetSemantics { contentDescription = "정원 ${totalCount}개 중 ${unlocked}개 해금" },
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("$unlocked", style = EGFont.display(22.sp), color = EG.textBody)
      Text("/ $totalCount 해금", style = EGFont.display(14.sp), color = EG.textSecondary, modifier = Modifier.padding(bottom = 3.dp))
    }
    Box(
      Modifier
        .fillMaxWidth()
        .height(10.dp)
        .clip(CircleShape)
        .background(Divider)
        .border(2.dp, EG.outline, CircleShape),
    ) {
      Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(GardenBar))
    }
  }
}

// 메뉴

@Composable
internal fun MenuCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  val shape = RoundedCornerShape(18.dp)
  Column(
    modifier
      .fillMaxWidth()
      .clip(shape)
      .background(EG.surface)
      .border(2.dp, EG.lineSoft, shape),
  ) { content() }
}

@Composable
private fun MenuRow(
  title: String,
  hint: String? = null,
  isLoading: Boolean = false,
  showsChevron: Boolean = true,
  color: Color = EG.textBody,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  Row(
    Modifier
      .fillMaxWidth()
      .heightIn(min = 50.dp)
      .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
      .padding(horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(title, style = EGFont.body(15.sp, FontWeight.Medium), color = color, modifier = Modifier.weight(1f))
    if (hint != null) Text(hint, style = EGFont.body(12.sp), color = EG.textSecondary)
    when {
      isLoading -> CircularProgressIndicator(Modifier.size(18.dp), color = EG.textSecondary, strokeWidth = 2.dp)
      showsChevron -> EGIcon(R.drawable.ic_chevron_right, tint = EG.textSecondary, size = 14.dp)
    }
  }
}
