package com.ysj.evergarden.ui.archive

import android.content.Context
import android.net.Uri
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.app.AppSession
import com.ysj.evergarden.archive.ArchiveApi
import com.ysj.evergarden.archive.ArchiveDecoration
import com.ysj.evergarden.archive.ArchiveDetail
import com.ysj.evergarden.archive.ArchiveDetailStyle
import com.ysj.evergarden.archive.ArchiveItem
import com.ysj.evergarden.archive.ArchivePage
import com.ysj.evergarden.archive.ArchivePaging
import com.ysj.evergarden.archive.ArchiveRealtime
import com.ysj.evergarden.archive.ArchiveRealtimeEvent
import com.ysj.evergarden.archive.ArchiveSlots
import com.ysj.evergarden.archive.ArchiveSummary
import com.ysj.evergarden.archive.ArchiveText
import com.ysj.evergarden.archive.CollaborationStatus
import com.ysj.evergarden.archive.CollaboratorRole
import com.ysj.evergarden.archive.CollaboratorStatus
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGBanner
import com.ysj.evergarden.designsystem.EGBannerKind
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.TripDetailKey
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * 아카이브 보기 상태 (ARCH-05, iOS `ArchiveDetailModel`)
 * - 목록에서 받은 요약으로 머리띠를 먼저 그리고, 상세를 받으면 쪽을 채워요
 * - 사진 주소는 1시간 뒤 만료되는 서명 주소라 화면에 들어올 때마다 새로 받아요
 * - 사진 넣기도 여기서 — 테마 장수에 맞는 쪽 · 자리로 담고, 다시 받아서 새 사진이 있는 쪽으로 넘겨요
 * - 꾸미기 · 설정 · 함께 꾸미는 사람도 이 상태를 함께 써요
 * - 공동 편집 중(OPEN)이면 실시간 연결로 다른 사람이 바꾼 것을 바로 받아 그려요 (ARCH-12)
 */
class ArchiveDetailViewModel(
  private var summary: ArchiveSummary,
  created: ArchiveDetail?,
  context: Context,
) : ViewModel() {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
  }

  val archiveId = summary.archiveId
  var detail by mutableStateOf<ArchiveDetail?>(null)
    private set
  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  var pages by mutableStateOf(listOf(ArchivePage(0, emptyList(), emptyList())))
    private set
  /** 지금 보고 있는 쪽 (0부터) — 보기 · 꾸미기가 함께 써요 */
  var currentPage by mutableIntStateOf(0)

  val upload = ArchiveMediaUpload(context)
  /** '다시 시도'에 쓸 마지막 선택 */
  private var lastPicked: List<Uri> = emptyList()

  private val _messages = Channel<String>(Channel.BUFFERED)
  val messages = _messages.receiveAsFlow()

  // 실시간 공동 편집

  val realtime = ArchiveRealtime(archiveId).also { realtime ->
    realtime.onEvent = ::handleRealtime
    realtime.onResync = { load() }
  }
  /** 다른 사람이 방금 바꾼 것 — 내가 고르고 있던 거면 꾸미기에서 알려요 */
  var remoteNotice by mutableStateOf<RemoteNotice?>(null)
    private set
  val myUserId get() = AppSession.profile.value?.userId

  init {
    if (created != null) {
      apply(created)
      phase = Phase.Loaded
    }
  }

  val theme get() = detail?.theme ?: summary.theme
  val designKey get() = detail?.designKey ?: summary.designKey
  val title get() = detail?.title ?: summary.title
  val items: List<ArchiveItem> get() = pages.flatMap { it.items }
  val isReadOnly get() = detail?.isReadOnly ?: summary.isReadOnly
  val canAddMedia get() = !isReadOnly && detail != null
  val isOwner get() = (detail?.summary ?: summary).isOwner

  /** 설정 — 만든 사람은 늘(일정 · 삭제), 함께 만드는 사람은 편집 중일 때만 (이름 · 테마) */
  val canOpenSettings: Boolean
    get() {
      val detail = detail ?: return false
      return detail.myRole == CollaboratorRole.OWNER || !detail.isReadOnly
    }

  val subtitle: String
    get() = detail?.let { ArchiveText.subtitle(it.startDate, it.endDate, it.items) }
      ?: listOfNotNull(ArchiveText.period(summary.startDate, summary.endDate), "사진 ${summary.itemCount}").joinToString(" · ")

  /** 지금 접속해 있는 사람 수 (나 포함) */
  val liveEditorCount get() = realtime.activeEditors.size

  /** 함께하는 사람 — 나간 사람은 빼요 */
  val members get() = detail?.collaborators.orEmpty().filter { it.status == CollaboratorStatus.JOINED }

  suspend fun load() {
    try {
      apply(Api.client.data(ArchiveApi.archive(archiveId)))
      phase = Phase.Loaded
    } catch (e: ApiError) {
      if (detail == null) phase = Phase.Failed(e) else _messages.send(e.userMessage)
    }
  }

  fun retry() {
    phase = Phase.Loading
    viewModelScope.launch { load() }
  }

  /** 서버가 돌려준 상세로 화면을 다시 그림 (꾸미기 · 설정에서도 써요) */
  fun apply(detail: ArchiveDetail) {
    this.detail = detail
    summary = detail.summary
    pages = ArchivePaging.pages(detail.theme, detail.items, detail.decorations)
    currentPage = currentPage.coerceIn(0, pages.size - 1)
  }

  /** 한 건 저장 결과를 바꿔 끼움 */
  fun replaceItem(item: ArchiveItem) {
    val detail = detail ?: return
    if (detail.items.none { it.itemId == item.itemId }) return
    apply(detail.copy(items = detail.items.map { if (it.itemId == item.itemId) item else it }))
  }

  /** 스티커 붙이기 · 바꾸기 결과를 넣거나 바꿔 끼움 (zOrder 순서 유지) */
  fun upsertDecoration(decoration: ArchiveDecoration) {
    val detail = detail ?: return
    val rest = detail.decorations.filterNot { it.decorationId == decoration.decorationId }
    val next = if (rest.size == detail.decorations.size) {
      detail.decorations + decoration
    } else {
      detail.decorations.map { if (it.decorationId == decoration.decorationId) decoration else it }
    }
    apply(detail.copy(decorations = next.sortedBy { it.zOrder }))
  }

  fun removeDecoration(id: Long) {
    val detail = detail ?: return
    apply(detail.copy(decorations = detail.decorations.filterNot { it.decorationId == id }))
  }

  /** 잠깐 알림 (토스트) */
  fun message(text: String) {
    _messages.trySend(text)
  }

  // 사진 넣기

  fun addMedia(uris: List<Uri>) {
    if (uris.isEmpty() || upload.isRunning) return
    lastPicked = uris
    viewModelScope.launch {
      val needsCover = detail?.coverImageUrl == null
      val theme = theme
      val pages = pages
      val added = upload.run(uris, archiveId, needsCover) { count -> ArchiveSlots.newLayouts(count, theme, pages) }
      val first = added.firstOrNull() ?: return@launch
      load()
      ArchiveEvents.changed()
      ArchivePaging.pageIndex(first.itemId, this@ArchiveDetailViewModel.pages)?.let { currentPage = it }
    }
  }

  fun retryUpload() = addMedia(lastPicked)

  // 실시간

  /** 공동 편집 중일 때만 붙어요. 화면을 떠나거나 끝나면 끊어요 */
  fun syncRealtime(status: CollaborationStatus?) {
    if (status == CollaborationStatus.OPEN) realtime.start(viewModelScope) else realtime.stop()
  }

  fun stopRealtime() = realtime.stop()

  fun clearRemoteNotice() {
    remoteNotice = null
  }

  private fun handleRealtime(event: ArchiveRealtimeEvent) {
    val fromOther = event.actor?.userId != null && event.actor.userId != myUserId
    when (val kind = event.kind) {
      is ArchiveRealtimeEvent.Kind.ItemsAdded -> {
        val detail = detail ?: return
        val known = detail.items.map { it.itemId }.toSet()
        val fresh = kind.items.filterNot { it.itemId in known }
        if (fresh.isNotEmpty()) apply(detail.copy(items = (detail.items + fresh).sortedBy { it.sortOrder }))
      }
      is ArchiveRealtimeEvent.Kind.ItemUpdated -> {
        replaceItem(kind.item)
        if (fromOther) remoteNotice = RemoteNotice(event.actor!!.nickname, itemId = kind.item.itemId)
      }
      is ArchiveRealtimeEvent.Kind.ItemRemoved -> {
        val detail = detail ?: return
        apply(detail.copy(items = detail.items.filterNot { it.itemId == kind.itemId }))
      }
      is ArchiveRealtimeEvent.Kind.LayoutReplaced -> {
        val detail = detail ?: return
        apply(detail.copy(items = kind.items.sortedBy { it.sortOrder }))
      }
      is ArchiveRealtimeEvent.Kind.DecorationAdded -> upsertDecoration(kind.decoration)
      is ArchiveRealtimeEvent.Kind.DecorationUpdated -> {
        upsertDecoration(kind.decoration)
        if (fromOther) remoteNotice = RemoteNotice(event.actor!!.nickname, decorationId = kind.decoration.decorationId)
      }
      is ArchiveRealtimeEvent.Kind.DecorationRemoved -> removeDecoration(kind.decorationId)
      ArchiveRealtimeEvent.Kind.CoverChanged, ArchiveRealtimeEvent.Kind.ArchiveUpdated ->
        if (fromOther) viewModelScope.launch { load() }
      ArchiveRealtimeEvent.Kind.CollaborationClosed -> {
        realtime.stop()
        viewModelScope.launch { load() }
      }
      is ArchiveRealtimeEvent.Kind.EditorJoined -> {
        // 새로 들어온 사람이면 참여자 목록을 다시 받아요
        val joined = detail?.collaborators.orEmpty().any { it.userId == kind.editor.userId && it.status == CollaboratorStatus.JOINED }
        if (!joined) viewModelScope.launch { load() }
      }
      is ArchiveRealtimeEvent.Kind.EditorLeft -> Unit
    }
  }

  override fun onCleared() {
    realtime.stop()
  }
}

/** 다른 사람이 방금 바꾼 사진(itemId) 또는 스티커(decorationId) — 같은 내용이 또 와도 새 알림이라 data class가 아니에요 */
class RemoteNotice(val nickname: String, val itemId: Long? = null, val decorationId: Long? = null)

private val Cream = Color(0xFFFFF1DC)
private val Ink = Color(0xFF2E1D12)
private val Brown = Color(0xFF3B2A1E)

/**
 * 아카이브 보기 (ARCH-05) — 테마별 쪽을 옆으로 넘겨 봐요 (iOS `ArchiveDetailView`)
 * 머리띠(제목 · 기간 · 사진 수 · 일정 연결 · 함께하는 사람) → 쪽 → 쪽 넘김
 * - 사진 · 영상을 누르면 크게 보기
 * - 꾸미기 · 설정은 이 화면 위에 전체 화면으로 열고 같은 상태를 함께 써요
 * - 공동 편집이 끝난 아카이브는 보기만 (꾸미기 없음). 설정에서 지우면 목록으로 돌아가요
 */
@Composable
fun ArchiveDetailScreen(archive: ArchiveSummary) {
  val context = LocalContext.current.applicationContext
  val viewModel = viewModel(key = "archive-${archive.archiveId}") {
    ArchiveDetailViewModel(archive, ArchiveEvents.takeCreated(archive.archiveId), context)
  }
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()
  val scope = rememberCoroutineScope()
  var viewing by remember { mutableStateOf<ArchiveItem?>(null) }
  var mode by rememberSaveable { mutableStateOf(DetailMode.VIEW) }
  val style = ArchiveDetailStyle.of(viewModel.theme, viewModel.designKey)

  // 들어올 때마다 새로 받아요 (사진 주소가 1시간 뒤 만료돼요)
  LaunchedEffect(viewModel) { viewModel.load() }
  LaunchedEffect(viewModel) { viewModel.messages.collect { toast.show(it) } }
  LaunchedEffect(Unit) { ArchiveEvents.takeDetailMessage()?.let { toast.show(it) } }
  // 공동 편집 중이면 실시간 연결 — 화면을 떠나면 끊어요
  LaunchedEffect(viewModel, viewModel.detail?.collaborationStatus) { viewModel.syncRealtime(viewModel.detail?.collaborationStatus) }
  DisposableEffect(viewModel) { onDispose { viewModel.stopRealtime() } }

  Box(
    Modifier
      .fillMaxSize()
      .background(style.background)
      .then(style.backdrop?.let { Modifier.archiveTiled(it.image, alpha = 0.55f, multiply = true) } ?: Modifier),
  ) {
    Column(Modifier.fillMaxSize()) {
      DetailHeader(
        viewModel,
        style,
        onBack = { backStack.removeLastOrNull() },
        onSettings = { mode = DetailMode.SETTINGS },
      ) { tripId -> backStack.add(TripDetailKey(tripId)) }
      when (val phase = viewModel.phase) {
        ArchiveDetailViewModel.Phase.Loading -> EGLoadingView(Modifier.fillMaxSize())
        is ArchiveDetailViewModel.Phase.Failed -> EGErrorStateView(
          phase.error,
          Modifier.fillMaxSize(),
          retry = viewModel::retry,
          back = { backStack.removeLastOrNull() },
        )
        ArchiveDetailViewModel.Phase.Loaded -> {
          val pages = viewModel.pages
          val pager = rememberPagerState(initialPage = viewModel.currentPage) { pages.size }
          // 꾸미기에서 넘긴 쪽 · 새 사진이 들어간 쪽으로 따라가고, 손으로 넘긴 쪽은 상태에 적어요
          LaunchedEffect(viewModel.currentPage, pages.size) {
            val target = viewModel.currentPage.coerceIn(0, pages.size - 1)
            if (pager.currentPage != target) pager.scrollToPage(target)
          }
          LaunchedEffect(pager.currentPage) { viewModel.currentPage = pager.currentPage }
          Column(
            Modifier.fillMaxSize().navigationBarsPadding().padding(top = if (viewModel.isReadOnly) 0.dp else 18.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            if (viewModel.isReadOnly) {
              EGBanner(EGBannerKind.WARNING, "공동 편집이 끝난 아카이브예요.", Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), title = "보기만 할 수 있어요")
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { pages[it].index }) { index ->
              Box(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 8.dp), contentAlignment = Alignment.TopCenter) {
                ArchivePageView(
                  pages[index],
                  pages.size,
                  viewModel.theme,
                  viewModel.designKey,
                  viewModel.detail?.startDate,
                  onOpen = { viewing = it },
                  emptyHint = if (viewModel.canAddMedia) "'꾸미기'에서 첫 사진을 담아 보세요" else "아직 담긴 사진이 없어요",
                )
              }
            }
            if (pages.size > 1) {
              Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                ArchivePageButton("‹", "이전 쪽", pager.currentPage > 0) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }
                Text(
                  "${pager.currentPage + 1} / ${pages.size} 쪽",
                  style = EGFont.body(13.sp, FontWeight.Bold).copy(shadow = Shadow(Ink.copy(alpha = 0.6f), Offset(0f, 2f))),
                  color = Cream,
                )
                ArchivePageButton("›", "다음 쪽", pager.currentPage < pages.size - 1) { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
              }
            }
            if (viewModel.canAddMedia) {
              EGButton(
                "꾸미기",
                { mode = DetailMode.EDIT },
                Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp)
                  .semantics { contentDescription = "꾸미기, 사진 넣기 · 옮기기 · 캡션 · 대표 사진" },
              )
            }
          }
        }
      }
    }
    when (mode) {
      DetailMode.VIEW -> Unit
      DetailMode.EDIT -> ArchiveEditScreen(
        viewModel,
        onDone = { mode = DetailMode.VIEW },
        // 공동 편집에서 나감 → 내 목록에서 빠져요
        onLeft = {
          mode = DetailMode.VIEW
          ArchiveEvents.changed()
          backStack.removeLastOrNull()
        },
      )
      DetailMode.SETTINGS -> ArchiveSettingsScreen(
        viewModel,
        onClose = { mode = DetailMode.VIEW },
        onDeleted = {
          mode = DetailMode.VIEW
          backStack.removeLastOrNull()
        },
      )
    }
    EGToastHost(toast)
  }

  // 공동 편집이 끝남 → 보기만
  var wasReadOnly by remember { mutableStateOf<Boolean?>(null) }
  LaunchedEffect(viewModel.detail?.isReadOnly) {
    val now = viewModel.detail?.isReadOnly ?: return@LaunchedEffect
    if (wasReadOnly == false && now) toast.show("공동 편집이 끝났어요. 이제 보기만 할 수 있어요.")
    wasReadOnly = now
  }
  // 상세를 다시 받아 설정을 열 수 없게 되면 닫아요
  LaunchedEffect(viewModel.canOpenSettings, viewModel.canAddMedia) {
    if (mode == DetailMode.SETTINGS && viewModel.detail != null && !viewModel.canOpenSettings) mode = DetailMode.VIEW
    if (mode == DetailMode.EDIT && viewModel.detail != null && !viewModel.canAddMedia) mode = DetailMode.VIEW
  }

  viewing?.let { item ->
    ArchiveMediaViewer(ViewerPage.of(viewModel.items), item.itemId) { viewing = null }
  }
}

/** 보기 위에 겹쳐 여는 화면 */
private enum class DetailMode { VIEW, EDIT, SETTINGS }

/** ‹ › 쪽 넘김 버튼 */
@Composable
internal fun ArchivePageButton(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
  Box(
    Modifier
      .alpha(if (enabled) 1f else 0.45f)
      .size(36.dp, 39.dp)
      .semantics { contentDescription = label },
  ) {
    Box(Modifier.offset(y = 3.dp).size(36.dp).background(EG.outline, CircleShape))
    Box(
      Modifier
        .size(36.dp)
        .background(EG.surface, CircleShape)
        .border(2.dp, EG.outline, CircleShape)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
      contentAlignment = Alignment.Center,
    ) { Text(symbol, style = EGFont.display(18.sp), color = Brown, modifier = Modifier.clearAndSetSemantics {}) }
  }
}

/** 머리띠 — 테마 색 + (책) 빗금 */
@Composable
private fun DetailHeader(
  viewModel: ArchiveDetailViewModel,
  style: ArchiveDetailStyle,
  onBack: () -> Unit,
  onSettings: () -> Unit,
  onTrip: (Long) -> Unit,
) {
  Column(
    Modifier
      .fillMaxWidth()
      .background(style.headerColor)
      .clipToBounds()
      .drawBehind {
        if (style.headerStripes) {
          var x = -size.height
          while (x < size.width) {
            drawLine(Color.Black.copy(alpha = 0.05f), Offset(x, size.height), Offset(x + size.height, 0f), 3.dp.toPx())
            x += 6.dp.toPx()
          }
        }
        drawRect(Color.Black.copy(alpha = 0.12f), Offset(0f, size.height - 14.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 10.dp.toPx()))
        drawRect(Ink, Offset(0f, size.height - 4.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 4.dp.toPx()))
      }
      .windowInsetsPadding(WindowInsets.statusBars)
      .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 22.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        Modifier.size(44.dp).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "뒤로" },
        contentAlignment = Alignment.Center,
      ) { EGIcon(R.drawable.ic_back, tint = Cream, size = 19.dp) }
      Spacer(Modifier.weight(1f))
      Text(
        style.badge,
        style = EGFont.body(12.sp, FontWeight.Bold).copy(letterSpacing = 1.sp, shadow = Shadow(Ink.copy(alpha = 0.45f), Offset(0f, 2f))),
        color = Cream,
        modifier = Modifier
          .border(1.5.dp, Cream.copy(alpha = 0.7f), RoundedCornerShape(50))
          .padding(horizontal = 10.dp, vertical = 3.dp),
      )
      Spacer(Modifier.weight(1f))
      if (viewModel.canOpenSettings) {
        Box(
          Modifier.size(44.dp).clickable(role = Role.Button, onClick = onSettings).semantics { contentDescription = "아카이브 설정" },
          contentAlignment = Alignment.Center,
        ) { EGIcon(R.drawable.ic_settings, tint = Cream, size = 20.dp) }
      } else {
        // 가운데 맞춤용
        Spacer(Modifier.size(44.dp))
      }
    }
    Text(
      viewModel.title,
      style = EGFont.display(30.sp).copy(shadow = Shadow(Ink, Offset(0f, 6f))),
      color = Cream,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.semantics { heading() },
    )
    Text(
      viewModel.subtitle,
      style = EGFont.body(13.sp, FontWeight.Bold).copy(shadow = Shadow(Ink.copy(alpha = 0.55f), Offset(0f, 2f))),
      color = Color(0xFFFFF6E8),
    )
    HeaderChips(viewModel, onTrip)
  }
}


@Composable
private fun HeaderChips(viewModel: ArchiveDetailViewModel, onTrip: (Long) -> Unit) {
  val detail = viewModel.detail ?: return
  val tripId = detail.linkedTripId
  val members = viewModel.members
  val status = detail.collaborationStatus
  val showMembers = status != CollaborationStatus.NONE && members.isNotEmpty()
  if (tripId == null && !showMembers) return
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    if (tripId != null) {
      Box(Modifier.height(35.dp)) {
        Box(Modifier.matchParentSize().padding(top = 3.dp).background(EG.outline, RoundedCornerShape(50)))
        Row(
          Modifier
            .height(32.dp)
            .background(Cream, RoundedCornerShape(50))
            .border(2.dp, EG.outline, RoundedCornerShape(50))
            .clickable(role = Role.Button, onClickLabel = "연결된 여행 일정 열기") { onTrip(tripId) }
            .padding(horizontal = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          EGIcon(R.drawable.ic_link, tint = Brown, size = 12.dp)
          Text("일정 연결됨", style = EGFont.body(12.sp, FontWeight.Bold), color = Brown)
        }
      }
    }
    if (showMembers) {
      Row(
        Modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-6).dp), modifier = Modifier.clearAndSetSemantics {}) {
          members.take(3).forEach { member ->
            Box(
              Modifier.size(22.dp).background(ArchiveMemberColors.color(member.userId), CircleShape).border(2.dp, Cream, CircleShape),
              contentAlignment = Alignment.Center,
            ) { Text(member.nickname.take(1), style = EGFont.body(10.sp, FontWeight.Bold), color = Brown) }
          }
        }
        Text(
          when {
            status == CollaborationStatus.CLOSED -> "공동 편집 종료 · 보기만"
            members.size > 1 -> "${members.size}명이 함께 만드는 중"
            // 초대만 했거나 다른 사람이 모두 나갔을 때
            else -> "공동 편집 중 · 아직 혼자예요"
          },
          style = EGFont.body(12.sp, FontWeight.Bold),
          color = Cream,
        )
      }
    }
  }
}
