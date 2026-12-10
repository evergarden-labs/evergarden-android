package com.ysj.evergarden.ui.notification

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.archive.ArchiveApi
import com.ysj.evergarden.archive.ArchiveSummary
import com.ysj.evergarden.community.RelativeTime
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGConfirmDialog
import com.ysj.evergarden.designsystem.EGEmptyStateView
import com.ysj.evergarden.designsystem.EGEmptyStateTop
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.notification.AppNotification
import com.ysj.evergarden.notification.NotificationApi
import com.ysj.evergarden.notification.NotificationKind
import com.ysj.evergarden.notification.NotificationTarget
import com.ysj.evergarden.notification.UnreadNotifications
import com.ysj.evergarden.ui.ArchiveDetailKey
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.MainTabs
import com.ysj.evergarden.ui.capsule.openCapsuleDetail
import com.ysj.evergarden.ui.my.ScreenHeader
import com.ysj.evergarden.ui.tabs.GardenTab
import com.ysj.evergarden.ui.tabs.TabRequests
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** 초대에 답한 결과 (iOS `InviteOutcome`) */
enum class InviteOutcome(val label: String) {
  ACCEPTED("수락했어요"),
  DECLINED("거절했어요"),
  /** 취소됐거나 공동 편집이 끝났거나 아카이브가 지워진 초대 */
  UNAVAILABLE("더 이상 받을 수 없는 초대예요"),
  ;

  companion object {
    private const val KEY = "inviteOutcomes"

    /** "알림id:결과" 묶음으로 기기에 저장해요 */
    fun load(prefs: SharedPreferences): Map<Long, InviteOutcome> =
      prefs.getStringSet(KEY, emptySet()).orEmpty().mapNotNull { entry ->
        val (id, name) = entry.split(":").takeIf { it.size == 2 } ?: return@mapNotNull null
        val outcome = entries.firstOrNull { it.name == name } ?: return@mapNotNull null
        id.toLongOrNull()?.let { it to outcome }
      }.toMap()

    fun save(prefs: SharedPreferences, outcomes: Map<Long, InviteOutcome>) {
      prefs.edit().putStringSet(KEY, outcomes.map { (id, outcome) -> "$id:${outcome.name}" }.toSet()).apply()
    }
  }
}

/** 초대 알림의 아래쪽: 버튼(답하기 전) 또는 결과 */
sealed interface InviteState {
  data class Pending(val busy: Boolean) : InviteState
  data class Answered(val outcome: InviteOutcome) : InviteState
}

/**
 * 알림 목록 상태 (NOTI-01, iOS `NotificationListModel`). 번호 방식이라 아래로 내리면 다음 페이지를 이어 붙여요.
 * - 처음 불러오기 실패 → 화면 전체 오류, 이미 목록이 있으면 토스트만
 * - 읽음 (NOTI-04): 먼저 화면에서 바꾸고, 실패하면 되돌리고 토스트
 * - 공동 편집 초대 수락 · 거절 (NOTI-02 · ARCH-11 · ARCH-18)
 *   알림에는 초대가 아직 유효한지 없어서, 누른 결과를 기기에 기억해 두고 버튼 대신 결과를 보여 줘요.
 *   이미 처리됐거나 공동 편집이 끝난 초대는 서버 오류 코드로 알아내요
 */
class NotificationListViewModel(context: Context) : ViewModel() {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
  }

  private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  var items by mutableStateOf<List<AppNotification>>(emptyList())
    private set
  var isLoadingMore by mutableStateOf(false)
    private set
  var isMarkingAll by mutableStateOf(false)
    private set
  var isRefreshing by mutableStateOf(false)
    private set
  /** 지금 수락 · 거절 중인 알림 */
  var respondingId by mutableStateOf<Long?>(null)
    private set
  private val outcomes = mutableStateMapOf<Long, InviteOutcome>().apply { putAll(InviteOutcome.load(prefs)) }
  private var page = 0
  private var hasNext = true
  /** 첫 쪽을 새로 받은 횟수 — 받을 때마다 맨 위로 올려요 (새 알림이 위에 붙어 가려지지 않게) */
  var reloads by mutableStateOf(0)
    private set

  private val _messages = Channel<String>(Channel.BUFFERED)
  val messages = _messages.receiveAsFlow()
  /** 수락하고 들어갈 아카이브 */
  private val _openArchive = Channel<ArchiveSummary>(Channel.BUFFERED)
  val openArchive = _openArchive.receiveAsFlow()

  /** 지금 받아 둔 알림 중 안 읽은 것 */
  val unreadCount get() = items.count { !it.isRead }

  init {
    viewModelScope.launch { reload() }
  }

  private suspend fun reload() {
    if (items.isEmpty()) phase = Phase.Loading
    try {
      val first = Api.client.page(NotificationApi.notifications(1))
      items = first.items
      page = 1
      hasNext = first.meta.hasNext
      phase = Phase.Loaded
      reloads += 1
      UnreadNotifications.refresh()
    } catch (error: ApiError) {
      if (items.isEmpty()) phase = Phase.Failed(error) else _messages.send(error.userMessage)
    }
  }

  fun retry() { viewModelScope.launch { reload() } }

  fun refresh() {
    viewModelScope.launch {
      isRefreshing = true
      reload()
      isRefreshing = false
    }
  }

  fun loadMore() {
    if (!hasNext || isLoadingMore || phase != Phase.Loaded) return
    isLoadingMore = true
    viewModelScope.launch {
      try {
        val next = Api.client.page(NotificationApi.notifications(page + 1))
        // 그사이 새 알림이 와서 밀린 항목은 빼고 붙여요
        val known = items.map { it.notificationId }.toSet()
        items = items + next.items.filterNot { it.notificationId in known }
        page += 1
        hasNext = next.meta.hasNext
      } catch (error: ApiError) {
        _messages.send(error.userMessage)
      } finally {
        isLoadingMore = false
      }
    }
  }

  private fun setRead(id: Long, read: Boolean) {
    items = items.map { if (it.notificationId == id) it.copy(isRead = read) else it }
  }

  /** 하나 읽음. 이미 읽은 알림이면 아무것도 안 해요 */
  suspend fun markRead(item: AppNotification) {
    val current = items.firstOrNull { it.notificationId == item.notificationId } ?: return
    if (current.isRead) return
    setRead(item.notificationId, true)
    UnreadNotifications.decrement()
    try {
      Api.client.data(NotificationApi.markRead(item.notificationId))
    } catch (error: ApiError) {
      setRead(item.notificationId, false)
      UnreadNotifications.refresh()
      _messages.send(error.userMessage)
    }
  }

  fun markReadLater(item: AppNotification) { viewModelScope.launch { markRead(item) } }

  /** 모두 읽음. 아직 안 받아 온 페이지의 알림까지 서버가 다 읽음으로 바꿔요 */
  fun markAllRead() {
    if (isMarkingAll) return
    isMarkingAll = true
    viewModelScope.launch {
      try {
        val result = Api.client.data(NotificationApi.markAllRead())
        items = items.map { it.copy(isRead = true) }
        UnreadNotifications.set(result.unreadCount)
      } catch (error: ApiError) {
        _messages.send(error.userMessage)
      } finally {
        isMarkingAll = false
      }
    }
  }

  // 초대 수락 · 거절

  /** 초대 알림이면 버튼을 보일지, 결과를 보일지. 초대가 아니면 null */
  fun inviteState(item: AppNotification): InviteState? {
    if (item.kind != NotificationKind.COLLAB_INVITE || item.target != NotificationTarget.ARCHIVE || item.targetId == null) return null
    outcomes[item.notificationId]?.let { return InviteState.Answered(it) }
    return InviteState.Pending(busy = respondingId == item.notificationId)
  }

  /** 수락하면 읽음으로 바꾸고 그 아카이브로 들어가요 */
  fun accept(item: AppNotification) {
    val archiveId = item.targetId ?: return
    if (respondingId != null) return
    respondingId = item.notificationId
    viewModelScope.launch {
      try {
        Api.client.data(ArchiveApi.acceptCollaboration(archiveId))
        record(InviteOutcome.ACCEPTED, item)
        markRead(item)
        open(archiveId)
      } catch (error: ApiError) {
        when (error.code) {
          // 다른 기기에서 이미 수락했어요 — 그대로 들어가요
          ApiErrorCode.ALREADY_COLLABORATOR -> {
            record(InviteOutcome.ACCEPTED, item)
            markRead(item)
            open(archiveId)
          }
          ApiErrorCode.NOT_COLLABORATOR -> unavailable(item, "취소됐거나 이미 거절한 초대예요.")
          ApiErrorCode.COLLABORATION_CLOSED -> unavailable(item, "공동 편집이 끝난 아카이브라 함께할 수 없어요.")
          ApiErrorCode.ARCHIVE_NOT_FOUND -> unavailable(item, "지워진 아카이브예요.")
          else -> _messages.send(error.userMessage)
        }
      } finally {
        respondingId = null
      }
    }
  }

  /** 거절하면 서버에서 초대가 지워져요. 다시 함께하려면 새로 초대받아야 해요 */
  fun decline(item: AppNotification) {
    val archiveId = item.targetId ?: return
    if (respondingId != null) return
    respondingId = item.notificationId
    viewModelScope.launch {
      try {
        Api.client.execute(ArchiveApi.declineCollaboration(archiveId))
        record(InviteOutcome.DECLINED, item)
        markRead(item)
      } catch (error: ApiError) {
        when (error.code) {
          ApiErrorCode.ALREADY_COLLABORATOR -> {
            record(InviteOutcome.ACCEPTED, item)
            markRead(item)
            _messages.send("이미 수락한 초대예요. 빠지려면 아카이브 설정에서 나가기를 눌러 주세요.")
          }
          ApiErrorCode.NOT_COLLABORATOR, ApiErrorCode.ARCHIVE_NOT_FOUND -> unavailable(item, "이미 처리됐거나 사라진 초대예요.")
          else -> _messages.send(error.userMessage)
        }
      } finally {
        respondingId = null
      }
    }
  }

  private suspend fun unavailable(item: AppNotification, message: String) {
    record(InviteOutcome.UNAVAILABLE, item)
    markRead(item)
    _messages.send(message)
  }

  private fun record(outcome: InviteOutcome, item: AppNotification) {
    outcomes[item.notificationId] = outcome
    InviteOutcome.save(prefs, outcomes.toMap())
  }

  /** 상세를 받아 요약으로 들어가요 (목록에서 들어갈 때와 같은 화면) */
  fun openArchive(archiveId: Long) { viewModelScope.launch { open(archiveId) } }

  private suspend fun open(archiveId: Long) {
    try {
      _openArchive.send(Api.client.data(ArchiveApi.archive(archiveId)).summary)
    } catch (error: ApiError) {
      _messages.send(error.userMessage)
    }
  }

  private companion object {
    const val PREFS = "eg_notifications"
  }
}

private val ReadAction = Color(0xFF2F6E55)
private val BodyColor = Color(0xFF5E4636)
private val AcceptFill = Color(0xFF8CC47E)
private val AcceptText = Color(0xFF22331C)

/** 종류별 픽셀 그림 · 바탕 (디자인 '알림') */
@get:DrawableRes
internal val NotificationKind.iconRes: Int
  get() = when (this) {
    NotificationKind.COLLAB_INVITE -> R.drawable.pixel_icon_archive
    NotificationKind.CAPSULE_UNLOCK, NotificationKind.CAPSULE_OPENED -> R.drawable.capsule_jar_grown_clear
    NotificationKind.CAPSULE_RECEIVED -> R.drawable.capsule_jar_seed_clear
    NotificationKind.WARNING, NotificationKind.UNKNOWN -> R.drawable.pixel_icon_mymenu
  }

internal val NotificationKind.iconBackground: Color
  get() = when (this) {
    NotificationKind.COLLAB_INVITE, NotificationKind.CAPSULE_RECEIVED -> EG.greenTint
    NotificationKind.CAPSULE_UNLOCK, NotificationKind.CAPSULE_OPENED -> EG.warningTint
    NotificationKind.WARNING -> EG.errorTint
    NotificationKind.UNKNOWN -> EG.surfaceSunken
  }

@Composable
internal fun KindIcon(kind: NotificationKind, plain: Boolean = false) {
  val shape = RoundedCornerShape(14.dp)
  // plain: 바탕 없이 그림만 (알림 설정)
  val box = if (plain) Modifier.size(44.dp) else Modifier.size(44.dp).clip(shape).background(kind.iconBackground)
  Box(box, contentAlignment = Alignment.Center) {
    Image(
      bitmap = ImageBitmap.imageResource(kind.iconRes),
      contentDescription = null,
      filterQuality = FilterQuality.None,
      modifier = Modifier.size(if (plain) 40.dp else 34.dp),
    )
  }
}

/**
 * 알림 — 디자인 캔버스 '알림' (NOTI-01, iOS `NotificationListView.swift`)
 * 마이 메뉴 오른쪽 위 종 버튼으로 들어와요. 최근 순, 안 읽은 알림은 진한 테두리 + 빨간 점
 * 누르면 읽음, 오른쪽 위 '모두 읽음' (NOTI-04). 공동 편집 초대에는 수락 · 거절 (NOTI-02)
 * 눌러 이동: 아카이브 → 아카이브 화면 (수락한 초대만), 타임캡슐 → 타임캡슐 탭, 경고 → 경고 안내 (NOTI-05)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationListScreen() {
  val context = LocalContext.current
  val viewModel = viewModel { NotificationListViewModel(context) }
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()
  val serverUnread by UnreadNotifications.count.collectAsState()
  var declining by remember { mutableStateOf<AppNotification?>(null) }
  var warning by remember { mutableStateOf<AppNotification?>(null) }
  val listState = rememberLazyListState()
  LaunchedEffect(viewModel.reloads) { if (viewModel.reloads > 1) listState.scrollToItem(0) }

  LaunchedEffect(viewModel) {
    launch { viewModel.openArchive.collect { backStack.add(ArchiveDetailKey(it)) } }
    viewModel.messages.collect { toast.show(it) }
  }

  // 서버 기준 안 읽은 개수. 아직 못 받아 왔으면 화면에 있는 것으로
  val unreadCount = maxOf(serverUnread, viewModel.unreadCount)

  /** 줄을 누르면 읽음으로 바꾸고 알림이 가리키는 곳으로 */
  fun open(item: AppNotification) {
    viewModel.markReadLater(item)
    if (item.kind == NotificationKind.WARNING || item.target == NotificationTarget.SANCTION) {
      warning = item
      return
    }
    when (item.target) {
      NotificationTarget.ARCHIVE -> {
        // 초대는 수락한 뒤에만 들어갈 수 있어요. 답하기 전에는 줄 안의 버튼으로
        val invite = viewModel.inviteState(item)
        if (invite != null && invite != InviteState.Answered(InviteOutcome.ACCEPTED)) return
        item.targetId?.let(viewModel::openArchive)
      }
      // 타임캡슐 탭으로 가서 그 캡슐 상세를 바로 열어요 (id가 없으면 탭까지만)
      NotificationTarget.TIME_CAPSULE -> {
        val id = item.targetId
        if (id != null) {
          openCapsuleDetail(backStack, id)
        } else {
          TabRequests.select(GardenTab.TIME_CAPSULE)
          while (backStack.size > 1 && backStack.last() != MainTabs) backStack.removeLastOrNull()
        }
      }
      NotificationTarget.SANCTION, NotificationTarget.UNKNOWN, null -> Unit
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .egPixelBackground(EGPattern.MY)
      .windowInsetsPadding(WindowInsets.statusBars),
  ) {
    Column(Modifier.fillMaxSize()) {
      ScreenHeader(
        "알림",
        onBack = { backStack.removeLastOrNull() },
        badge = {
          NotificationApi.badgeText(unreadCount)?.let { text ->
            Text(
              text,
              style = EGFont.body(13.sp, FontWeight.Bold),
              color = Color.White,
              modifier = Modifier
                .background(EG.badge, CircleShape)
                .padding(horizontal = 9.dp, vertical = 2.dp)
                .clearAndSetSemantics { contentDescription = "안 읽은 알림 ${unreadCount}개" },
            )
          }
        },
      ) {
        if (viewModel.phase == NotificationListViewModel.Phase.Loaded) {
          val enabled = unreadCount > 0 && !viewModel.isMarkingAll
          Text(
            "모두 읽음",
            style = EGFont.body(14.sp, FontWeight.Bold),
            color = if (unreadCount > 0) ReadAction else EG.textSecondary,
            modifier = Modifier
              .heightIn(min = 44.dp)
              .clip(CircleShape)
              .clickable(enabled = enabled, role = Role.Button, onClick = viewModel::markAllRead)
              .padding(horizontal = 8.dp, vertical = 12.dp),
          )
        }
      }
      when (val phase = viewModel.phase) {
        NotificationListViewModel.Phase.Loading -> EGLoadingView(Modifier.fillMaxSize())
        is NotificationListViewModel.Phase.Failed ->
          EGErrorStateView(phase.error, Modifier.fillMaxSize(), retry = viewModel::retry, back = { backStack.removeLastOrNull() })
        NotificationListViewModel.Phase.Loaded -> PullToRefreshBox(viewModel.isRefreshing, viewModel::refresh, Modifier.fillMaxSize()) {
          if (viewModel.items.isEmpty()) {
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
              EGEmptyStateView("아직 알림이 없어요", "공동 편집 초대나 타임캡슐 소식이 오면 여기에 모여요.", Modifier.padding(top = EGEmptyStateTop))
            }
          } else {
            LazyColumn(
              Modifier.fillMaxSize(),
              state = listState,
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              itemsIndexed(viewModel.items, key = { _, item -> item.notificationId }) { index, item ->
                if (index == viewModel.items.lastIndex) LaunchedEffect(item.notificationId) { viewModel.loadMore() }
                NotificationRow(
                  item,
                  invite = viewModel.inviteState(item),
                  onAccept = { viewModel.accept(item) },
                  onDecline = { declining = item },
                  onOpen = { open(item) },
                )
              }
              if (viewModel.isLoadingMore) {
                item(key = "more") {
                  Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = EG.textSecondary, strokeWidth = 2.dp)
                  }
                }
              }
            }
          }
        }
      }
    }
    EGToastHost(toast, bottomInset = 32.dp)
  }

  declining?.let { item ->
    EGConfirmDialog(
      title = "초대를 거절할까요?",
      message = "거절하면 초대가 사라져요. 다시 함께하려면 새로 초대받아야 해요.",
      confirmTitle = "거절하기",
      onConfirm = {
        declining = null
        viewModel.decline(item)
      },
      onDismiss = { declining = null },
    )
  }
  warning?.let { item -> WarningNoticeSheet(item, onDismiss = { warning = null }) }
}

// 알림 한 줄

@Composable
private fun NotificationRow(
  item: AppNotification,
  invite: InviteState?,
  onAccept: () -> Unit,
  onDecline: () -> Unit,
  onOpen: () -> Unit,
) {
  val shape = RoundedCornerShape(18.dp)
  Box {
    Column(
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(if (item.isRead) EG.surfaceSunken else EG.surface)
        .border(2.dp, if (item.isRead) EG.lineSoft else EG.outline, shape)
        .clickable(role = Role.Button, onClick = onOpen)
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      // 그림 · 제목 · 내용 · 시간 (읽기 도구에는 한 덩어리로)
      Row(
        Modifier.semantics(mergeDescendants = true) { if (!item.isRead) stateDescription = "안 읽음" },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        KindIcon(item.kind)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            item.title,
            style = EGFont.body(14.sp, FontWeight.Bold).copy(lineHeight = 20.sp),
            color = EG.textBody,
            modifier = Modifier.padding(end = if (item.isRead) 0.dp else 14.dp),
          )
          if (item.body.isNotBlank()) {
            Text(item.body, style = EGFont.body(13.sp).copy(lineHeight = 19.sp), color = BodyColor)
          }
          Text(RelativeTime.format(item.createdAt), style = EGFont.body(12.sp), color = EG.textSecondary)
        }
      }
      when (invite) {
        is InviteState.Pending -> Row(
          Modifier.padding(start = 56.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          InviteButton("수락", "초대 수락", AcceptFill, AcceptText, enabled = !invite.busy, onClick = onAccept)
          InviteButton("거절", "초대 거절", EG.surface, EG.textBody, enabled = !invite.busy, onClick = onDecline)
          if (invite.busy) CircularProgressIndicator(Modifier.size(18.dp), color = EG.textSecondary, strokeWidth = 2.dp)
        }
        is InviteState.Answered -> Text(
          invite.outcome.label,
          style = EGFont.body(13.sp, FontWeight.Bold),
          color = if (invite.outcome == InviteOutcome.ACCEPTED) ReadAction else EG.textSecondary,
          modifier = Modifier.padding(start = 56.dp),
        )
        null -> Unit
      }
    }
    if (!item.isRead) {
      Box(
        Modifier
          .align(Alignment.TopEnd)
          .padding(top = 16.dp, end = 14.dp)
          .size(10.dp)
          .background(EG.badge, CircleShape),
      )
    }
  }
}

/** 디자인 '알림' 초대 버튼 — 높이 40 알약, 2px 테두리, 아래 3px 그림자 */
@Composable
private fun InviteButton(text: String, label: String, fill: Color, textColor: Color, enabled: Boolean, onClick: () -> Unit) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  Box(Modifier.alpha(if (enabled) 1f else 0.6f)) {
    Box(Modifier.matchParentSize().padding(top = 3.dp).background(EG.outline, CircleShape))
    Box(
      Modifier
        .padding(bottom = 3.dp)
        .offset(y = if (pressed && enabled) 3.dp else 0.dp)
        .height(40.dp)
        .clip(CircleShape)
        .background(fill)
        .border(2.dp, EG.outline, CircleShape)
        .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }
        .padding(horizontal = 16.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(text, style = EGFont.display(15.sp), color = textColor)
    }
  }
}
