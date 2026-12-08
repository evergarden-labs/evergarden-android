package com.ysj.evergarden.ui.capsule

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.app.AppSession
import com.ysj.evergarden.archive.Media
import com.ysj.evergarden.archive.MediaType
import com.ysj.evergarden.capsule.CapsuleReply
import com.ysj.evergarden.capsule.CapsuleRole
import com.ysj.evergarden.capsule.CapsuleText
import com.ysj.evergarden.capsule.CapsuleUnlockType
import com.ysj.evergarden.capsule.CurrentLocation
import com.ysj.evergarden.capsule.LocationRequester
import com.ysj.evergarden.capsule.TimeCapsuleApi
import com.ysj.evergarden.capsule.TimeCapsuleDetail
import com.ysj.evergarden.capsule.TimeCapsuleStatus
import com.ysj.evergarden.capsule.rememberLocationRequester
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGCapsuleButton
import com.ysj.evergarden.designsystem.EGConfirmDialog
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGMenu
import com.ysj.evergarden.designsystem.EGMenuItem
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.planner.GeoDistance
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.TimeCapsuleCreateKey
import com.ysj.evergarden.ui.archive.ArchiveMediaThumb
import com.ysj.evergarden.ui.archive.ArchiveMediaViewer
import com.ysj.evergarden.ui.archive.ViewerPage
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 타임캡슐 상세 상태 (iOS `TimeCapsuleDetailModel`, TC-03 · TC-05 · TC-06 · TC-07)
 * - GET /time-capsules/{id}: 봉인 · 열 수 있음이면 조건만, 열어봄이면 글 · 사진까지
 * - 열기: POST /{id}/open 을 보내는 동안 여는 연출(최소 2.4초)을 보여 줘요
 *   · CAPSULE_ALREADY_OPENED → 조용히 다시 받아 열어본 화면으로
 *   · CAPSULE_NOT_UNLOCKABLE → 연출 없이 안내
 * - 위치 캡슐: '위치 확인하기' → 현재 위치로 POST /unlock-check (ADR-026). 아니면 장소까지 거리를 알려 줘요
 * - 삭제: DELETE /{id} — 내 목록에서 지워져요
 */
class TimeCapsuleDetailViewModel(val capsuleId: Long) : ViewModel() {
  enum class Phase { LOADING, LOADED, FAILED }

  /** 위치 확인 결과 */
  sealed interface LocationCheck {
    /** 아직 안 해 봤어요 */
    data object Idle : LocationCheck
    data object Checking : LocationCheck
    /** 장소에서 이만큼 떨어져 있어요 (반경 밖) */
    data class TooFar(val meters: Double) : LocationCheck
    /** 위치 권한이 꺼져 있어요 */
    data object Denied : LocationCheck
    /** 위치를 못 잡았어요 */
    data object Unavailable : LocationCheck
  }

  var phase by mutableStateOf(Phase.LOADING)
    private set
  var error by mutableStateOf<ApiError?>(null)
    private set
  var detail by mutableStateOf<TimeCapsuleDetail?>(null)
    private set
  /** 여는 연출 중 */
  var isOpening by mutableStateOf(false)
    private set
  var isDeleting by mutableStateOf(false)
    private set
  var locationCheck by mutableStateOf<LocationCheck>(LocationCheck.Idle)
    private set
  /** 짧게 알릴 문장 (토스트) */
  var notice by mutableStateOf<String?>(null)

  suspend fun load() {
    if (detail == null) phase = Phase.LOADING
    try {
      detail = Api.client.data(TimeCapsuleApi.capsule(capsuleId))
      error = null
      phase = Phase.LOADED
    } catch (e: ApiError) {
      if (detail == null) {
        error = e
        phase = Phase.FAILED
      } else {
        notice = e.userMessage
      }
    }
  }

  /** 열기 — 성공하면 true */
  suspend fun open(): Boolean {
    if (isOpening || detail?.status != TimeCapsuleStatus.UNLOCKABLE) return false
    isOpening = true
    val started = System.currentTimeMillis()
    try {
      val opened = Api.client.data(TimeCapsuleApi.open(capsuleId))
      // 연출을 끝까지 보여 줘요
      val elapsed = System.currentTimeMillis() - started
      if (elapsed < OPENING_MS) delay(OPENING_MS - elapsed)
      detail = opened
      return true
    } catch (e: ApiError) {
      return when (e.code) {
        ApiErrorCode.CAPSULE_ALREADY_OPENED -> {
          load()
          true
        }
        ApiErrorCode.CAPSULE_NOT_UNLOCKABLE -> {
          load()
          notice = if (detail?.unlockType == CapsuleUnlockType.LOCATION) {
            "지금은 열 수 없어요. 그 장소에 가서 위치를 다시 확인해 주세요."
          } else {
            "아직 열 수 없어요. 열리는 날까지 기다려 주세요."
          }
          false
        }
        else -> {
          notice = e.userMessage
          false
        }
      }
    } finally {
      isOpening = false
    }
  }

  /** 위치 캡슐 — 지금 위치로 열 수 있는지 확인해요 */
  suspend fun checkLocation(requester: LocationRequester) {
    val current = detail ?: return
    if (current.unlockType != CapsuleUnlockType.LOCATION || locationCheck == LocationCheck.Checking) return
    locationCheck = LocationCheck.Checking
    val here = try {
      requester.fetch()
    } catch (e: CurrentLocation.LocationException) {
      locationCheck = if (e.failure == CurrentLocation.Failure.DENIED) LocationCheck.Denied else LocationCheck.Unavailable
      return
    }
    try {
      val unlocked = Api.client.data(TimeCapsuleApi.unlockCheck(here.latitude, here.longitude))
      if (unlocked.any { it.capsuleId == capsuleId }) {
        locationCheck = LocationCheck.Idle
        load()
        return
      }
      // 이미 열 수 있게 된 뒤였을 수도 있어요 (다른 화면에서 확인)
      load()
      if (detail?.status != TimeCapsuleStatus.SEALED) {
        locationCheck = LocationCheck.Idle
        return
      }
      val lat = current.unlockCondition.lat
      val lng = current.unlockCondition.lng
      locationCheck = if (lat != null && lng != null) {
        LocationCheck.TooFar(GeoDistance.meters(here.latitude, here.longitude, lat, lng))
      } else {
        LocationCheck.Unavailable
      }
    } catch (e: ApiError) {
      locationCheck = LocationCheck.Idle
      notice = e.userMessage
    }
  }

  /** 삭제 — 성공하면 true */
  suspend fun delete(): Boolean {
    if (isDeleting) return false
    isDeleting = true
    return try {
      Api.client.execute(TimeCapsuleApi.delete(capsuleId))
      true
    } catch (e: ApiError) {
      // 이미 지워졌으면 지운 것과 같아요
      if (e.code == ApiErrorCode.TIME_CAPSULE_NOT_FOUND) return true
      notice = e.userMessage
      false
    } finally {
      isDeleting = false
    }
  }

  private companion object {
    /** 여는 연출을 최소 이만큼 보여 줘요 */
    const val OPENING_MS = 2400L
  }
}

private val detailStars = listOf(
  SkyStar(0.12f, 320.dp, 4.dp, false), SkyStar(0.24f, 364.dp, 6.dp, false), SkyStar(0.77f, 336.dp, 4.dp, false),
  SkyStar(0.85f, 270.dp, 6.dp, true), SkyStar(0.15f, 210.dp, 4.dp, true), SkyStar(0.72f, 180.dp, 4.dp, false),
)

/**
 * 타임캡슐 상세 (iOS `TimeCapsuleDetailView`, TC-03 · TC-05 · TC-06 · TC-07)
 * - 봉인 중 · 열 수 있음: 밤하늘 위 유리병 · 안내 문장 · 조건 카드 · '캡슐 열기' / '위치 확인하기'
 * - 열어봄: 편지(줄 공책) · 사진 · '답장 캡슐 묻기' · '열어본 기록 보기'
 * 역할별로 달라요 — 받은 캡슐은 보낸 사람을, 보낸 캡슐은 열기 · 위치 확인이 없어요
 */
@Composable
fun TimeCapsuleDetailScreen(capsuleId: Long) {
  val viewModel = viewModel { TimeCapsuleDetailViewModel(capsuleId) }
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val toast = rememberEGToastState()
  val requester = rememberLocationRequester()
  val profile by AppSession.profile.collectAsState()
  var askDelete by rememberSaveable { mutableStateOf(false) }
  var viewerStart by rememberSaveable { mutableStateOf<Long?>(null) }

  LightStatusBarIcons()
  LaunchedEffect(viewModel) { viewModel.load() }
  LaunchedEffect(viewModel.notice) {
    viewModel.notice?.let {
      toast.show(it)
      viewModel.notice = null
    }
  }

  val detail = viewModel.detail
  val role = detail?.role(profile?.userId) ?: CapsuleRole.TO_SELF
  val actions = DetailActions(
    back = { backStack.removeLastOrNull() },
    menu = { askDelete = true },
    open = { scope.launch { viewModel.open() } },
    checkLocation = { scope.launch { viewModel.checkLocation(requester) } },
    viewPhoto = { viewerStart = it },
    reply = { d -> backStack.add(TimeCapsuleCreateKey(reply(d, role))) },
    showList = { tab ->
      CapsuleListRequests.select(tab)
      backStack.removeLastOrNull()
    },
  )

  Box(Modifier.fillMaxSize().background(EG.background)) {
    when (viewModel.phase) {
      TimeCapsuleDetailViewModel.Phase.LOADING -> Column(Modifier.fillMaxSize().background(CapsuleColor.sky).windowInsetsPadding(WindowInsets.statusBars)) {
        DetailHeader(null, role, viewModel.isDeleting, actions)
        EGLoadingView(Modifier.weight(1f))
      }
      TimeCapsuleDetailViewModel.Phase.FAILED -> Column(Modifier.fillMaxSize().background(CapsuleColor.sky).windowInsetsPadding(WindowInsets.statusBars)) {
        DetailHeader(null, role, viewModel.isDeleting, actions)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
          viewModel.error?.let { error ->
            EGErrorStateView(
              error,
              Modifier
                .padding(16.dp)
                .background(EG.surface, RoundedCornerShape(22.dp))
                .border(2.dp, EG.outline, RoundedCornerShape(22.dp))
                .padding(20.dp),
              retry = { scope.launch { viewModel.load() } },
              back = actions.back,
            )
          }
        }
      }
      TimeCapsuleDetailViewModel.Phase.LOADED -> if (detail != null) {
        if (detail.status == TimeCapsuleStatus.OPENED) {
          OpenedView(detail, role, viewModel.isDeleting, actions)
        } else {
          ClosedView(detail, role, viewModel, actions)
        }
      }
    }

    AnimatedVisibility(viewModel.isOpening && detail != null, enter = fadeIn(), exit = fadeOut()) {
      detail?.let { CapsuleOpeningView(CapsuleText.span(it.createdAt, Instant.now())) }
    }
    EGToastHost(toast, bottomInset = 40.dp)
  }

  if (askDelete && detail != null) {
    val (title, message) = deleteText(role, detail.status)
    EGConfirmDialog(
      title = title,
      message = message,
      confirmTitle = "삭제",
      onConfirm = {
        askDelete = false
        scope.launch { if (viewModel.delete()) backStack.removeLastOrNull() }
      },
      onDismiss = { askDelete = false },
    )
  }

  val start = viewerStart
  if (start != null && detail != null) {
    ArchiveMediaViewer(detail.media.map { ViewerPage(it.mediaId, it) }, start) { viewerStart = null }
  }
}

private class DetailActions(
  val back: () -> Unit,
  val menu: () -> Unit,
  val open: () -> Unit,
  val checkLocation: () -> Unit,
  val viewPhoto: (Long) -> Unit,
  val reply: (TimeCapsuleDetail) -> Unit,
  val showList: (CapsuleListTab) -> Unit,
)

/** 받은 캡슐이면 보낸 사람에게, 보낸 캡슐이면 받은 사람에게, 나에게 쓴 캡슐이면 나에게 */
private fun reply(detail: TimeCapsuleDetail, role: CapsuleRole) = CapsuleReply(
  detail.title,
  when (role) {
    CapsuleRole.RECEIVED -> detail.sender
    CapsuleRole.SENT -> detail.recipient
    CapsuleRole.TO_SELF -> null
  },
)

private fun deleteText(role: CapsuleRole, status: TimeCapsuleStatus): Pair<String, String> = when (role) {
  CapsuleRole.TO_SELF -> "캡슐을 삭제할까요?" to
    if (status == TimeCapsuleStatus.OPENED) "담긴 편지가 사라지고\n되돌릴 수 없어요." else "열어보지 않은 편지도 함께 사라지고\n되돌릴 수 없어요."
  CapsuleRole.RECEIVED -> "받은 캡슐을 삭제할까요?" to "내 목록에서만 사라지고 되돌릴 수 없어요.\n보낸 사람에게는 알리지 않아요."
  CapsuleRole.SENT -> "보낸 캡슐을 삭제할까요?" to "내 보낸 캡슐에서만 사라지고 되돌릴 수 없어요.\n받는 사람은 그대로 받아 볼 수 있어요."
}

// 머리

@Composable
private fun DetailHeader(detail: TimeCapsuleDetail?, role: CapsuleRole, isDeleting: Boolean, actions: DetailActions) {
  var menuOpen by remember { mutableStateOf(false) }
  Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 6.dp)) {
    SkyCircleButton(R.drawable.ic_back, "타임캡슐 목록으로", Modifier.align(Alignment.CenterStart), onClick = actions.back)
    if (detail != null) CapsuleStatusPill(detail.status.badge, Modifier.align(Alignment.Center))
    if (detail != null) {
      Box(Modifier.align(Alignment.CenterEnd)) {
        SkyCircleButton(R.drawable.ic_more, "캡슐 메뉴", enabled = !isDeleting) { menuOpen = true }
        EGMenu(
          expanded = menuOpen,
          onDismiss = { menuOpen = false },
          items = listOf(
            EGMenuItem(if (role == CapsuleRole.TO_SELF) "캡슐 삭제" else "내 목록에서 삭제", destructive = true) {
              menuOpen = false
              actions.menu()
            },
          ),
        )
      }
    }
  }
}

@Composable
private fun SkyCircleButton(icon: Int, description: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
  Box(
    modifier
      .size(44.dp)
      .clip(CircleShape)
      .background(CapsuleColor.skyText.copy(alpha = 0.16f))
      .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
      .semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
  ) { EGIcon(icon, tint = CapsuleColor.skyText, size = 20.dp) }
}

// 봉인 중 · 열 수 있음

@Composable
private fun ClosedView(detail: TimeCapsuleDetail, role: CapsuleRole, viewModel: TimeCapsuleDetailViewModel, actions: DetailActions) {
  val ready = detail.status == TimeCapsuleStatus.UNLOCKABLE
  val tooFar = viewModel.locationCheck is TimeCapsuleDetailViewModel.LocationCheck.TooFar
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
    Box(Modifier.fillMaxWidth()) {
      NightSky(detailStars, Modifier.matchParentSize(), fromBottom = true)
      Column(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(bottom = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        DetailHeader(detail, role, viewModel.isDeleting, actions)
        Spacer(Modifier.height(if (ready) 38.dp else 24.dp))
        CapsuleJarBadge(detail.summary.jarImage, ready)
        Spacer(Modifier.height(if (ready) 36.dp else 18.dp))
        Text(
          headline(detail, role, tooFar),
          style = EGFont.display(28.sp),
          color = CapsuleColor.skyText,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 20.dp).semantics { heading() },
        )
        Spacer(Modifier.height(14.dp))
        Text(
          subline(detail, role, tooFar),
          style = EGFont.body(14.sp).copy(lineHeight = 22.sp),
          color = CapsuleColor.skySubtext,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 30.dp),
        )
      }
    }
    ConditionCard(detail, role, viewModel, actions, Modifier.padding(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 32.dp))
  }
}

private fun headline(detail: TimeCapsuleDetail, role: CapsuleRole, tooFar: Boolean): String {
  if (detail.status == TimeCapsuleStatus.UNLOCKABLE) {
    return when (role) {
      CapsuleRole.TO_SELF -> "${CapsuleText.span(detail.createdAt, Instant.now())} 전의 내가 보낸\n캡슐이 도착했어요"
      CapsuleRole.RECEIVED -> "${detail.sender?.nickname ?: "누군가"}님이 보낸\n캡슐이 도착했어요"
      CapsuleRole.SENT -> "${detail.recipient?.nickname ?: "받는 사람"}님에게\n캡슐이 도착했어요"
    }
  }
  return if (tooFar) "조금만 더 가까이 가 주세요" else "아직 봉인되어 있어요"
}

private fun subline(detail: TimeCapsuleDetail, role: CapsuleRole, tooFar: Boolean): String {
  val ready = detail.status == TimeCapsuleStatus.UNLOCKABLE
  val isLocation = detail.unlockType == CapsuleUnlockType.LOCATION
  if (role == CapsuleRole.SENT) {
    val name = detail.recipient?.nickname ?: "받는 사람"
    if (ready) return "${name}님이 열면 알려 드려요. 그때부터 나도 글과 사진을 다시 볼 수 있어요."
    return if (isLocation) {
      "${name}님이 정해 둔 장소에 가면 열 수 있어요. 열기 전까지는 나도 글과 사진을 볼 수 없어요."
    } else {
      "정해 둔 날이 되면 ${name}님이 열 수 있어요. 열기 전까지는 나도 글과 사진을 볼 수 없어요."
    }
  }
  return when {
    ready && !isLocation -> "약속한 날이 됐어요. 열면 그때 남긴 글과 사진을 볼 수 있어요."
    ready -> "약속한 장소에 왔어요. 열면 그때 남긴 글과 사진을 볼 수 있어요."
    isLocation && tooFar -> "이 캡슐은 그 장소에서만 열려요."
    isLocation -> "정해 둔 장소에 가면 열 수 있어요. 그때까지 안에 든 글과 사진은 나도 볼 수 없어요."
    else -> "정해 둔 날이 되면 열 수 있어요. 그때까지 안에 든 글과 사진은 나도 볼 수 없어요."
  }
}

/** 유리병 — 열 수 있으면 노랗게 반짝여요 */
@Composable
private fun CapsuleJarBadge(image: Int, ready: Boolean) {
  val transition = rememberInfiniteTransition(label = "glow")
  val glow by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "glow")
  val grey = remember { ColorMatrix().apply { setToSaturation(0.4f) } }
  Box(
    Modifier.size(150.dp).semantics(mergeDescendants = true) {
      contentDescription = if (ready) "열 수 있는 유리병" else "봉인된 유리병"
    },
    contentAlignment = Alignment.Center,
  ) {
    if (ready) {
      val outer = (22 + 10 * glow).dp
      val inner = (10 + 6 * glow).dp
      Box(
        Modifier.requiredSize(150.dp + outer * 2).background(CapsuleColor.starGold.copy(alpha = 0.08f), RoundedCornerShape(60.dp)),
      )
      Box(
        Modifier.requiredSize(150.dp + inner * 2).background(CapsuleColor.starGold.copy(alpha = 0.18f + 0.1f * glow), RoundedCornerShape(48.dp)),
      )
    }
    val plate = RoundedCornerShape(36.dp)
    Box(
      Modifier
        .size(150.dp)
        .background(if (ready) CapsuleColor.honey else Color(0xFF5C7EA3), plate)
        .border(3.dp, Color(0xFFFFF1DC), plate),
      contentAlignment = Alignment.Center,
    ) {
      Image(
        ImageBitmap.imageResource(image),
        contentDescription = null,
        filterQuality = FilterQuality.None,
        contentScale = ContentScale.Crop,
        colorFilter = if (ready) null else ColorFilter.colorMatrix(grey),
        modifier = Modifier
          .size(112.dp)
          .clip(RoundedCornerShape(22.dp)),
      )
      if (!ready) Box(Modifier.size(112.dp).clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.1f)))
    }
    Box(
      Modifier
        .align(Alignment.BottomEnd)
        .offset(10.dp, 10.dp)
        .size(44.dp)
        .background(if (ready) CapsuleColor.honey else Color(0xFFDDE6F0), CircleShape)
        .border(3.dp, CapsuleColor.sky, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      EGIcon(if (ready) R.drawable.ic_lock_open else R.drawable.ic_lock, tint = if (ready) CapsuleColor.ink else CapsuleColor.sky, size = 18.dp)
    }
  }
}

// 조건 카드

@Composable
private fun ConditionCard(
  detail: TimeCapsuleDetail,
  role: CapsuleRole,
  viewModel: TimeCapsuleDetailViewModel,
  actions: DetailActions,
  modifier: Modifier,
) {
  val ready = detail.status == TimeCapsuleStatus.UNLOCKABLE
  val shape = RoundedCornerShape(22.dp)
  Box(modifier.fillMaxWidth()) {
    Box(Modifier.matchParentSize().padding(top = 4.dp).background(EG.outline, shape))
    Column(
      Modifier
        .fillMaxWidth()
        .padding(bottom = 4.dp)
        .background(CapsuleColor.card, shape)
        .border(2.dp, EG.outline, shape)
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.Top) {
        Text(
          detail.title,
          style = EGFont.display(20.sp),
          color = EG.textTitle,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text("${CapsuleText.dotted(detail.createdAt)}에 묻음", style = EGFont.body(12.sp), color = EG.textSecondary, modifier = Modifier.padding(top = 4.dp))
      }
      personLine(detail, role)?.let {
        CapsuleIconLine(
          if (role == CapsuleRole.SENT) R.drawable.ic_send else R.drawable.ic_mail_open,
          it, CapsuleColor.person, 14.dp, EGFont.body(14.sp, FontWeight.Bold),
        )
      }
      ConditionRow(detail, role, viewModel.locationCheck)
      val fraction = detail.summary.waitedFraction()
      if (detail.status == TimeCapsuleStatus.SEALED && detail.unlockType == CapsuleUnlockType.DATE && fraction != null) {
        val bar = RoundedCornerShape(6.dp)
        Box(
          Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(bar)
            .background(Color(0xFFEADCCB))
            .border(2.dp, EG.outline, bar)
            .clearAndSetSemantics { contentDescription = "기다리는 기간 중 ${Math.round(fraction * 100)}% 지남" },
        ) {
          Box(Modifier.fillMaxWidth(fraction.toFloat()).height(12.dp).background(Color(0xFF9FC6E8)))
        }
      }
      CapsuleIconLine(
        R.drawable.ic_mail,
        when {
          role == CapsuleRole.SENT -> "편지와 사진 · 받는 사람이 열면 볼 수 있어요"
          ready -> "편지와 사진 · 열면 볼 수 있어요"
          detail.unlockType == CapsuleUnlockType.DATE -> "편지와 사진 · 열리는 날까지 비공개"
          else -> "편지와 사진 · 그 장소에 가기 전까지 비공개"
        },
        EG.textSecondary, 13.dp, EGFont.body(13.sp),
      )
      LocationNotice(detail, viewModel.locationCheck)
      when {
        // 보낸 사람은 열 수 없어요 — 받는 사람만
        role == CapsuleRole.SENT -> Unit
        ready -> PrimaryButton(if (viewModel.isOpening) "여는 중…" else "캡슐 열기", enabled = !viewModel.isOpening, onClick = actions.open)
        detail.unlockType == CapsuleUnlockType.LOCATION -> {
          val check = viewModel.locationCheck
          val checking = check == TimeCapsuleDetailViewModel.LocationCheck.Checking
          PrimaryButton(
            when {
              checking -> "위치 확인 중…"
              check == TimeCapsuleDetailViewModel.LocationCheck.Idle -> "지금 위치 확인하기"
              else -> "위치 다시 확인하기"
            },
            enabled = !checking,
            onClick = actions.checkLocation,
          )
        }
      }
    }
  }
}

/** 조건 카드의 사람 줄 — "바다정원사님이 보냈어요" · "바다정원사님에게 보냈어요" · 나에게 쓴 캡슐은 없음 */
private fun personLine(detail: TimeCapsuleDetail, role: CapsuleRole): String? = when (role) {
  CapsuleRole.TO_SELF -> null
  CapsuleRole.RECEIVED -> detail.sender?.let { "${it.nickname}님이 보냈어요" }
  CapsuleRole.SENT -> detail.recipient?.let { "${it.nickname}님에게 보냈어요" }
}

@Composable
private fun ConditionRow(detail: TimeCapsuleDetail, role: CapsuleRole, check: TimeCapsuleDetailViewModel.LocationCheck) {
  val condition = detail.unlockCondition
  val isDate = detail.unlockType == CapsuleUnlockType.DATE
  val value = if (isDate) {
    (condition.unlockDate ?: detail.unlockDate)?.let(CapsuleText::dotted) ?: "정해 둔 날"
  } else {
    val place = condition.placeName ?: detail.placeName ?: "정해 둔 장소"
    condition.radiusMeters?.let { "$place 반경 ${CapsuleText.meters(it.toDouble())}" } ?: place
  }
  val state = conditionState(detail, role, check)
  Row(
    Modifier
      .fillMaxWidth()
      .background(Color(0xFFF3EADD), RoundedCornerShape(14.dp))
      .padding(horizontal = 12.dp, vertical = 10.dp)
      .semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    EGIcon(if (isDate) R.drawable.ic_calendar else R.drawable.ic_pin, tint = EG.textBody, size = 20.dp)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text("열리는 조건 · ${if (isDate) "날짜" else "위치"}", style = EGFont.body(12.sp), color = EG.textSecondary)
      Text(value, style = EGFont.body(15.sp, FontWeight.Bold), color = EG.textTitle)
    }
    if (state != null) Text(state.first, style = EGFont.body(13.sp, FontWeight.Bold), color = state.second, maxLines = 1)
  }
}

/** 조건 옆 짧은 상태 — "오늘 열림" · "D-1123" · "1.2km 떨어짐" */
private fun conditionState(detail: TimeCapsuleDetail, role: CapsuleRole, check: TimeCapsuleDetailViewModel.LocationCheck): Pair<String, Color>? {
  if (detail.status == TimeCapsuleStatus.UNLOCKABLE) {
    if (role == CapsuleRole.SENT || detail.unlockType == CapsuleUnlockType.LOCATION) return "도착" to CapsuleColor.person
    val date = detail.unlockCondition.unlockDate ?: detail.unlockDate
    return (if (date == CapsuleText.today()) "오늘 열림" else "열림") to CapsuleColor.person
  }
  if (detail.unlockType == CapsuleUnlockType.DATE) {
    val days = detail.summary.daysLeft() ?: return null
    return (if (days == 0) "오늘 열림" else "D-$days") to CapsuleColor.sky
  }
  if (check is TimeCapsuleDetailViewModel.LocationCheck.TooFar) return "${CapsuleText.meters(check.meters)} 떨어짐" to Color(0xFFB3261E)
  return null
}

@Composable
private fun LocationNotice(detail: TimeCapsuleDetail, check: TimeCapsuleDetailViewModel.LocationCheck) {
  val context = LocalContext.current
  when (check) {
    is TimeCapsuleDetailViewModel.LocationCheck.TooFar -> {
      val place = detail.unlockCondition.placeName ?: detail.placeName ?: "정해 둔 장소"
      val radius = detail.unlockCondition.radiusMeters?.let { "${CapsuleText.meters(it.toDouble())} 안으로 가면 열 수 있어요." } ?: ""
      Notice("지금은 열 수 없어요.", "${place}에서 ${CapsuleText.meters(check.meters)} 떨어져 있어요. $radius")
    }
    TimeCapsuleDetailViewModel.LocationCheck.Denied -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Notice("위치 권한이 꺼져 있어요.", "설정에서 EverGarden의 위치 접근을 '앱 사용 중에만 허용'으로 바꿔 주세요.")
      Text(
        "설정 열기",
        style = EGFont.body(13.sp, FontWeight.Bold),
        color = CapsuleColor.settingsLink,
        modifier = Modifier
          .padding(start = 4.dp)
          .clickable(role = Role.Button) { CurrentLocation.openSettings(context) }
          .padding(vertical = 6.dp),
      )
    }
    TimeCapsuleDetailViewModel.LocationCheck.Unavailable -> Notice("위치를 못 찾았어요.", "밖으로 나가 잠시 뒤 다시 확인해 주세요.")
    TimeCapsuleDetailViewModel.LocationCheck.Idle, TimeCapsuleDetailViewModel.LocationCheck.Checking -> Unit
  }
}

@Composable
private fun Notice(bold: String, text: String) {
  val shape = RoundedCornerShape(14.dp)
  Text(
    buildAnnotatedString {
      withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold) }
      append(" ")
      append(text)
    },
    style = EGFont.body(13.sp).copy(lineHeight = 19.sp),
    color = CapsuleColor.noticeText,
    modifier = Modifier
      .fillMaxWidth()
      .background(CapsuleColor.noticeFill, shape)
      .border(2.dp, CapsuleColor.wax, shape)
      .padding(horizontal = 12.dp, vertical = 10.dp),
  )
}

@Composable
private fun PrimaryButton(title: String, enabled: Boolean, onClick: () -> Unit) {
  EGCapsuleButton(
    onClick = onClick,
    fill = CapsuleColor.honey,
    contentColor = CapsuleColor.ink,
    enabled = enabled,
    dimWhenDisabled = true,
    height = 56.dp,
    shadowDepth = 4.dp,
    textStyle = EGFont.display(20.sp),
    modifier = Modifier.fillMaxWidth(),
  ) { Text(title) }
}

// 열어봄

@Composable
private fun OpenedView(detail: TimeCapsuleDetail, role: CapsuleRole, isDeleting: Boolean, actions: DetailActions) {
  Box(Modifier.fillMaxSize()) {
    NightSky(detailStars, Modifier.matchParentSize(), fromBottom = true)
    Column(
      Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(bottom = 32.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      DetailHeader(detail, role, isDeleting, actions)
      Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(detail.title, style = EGFont.display(28.sp), color = CapsuleColor.skyText, modifier = Modifier.semantics { heading() })
        Text(openedLine(detail, role), style = EGFont.body(13.sp), color = CapsuleColor.skySubtext)
      }
      CapsuleLetter(
        detail.content.orEmpty(),
        CapsuleText.signature(detail.createdAt, if (role == CapsuleRole.RECEIVED) detail.sender?.nickname else null),
        Modifier.padding(horizontal = 16.dp),
      )
      if (detail.media.isNotEmpty()) CapsulePhotoGrid(detail.media, actions.viewPhoto, Modifier.padding(horizontal = 16.dp))
      Row(Modifier.padding(horizontal = 16.dp).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OpenedButton("답장 캡슐 묻기", CapsuleColor.card, Modifier.weight(1f)) { actions.reply(detail) }
        if (role == CapsuleRole.SENT) {
          OpenedButton("보낸 캡슐 보기", CapsuleColor.pink, Modifier.weight(1f)) { actions.showList(CapsuleListTab.SENT) }
        } else {
          OpenedButton("열어본 기록 보기", CapsuleColor.pink, Modifier.weight(1f)) { actions.showList(CapsuleListTab.OPENED) }
        }
      }
    }
  }
}

@Composable
private fun OpenedButton(title: String, fill: Color, modifier: Modifier, onClick: () -> Unit) {
  EGCapsuleButton(
    onClick = onClick,
    fill = fill,
    contentColor = CapsuleColor.ink,
    height = 52.dp,
    shadowDepth = 4.dp,
    horizontalPadding = 8.dp,
    textStyle = EGFont.display(16.sp),
    modifier = modifier.fillMaxWidth(),
  ) { Text(title, maxLines = 1) }
}

/**
 * "2025.11.29에 묻고 · 2026.11.29에 열었어요 · 1년 만"
 * 받은 캡슐 "바다정원사님이 2025.11.29에 보내고 · …", 보낸 캡슐 "2025.11.29에 보내고 · 2026.11.29에 바다정원사님이 열었어요 · …"
 */
private fun openedLine(detail: TimeCapsuleDetail, role: CapsuleRole): String {
  val buried = CapsuleText.dotted(detail.createdAt)
  val start = when (role) {
    CapsuleRole.TO_SELF -> "${buried}에 묻"
    CapsuleRole.RECEIVED -> "${detail.sender?.nickname ?: "누군가"}님이 ${buried}에 보내"
    CapsuleRole.SENT -> "${buried}에 보내"
  }
  val openedAt = detail.openedAt ?: return if (role == CapsuleRole.TO_SELF) "${buried}에 묻었어요" else "${start}고 아직 열지 않았어요"
  val opener = if (role == CapsuleRole.SENT) "${detail.recipient?.nickname ?: "받는 사람"}님이 " else ""
  return "${start}고 · ${CapsuleText.dotted(openedAt)}에 ${opener}열었어요 · ${CapsuleText.span(detail.createdAt, openedAt)} 만"
}

/** 편지 — 줄 공책 위 손글씨, 위에 봉랍 */
@Composable
private fun CapsuleLetter(content: String, signature: String, modifier: Modifier) {
  val shape = RoundedCornerShape(6.dp)
  val lineHeight = 30.sp
  Box(modifier.fillMaxWidth().padding(top = 12.dp)) {
    // 아래로 깔린 그림자
    Box(Modifier.matchParentSize().offset(y = 5.dp).background(Color(0xFF2E1D12).copy(alpha = 0.25f), shape))
    Column(
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(CapsuleColor.paper)
        .drawBehind {
          // 글줄 아래마다 연한 줄
          val step = lineHeight.toPx()
          var y = 26.dp.toPx() + step
          while (y < size.height - 20.dp.toPx()) {
            drawRect(CapsuleColor.paperRule, Offset(0f, y), Size(size.width, 1.dp.toPx()))
            y += step
          }
        }
        .border(2.dp, CapsuleColor.paperLine, shape)
        .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 20.dp),
      horizontalAlignment = Alignment.End,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      SelectionContainer(Modifier.fillMaxWidth()) {
        Text(content, style = EGFont.display(17.sp).copy(lineHeight = lineHeight), color = CapsuleColor.ink)
      }
      Text("— $signature", style = EGFont.display(15.sp), color = EG.textSecondary)
    }
    // 봉랍
    Box(
      Modifier
        .align(Alignment.TopCenter)
        .offset(y = (-12).dp)
        .size(44.dp, 24.dp)
        .background(CapsuleColor.wax, OvalShape)
        .border(2.dp, CapsuleColor.waxLine, OvalShape),
    )
  }
}

/** 사진 — 하나 · 둘 · 큰 칸 하나 + 작은 칸 둘(1.3 : 1). 더 있으면 마지막 칸에 '+n' */
@Composable
private fun CapsulePhotoGrid(media: List<Media>, select: (Long) -> Unit, modifier: Modifier) {
  when (media.size) {
    1 -> PhotoTile(media[0], select, modifier.fillMaxWidth().height(228.dp))
    2 -> Row(modifier.fillMaxWidth().height(180.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      PhotoTile(media[0], select, Modifier.weight(1f).fillMaxSize())
      PhotoTile(media[1], select, Modifier.weight(1f).fillMaxSize())
    }
    else -> BoxWithConstraints(modifier.fillMaxWidth().height(228.dp)) {
      val big = (maxWidth - 8.dp) * (1.3f / 2.3f)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PhotoTile(media[0], select, Modifier.width(big).fillMaxSize())
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          PhotoTile(media[1], select, Modifier.weight(1f).fillMaxWidth())
          PhotoTile(media[2], select, Modifier.weight(1f).fillMaxWidth(), more = media.size - 3)
        }
      }
    }
  }
}

@Composable
private fun PhotoTile(item: Media, select: (Long) -> Unit, modifier: Modifier, more: Int = 0) {
  val shape = RoundedCornerShape(14.dp)
  Box(
    modifier
      .clip(shape)
      .border(2.dp, Color(0xFFFFF1DC), shape)
      .clickable(role = Role.Button) { select(item.mediaId) }
      .clearAndSetSemantics {
        contentDescription = when {
          more > 0 -> "사진 크게 보기, ${more}장 더"
          item.type == MediaType.VIDEO -> "영상 보기"
          else -> "사진 크게 보기"
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    ArchiveMediaThumb(item, Modifier.fillMaxSize())
    if (more > 0) {
      Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
      Text("+$more", style = EGFont.display(24.sp), color = Color.White)
    }
  }
}

private val OvalShape = GenericShape { size, _ -> addOval(Rect(0f, 0f, size.width, size.height)) }
