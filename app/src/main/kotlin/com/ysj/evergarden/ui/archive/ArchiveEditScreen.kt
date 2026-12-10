package com.ysj.evergarden.ui.archive

import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.drawBehind
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ysj.evergarden.R
import com.ysj.evergarden.archive.ArchiveDecoration
import com.ysj.evergarden.archive.ArchiveItem
import com.ysj.evergarden.archive.ArchiveLayout
import com.ysj.evergarden.archive.ArchiveLayoutLimit
import com.ysj.evergarden.archive.ArchivePage
import com.ysj.evergarden.archive.ArchivePaging
import com.ysj.evergarden.archive.ArchiveSticker
import com.ysj.evergarden.archive.ArchiveStickerSize
import com.ysj.evergarden.archive.ArchiveTheme
import com.ysj.evergarden.archive.ArchiveRealtime
import com.ysj.evergarden.archive.CollaborationStatus
import com.ysj.evergarden.archive.MediaLimit
import com.ysj.evergarden.archive.MediaType
import com.ysj.evergarden.archive.PolaroidFrame
import com.ysj.evergarden.archive.ScrapTape
import com.ysj.evergarden.designsystem.EGBanner
import com.ysj.evergarden.designsystem.EGBannerKind
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGConfirmDialog
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

private val EditBackground = Color(0xFFEDE6DA)
private val Panel = Color(0xFFFBF4E8)
private val EditInk = Color(0xFF5A3E2B)
private val Brown = Color(0xFF3B2A1E)
private val DarkBrown = Color(0xFF4A3426)
private val Paper = Color(0xFFFFFAF2)
private val HandleBlue = Color(0xFF3E7CB1)
private val RemoveRed = Color(0xFFE07A72)
private val CoverYellow = Color(0xFFF9D58C)
private val LiveGreen = Color(0xFF3FA34D)

/**
 * 아카이브 꾸미기 (ARCH-06 · ARCH-07 · ARCH-08, iOS `ArchiveEditView`) — 상세 화면 위에 전체 화면으로 열려요
 * - 머리띠: 완료 · 제목 · 저장 상태
 * - 쪽: 폴라로이드 · 스크랩북은 끌어서 옮기기 · 모서리로 크기 · 위 손잡이로 회전
 *       책 · 앨범은 칸을 눌러 고르고 앞 · 뒤로 순서만 바꿔요
 * - 고른 사진 도구: 쪽 위 사진 바로 옆에 작은 줄로 — 캡션 · 쪽/순서 옮기기 · ☆ 대표 · 빼기
 *   (아래 칸이 새로 생기지 않아 쪽 크기가 흔들리지 않아요. 캡션은 키보드 바로 위 입력칸)
 * - 아래: 사진 · 영상 넣기 · 스티커 · 자동 배치(미리 보고 적용)
 * - 스티커: 서랍에서 골라 붙이고, 쪽 위 손잡이로 옮기기 · 크기 · 회전 · 떼기 (모든 테마에서 사진 위)
 * 함께 편집 중이면 머리띠에 접속한 사람 · 초대 버튼, 캔버스 위에 충돌 · 다시 연결 알림을 보여요
 */
@Composable
fun ArchiveEditScreen(archive: ArchiveDetailViewModel, onDone: () -> Unit, onLeft: () -> Unit) {
  val editor = remember(archive) { ArchiveEditModel(archive) }
  var showMembers by remember { mutableStateOf(false) }
  /** 다른 사람이 내가 고르고 있던 걸 방금 바꿈 — 5초 보여요 */
  var conflict by remember { mutableStateOf<RemoteNotice?>(null) }
  var showUploadCard by remember { mutableStateOf(archive.upload.phase != ArchiveMediaUpload.Phase.IDLE) }
  var confirmRemove by remember { mutableStateOf<ArchiveItem?>(null) }
  var caption by remember { mutableStateOf("") }
  /** 도구 줄의 '캡션'을 눌러 키보드 위 입력칸을 연 사진 */
  var captionTarget by remember { mutableStateOf<ArchiveItem?>(null) }
  val focusManager = LocalFocusManager.current

  LaunchedEffect(editor.selectedId) {
    // 캡션을 쓰다가 다른 사진을 고르면 쓰던 사진에 저장해요
    captionTarget?.let { if (it.itemId != editor.selectedId) editor.saveCaption(it, caption) }
    captionTarget = null
    caption = editor.selected?.caption.orEmpty()
  }

  fun saveCaption() {
    focusManager.clearFocus()
    val item = captionTarget ?: return
    captionTarget = null
    editor.saveCaption(item, caption)
  }

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MediaLimit.BATCH)) { uris ->
    if (uris.isEmpty()) return@rememberLauncherForActivityResult
    showUploadCard = true
    archive.addMedia(uris)
  }

  // 시스템 뒤로 — 자동 배치 미리보기면 취소, 아니면 완료와 같아요
  BackHandler {
    if (editor.isPreviewing) {
      editor.cancelAutoArrange()
    } else {
      saveCaption()
      onDone()
    }
  }

  // 공동 편집이 끝남 → 보기만 (보기 화면이 안내를 띄워요)
  LaunchedEffect(archive.isReadOnly) { if (archive.isReadOnly) onDone() }

  LaunchedEffect(archive.remoteNotice) {
    val notice = archive.remoteNotice ?: return@LaunchedEffect
    val mine = (notice.itemId != null && notice.itemId == editor.selectedId) ||
      (notice.decorationId != null && notice.decorationId == editor.selectedStickerId)
    if (!mine) return@LaunchedEffect
    conflict = notice
    delay(5_000)
    if (conflict === notice) conflict = null
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(EditBackground)
      // 아래 화면(보기)으로 손이 새지 않게
      .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } },
  ) {
    // 키보드가 올라와도 쪽은 그대로 — 캡션 입력칸만 키보드 위로 (아래 CaptionBar)
    Column(Modifier.fillMaxSize()) {
      EditHeader(
        archive,
        editor,
        enabled = !editor.isPreviewing,
        onMembers = {
          saveCaption()
          showMembers = true
        },
      ) {
        saveCaption()
        onDone()
      }
      if (editor.isPreviewing) {
        EGBanner(
          EGBannerKind.INFO,
          "적용하기 전에는 저장되지 않아요.",
          Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
          title = "찍은 순서대로 놓아 봤어요",
        )
      }
      Box(Modifier.weight(1f).fillMaxWidth()) {
        EditCanvas(
          editor,
          archive,
          Modifier.fillMaxSize(),
          onCaption = { item ->
            caption = item.caption.orEmpty()
            captionTarget = item
          },
          onBeforeAction = ::saveCaption,
        ) { confirmRemove = it }
        LiveBanner(archive, editor, conflict, Modifier.align(Alignment.TopCenter))
      }
      EditPageControls(editor, archive)

      // 사진 · 스티커를 골라도 아래 칸은 생기지 않아요 — 도구는 쪽 위에
      if (editor.showsStickerDrawer) StickerDrawer(editor)

      EditBottomBar(
        editor,
        uploading = archive.upload.isRunning,
        canArrange = archive.items.size >= 2,
        onPick = {
          saveCaption()
          picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        },
        onBeforeAction = ::saveCaption,
      )
    }

    captionTarget?.let { item ->
      CaptionBar(
        isBook = editor.theme == ArchiveTheme.BOOK,
        caption = caption,
        onCaption = { caption = it.replace("\n", "").take(ArchiveLayoutLimit.CAPTION) },
        onDone = ::saveCaption,
        modifier = Modifier.align(Alignment.BottomCenter).imePadding(),
      )
    }

    AnimatedVisibility(
      showUploadCard,
      Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 90.dp),
      enter = slideInVertically { it } + fadeIn(),
      exit = slideOutVertically { it } + fadeOut(),
    ) {
      ArchiveUploadCard(
        archive.upload,
        onRetry = archive::retryUpload,
        onClose = {
          showUploadCard = false
          archive.upload.reset()
        },
      )
    }
  }

  if (showMembers) {
    ArchiveMembersScreen(
      archive,
      onClose = { showMembers = false },
      onLeft = {
        showMembers = false
        onLeft()
      },
      onClosed = {
        showMembers = false
        onDone()
      },
    )
  }

  confirmRemove?.let { item ->
    EGConfirmDialog(
      title = if (item.media.type == MediaType.VIDEO) "이 영상을 아카이브에서 뺄까요?" else "이 사진을 아카이브에서 뺄까요?",
      message = "사진 파일은 남아 있어요.\n캡션과 자리는 사라져요.",
      confirmTitle = "빼기",
      onConfirm = { editor.remove(item) },
      onDismiss = { confirmRemove = null },
    )
  }
}

// 머리띠

@Composable
private fun EditHeader(
  archive: ArchiveDetailViewModel,
  editor: ArchiveEditModel,
  enabled: Boolean,
  onMembers: () -> Unit,
  onDone: () -> Unit,
) {
  Column(Modifier.fillMaxWidth().background(Panel)) {
    Row(
      Modifier
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(Modifier.alpha(if (enabled) 1f else 0.5f).height(41.dp)) {
        Box(Modifier.matchParentSize().padding(top = 3.dp).background(EditInk, CircleShape))
        Box(
          Modifier
            .height(38.dp)
            .background(Color(0xFF5E8C4A), CircleShape)
            .border(2.dp, EditInk, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onDone)
            .padding(horizontal = 16.dp),
          contentAlignment = Alignment.Center,
        ) { Text("완료", style = EGFont.display(16.sp), color = Color(0xFFFFF6E8)) }
      }
      Column(
        Modifier.weight(1f).semantics(mergeDescendants = true) { heading() },
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(archive.title, style = EGFont.display(18.sp), color = Brown, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
          saveText(archive, editor),
          style = EGFont.body(12.sp, FontWeight.Bold),
          color = if (editor.saveState == ArchiveEditModel.SaveState.FAILED) SelectionRed else EditInk.copy(alpha = 0.7f),
        )
      }
      LiveEditors(archive)
      Box(Modifier.alpha(if (enabled) 1f else 0.5f).size(40.dp, 43.dp)) {
        Box(Modifier.offset(y = 3.dp).size(40.dp).background(EditInk, CircleShape))
        Box(
          Modifier
            .size(40.dp)
            .background(Paper, CircleShape)
            .border(2.dp, EditInk, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onMembers)
            .semantics { contentDescription = "함께 꾸미는 사람 · 초대" },
          contentAlignment = Alignment.Center,
        ) { EGIcon(R.drawable.ic_people, tint = DarkBrown, size = 18.dp) }
      }
    }
    Box(Modifier.fillMaxWidth().height(3.dp).background(EditInk))
  }
}

/** 함께 편집 중이면 접속 상태를 먼저 (저장 실패 · 저장 중은 그대로 보여요) */
private fun saveText(archive: ArchiveDetailViewModel, editor: ArchiveEditModel): String {
  val busy = editor.saveState == ArchiveEditModel.SaveState.FAILED || editor.saveState == ArchiveEditModel.SaveState.SAVING
  if (!busy && archive.detail?.collaborationStatus == CollaborationStatus.OPEN) {
    when {
      archive.realtime.state == ArchiveRealtime.State.RECONNECTING -> return "다시 연결하는 중…"
      archive.realtime.state == ArchiveRealtime.State.LIVE && archive.liveEditorCount > 1 -> return "${archive.liveEditorCount}명 함께 편집 중"
    }
  }
  return when (editor.saveState) {
    ArchiveEditModel.SaveState.IDLE -> "꾸미는 중 · 바꾸면 바로 저장돼요"
    ArchiveEditModel.SaveState.SAVING -> "저장 중…"
    ArchiveEditModel.SaveState.SAVED -> "저장했어요"
    ArchiveEditModel.SaveState.FAILED -> "저장하지 못했어요"
  }
}

/** 지금 접속한 사람 동그라미 (나 빼고 최대 3명, 나는 머리띠 글로 알 수 있어요) */
@Composable
private fun LiveEditors(archive: ArchiveDetailViewModel) {
  val others = archive.realtime.activeEditors.filter { it.userId != archive.myUserId }
  if (archive.realtime.state != ArchiveRealtime.State.LIVE || others.isEmpty()) return
  Row(
    Modifier.clearAndSetSemantics { contentDescription = "지금 접속한 사람 ${others.joinToString(", ") { it.nickname }}" },
    horizontalArrangement = Arrangement.spacedBy((-8).dp),
  ) {
    others.take(3).forEach { editor ->
      Box {
        Box(
          Modifier
            .size(32.dp)
            .background(ArchiveMemberColors.color(editor.userId), CircleShape)
            .border(2.dp, Panel, CircleShape),
          contentAlignment = Alignment.Center,
        ) { Text(editor.nickname.take(1), style = EGFont.body(12.sp, FontWeight.Bold), color = Brown) }
        Box(
          Modifier
            .align(Alignment.BottomEnd)
            .size(10.dp)
            .background(LiveGreen, CircleShape)
            .border(2.dp, Panel, CircleShape),
        )
      }
    }
  }
}

/** 함께 편집 알림 — 다른 사람이 내가 고르고 있는 걸 바꿨을 때 · 연결이 끊겼을 때 */
@Composable
private fun LiveBanner(archive: ArchiveDetailViewModel, editor: ArchiveEditModel, conflict: RemoteNotice?, modifier: Modifier) {
  val reconnecting = archive.realtime.state == ArchiveRealtime.State.RECONNECTING
  val visible = !editor.isPreviewing && (conflict != null || reconnecting)
  AnimatedVisibility(
    visible,
    modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp),
    enter = slideInVertically { -it } + fadeIn(),
    exit = slideOutVertically { -it } + fadeOut(),
  ) {
    val shadow = Modifier.shadow(6.dp, RoundedCornerShape(14.dp), ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.12f))
    if (conflict != null) {
      EGBanner(
        EGBannerKind.WARNING,
        "같은 것을 함께 고치면 나중에 저장된 쪽이 남아요.",
        shadow,
        title = "${conflict.nickname}님이 방금 이 ${if (conflict.itemId != null) "사진을" else "스티커를"} 바꿨어요.",
      )
    } else {
      EGBanner(EGBannerKind.INFO, "다시 연결하면서 최신 상태를 불러오는 중이에요.", shadow, title = "연결이 잠깐 끊겼어요.")
    }
  }
}

// 쪽 넘김

@Composable
private fun EditPageControls(editor: ArchiveEditModel, archive: ArchiveDetailViewModel) {
  val count = editor.pages.size
  val current = archive.currentPage.coerceAtMost(count - 1)
  Row(
    Modifier.fillMaxWidth().padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    EditRoundButton("‹", "이전 쪽", current > 0) {
      editor.clearSelection()
      archive.currentPage = current - 1
    }
    Text("${current + 1} / $count 쪽", style = EGFont.body(13.sp, FontWeight.Bold), color = EditInk)
    EditRoundButton("›", "다음 쪽", current < count - 1) {
      editor.clearSelection()
      archive.currentPage = current + 1
    }
  }
}

@Composable
private fun EditRoundButton(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
  Box(Modifier.alpha(if (enabled) 1f else 0.4f).size(34.dp, 37.dp).semantics { contentDescription = label }) {
    Box(Modifier.offset(y = 3.dp).size(34.dp).background(EditInk, CircleShape))
    Box(
      Modifier
        .size(34.dp)
        .background(Panel, CircleShape)
        .border(2.dp, EditInk, CircleShape)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
      contentAlignment = Alignment.Center,
    ) { Text(symbol, style = EGFont.display(18.sp), color = Brown, modifier = Modifier.clearAndSetSemantics {}) }
  }
}

// 쪽 (꾸미는 판)

/** 손가락이 잡은 것 */
private sealed interface EditTarget {
  data class MoveItem(val item: ArchiveItem, val index: Int) : EditTarget
  data class ResizeItem(val item: ArchiveItem, val index: Int) : EditTarget
  data class RotateItem(val item: ArchiveItem, val index: Int) : EditTarget
  data class RemoveItem(val item: ArchiveItem) : EditTarget
  data class CoverItem(val item: ArchiveItem) : EditTarget
  data class MoveSticker(val decoration: ArchiveDecoration) : EditTarget
  data class ResizeSticker(val decoration: ArchiveDecoration) : EditTarget
  data class RotateSticker(val decoration: ArchiveDecoration) : EditTarget
  data class RemoveSticker(val decoration: ArchiveDecoration) : EditTarget
}

/**
 * 꾸미는 판 — 쪽 그림 위에 사진(자유 배치)과 스티커를 직접 그려요.
 * 손가락은 판 하나가 받아서 판 좌표로 끌어요 (돌아간 사진도 같은 좌표로 계산 — iOS 이름 붙인 좌표 공간과 같아요)
 * 책 · 앨범 칸 누르기는 쪽 그림이 받아요. 아무것도 안 잡은 빈 곳을 누르면 고른 것을 풀어요
 */
@Composable
private fun EditCanvas(
  editor: ArchiveEditModel,
  archive: ArchiveDetailViewModel,
  modifier: Modifier,
  onCaption: (ArchiveItem) -> Unit,
  onBeforeAction: () -> Unit,
  onRemove: (ArchiveItem) -> Unit,
) {
  val page = editor.page
  val density = LocalDensity.current
  val currentOnRemove by rememberUpdatedState(onRemove)
  // 쪽이 놓인 자리(px) — 그릴 때 적어 두고 손가락 계산에 써요
  val frame = remember { PageFrame() }
  // 고른 사진 자리(화면 기준) · 이 판의 화면 위치 · 도구 줄 크기와 자리(판 기준) — 도구 줄을 사진 옆에 붙여요
  val selectedBounds = remember { mutableStateOf<Rect?>(null) }
  var canvasOrigin by remember { mutableStateOf(Offset.Zero) }
  var toolbarSize by remember { mutableStateOf(IntSize.Zero) }
  val toolbarHit = remember { PageFrame() }
  // 손잡이가 쪽 밖으로 조금 나가서, 손가락은 쪽 둘레 여백까지 받아요
  BoxWithConstraints(
    modifier.onGloballyPositioned { canvasOrigin = it.positionInRoot() }.pointerInput(editor) {
      awaitEachGesture {
        val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (editor.isPreviewing) return@awaitEachGesture
        // 도구 줄 누르기는 도구 줄 버튼이 받아요
        val p = first.position
        if (editor.selected != null && p.x >= toolbarHit.x && p.x <= toolbarHit.x + toolbarHit.width &&
          p.y >= toolbarHit.y && p.y <= toolbarHit.y + toolbarHit.height
        ) return@awaitEachGesture
        // 키보드가 뜨면 쪽 크기가 바뀌어서 누를 때마다 다시 읽어요
        val origin = Offset(frame.x, frame.y)
        val down = first
        val geometry = EditGeometry(frame.width, frame.height, this@pointerInput, editor.theme)
        val target = geometry.hitTest(editor, editor.page, down.position - origin)
        if (target == null) {
          // 쪽 그림(책 · 앨범 칸)이 받지 않은 빈 곳 누르기 → 고른 것 풀기
          var up = down
          while (true) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            up = change
            if (!change.pressed) break
          }
          if (!up.pressed && !up.isConsumed && (up.position - down.position).getDistance() < viewConfiguration.touchSlop) {
            editor.clearSelection()
          }
          return@awaitEachGesture
        }
        down.consume()
        val slop = when (target) {
          is EditTarget.MoveItem, is EditTarget.MoveSticker -> viewConfiguration.touchSlop
          else -> 1f
        }
        var dragging = false
        var base: ArchiveLayout? = null
        while (true) {
          val event = awaitPointerEvent(PointerEventPass.Initial)
          val change = event.changes.firstOrNull { it.id == down.id } ?: break
          if (!change.pressed) {
            change.consume()
            if (dragging) {
              geometry.commit(editor, target)
            } else {
              when (target) {
                is EditTarget.MoveItem -> editor.select(target.item)
                is EditTarget.MoveSticker ->
                  editor.selectSticker(if (editor.selectedStickerId == target.decoration.decorationId) null else target.decoration)
                is EditTarget.RemoveItem -> currentOnRemove(target.item)
                is EditTarget.CoverItem -> editor.makeCover(target.item)
                is EditTarget.RemoveSticker -> editor.removeSticker(target.decoration)
                else -> Unit
              }
            }
            break
          }
          val total = change.position - down.position
          if (!dragging && total.getDistance() > slop) {
            dragging = true
            when (target) {
              is EditTarget.MoveItem -> editor.select(target.item)
              is EditTarget.MoveSticker -> editor.selectSticker(target.decoration)
              else -> Unit
            }
            base = geometry.startLayout(editor, target)
          }
          if (dragging) {
            base?.let { geometry.drag(editor, target, it, total, change.position - origin) }
            change.consume()
          }
        }
      }
    },
  ) {
    val side = 14.dp
    val top = 12.dp
    val bottom = 22.dp
    val w = minOf(maxWidth - side * 2, (maxHeight - top - bottom) * ArchivePaging.PAGE_ASPECT)
    val h = w / ArchivePaging.PAGE_ASPECT
    val left = (maxWidth - w) / 2
    with(density) {
      frame.x = left.toPx()
      frame.y = top.toPx()
      frame.width = w.toPx()
      frame.height = h.toPx()
    }
    CompositionLocalProvider(LocalSelectedBounds provides selectedBounds) {
      Box(Modifier.offset(left, top).size(w, h)) { PageContent(editor, archive, page, w, h) }
    }

    // 고른 사진 도구 줄 — 사진 바로 아래, 자리가 없으면 위, 그래도 없으면 사진 안쪽 아래 (쪽 안에서만)
    val item = editor.selected
    val bounds = selectedBounds.value
    if (item != null && bounds != null && !editor.isPreviewing) {
      val local = bounds.translate(-canvasOrigin)
      ItemToolbar(
        editor,
        item,
        onCaption = { onCaption(item) },
        onBeforeAction = onBeforeAction,
        onRemove = { currentOnRemove(item) },
        modifier = Modifier
          .onSizeChanged { toolbarSize = it }
          .offset {
            val tw = toolbarSize.width.toFloat()
            val th = toolbarSize.height.toFloat()
            val below = (if (editor.isFreeLayout) 30.dp else 8.dp).toPx()
            val above = (if (editor.isFreeLayout) 46.dp else 8.dp).toPx()
            val edge = 4.dp.toPx()
            val minX = frame.x + edge
            val maxX = maxOf(minX, frame.x + frame.width - tw - edge)
            val x = (local.center.x - tw / 2).coerceIn(minX, maxX)
            val bottom = frame.y + frame.height
            val y = when {
              local.bottom + below + th <= bottom -> local.bottom + below
              local.top - above - th >= frame.y -> local.top - above - th
              else -> minOf(local.bottom - th - 10.dp.toPx(), bottom - th - edge)
            }
            toolbarHit.x = x
            toolbarHit.y = y
            toolbarHit.width = tw
            toolbarHit.height = th
            IntOffset(x.roundToInt(), y.roundToInt())
          },
      )
    }
  }
}

/** 쪽 자리 (px) */
private class PageFrame {
  var x = 0f
  var y = 0f
  var width = 1f
  var height = 1f
}

@Composable
private fun PageContent(editor: ArchiveEditModel, archive: ArchiveDetailViewModel, page: ArchivePage, w: Dp, h: Dp) {
  val density = LocalDensity.current
  run {
    val s = PageScale(w.value / ArchivePaging.DESIGN_WIDTH, density)
    if (editor.isFreeLayout && !editor.isPreviewing) {
      ArchivePageView(page, editor.pages.size, editor.theme, archive.designKey, null, onOpen = {}, backgroundOnly = true)
      page.items.forEachIndexed { index, item ->
        FreeItem(editor, item, index, archive.designKey, w, h, s)
      }
    } else {
      // 스티커는 위 층에서 따로 그리고 만져요
      ArchivePageView(
        page,
        editor.pages.size,
        editor.theme,
        archive.designKey,
        archive.detail?.startDate,
        onOpen = { item -> if (!editor.isPreviewing) editor.select(if (editor.selectedId == item.itemId) null else item) },
        selectedId = editor.selectedId,
        showsStickers = false,
      )
    }
    page.decorations.forEach { decoration ->
      if (decoration.sticker != null) FreeSticker(editor, decoration, w, h)
    }
  }
}

/** 판 좌표 계산 — 손잡이 자리 · 누른 곳 찾기 · 끌기 (모두 px) */
private class EditGeometry(val w: Float, val h: Float, density: androidx.compose.ui.unit.Density, val theme: ArchiveTheme) {
  private val dp = density.density
  private val isPolaroid = theme == ArchiveTheme.POLAROID

  /** 사진 틀 높이(px) — 폴라로이드는 틀 비율, 스크랩북은 사진 높이 */
  fun cardHeight(layout: ArchiveLayout) =
    if (isPolaroid) (layout.width * w / PolaroidFrame.ASPECT).toFloat() else (layout.height * h).toFloat()

  private class Frame(val x: Float, val y: Float, val width: Float, val height: Float, val rotation: Double) {
    val center get() = Offset(x + width / 2, y + height / 2)

    /** 틀 안 좌표(돌리기 전) → 판 좌표 */
    fun toCanvas(local: Offset): Offset {
      val r = Math.toRadians(rotation)
      val d = local - Offset(width / 2, height / 2)
      return center + Offset((d.x * cos(r) - d.y * sin(r)).toFloat(), (d.x * sin(r) + d.y * cos(r)).toFloat())
    }

    /** 판 좌표 → 틀 안 좌표(돌리기 전) */
    fun toLocal(point: Offset): Offset {
      val r = -Math.toRadians(rotation)
      val d = point - center
      return Offset((d.x * cos(r) - d.y * sin(r)).toFloat(), (d.x * sin(r) + d.y * cos(r)).toFloat()) + Offset(width / 2, height / 2)
    }

    fun contains(point: Offset, slack: Float = 0f): Boolean {
      val p = toLocal(point)
      return p.x >= -slack && p.y >= -slack && p.x <= width + slack && p.y <= height + slack
    }
  }

  private fun itemFrame(layout: ArchiveLayout) =
    Frame((layout.x * w).toFloat(), (layout.y * h).toFloat(), (layout.width * w).toFloat(), cardHeight(layout), layout.rotation)

  private fun stickerFrame(layout: ArchiveLayout) =
    Frame((layout.x * w).toFloat(), (layout.y * h).toFloat(), (layout.width * w).toFloat(), (layout.height * h).toFloat(), layout.rotation)

  private fun near(point: Offset, handle: Offset, radiusDp: Float) = (point - handle).getDistance() <= radiusDp * dp

  fun hitTest(editor: ArchiveEditModel, page: ArchivePage, point: Offset): EditTarget? {
    // 1. 고른 스티커 손잡이
    editor.selectedSticker?.takeIf { d -> page.decorations.any { it.decorationId == d.decorationId } }?.let { d ->
      val f = stickerFrame(editor.stickerLayout(d))
      if (near(point, f.toCanvas(Offset(-StickerHandleGap * dp, -StickerHandleGap * dp)), 17f)) return EditTarget.RemoveSticker(d)
      if (near(point, f.toCanvas(Offset(f.width + StickerHandleGap * dp, f.height + StickerHandleGap * dp)), 17f)) return EditTarget.ResizeSticker(d)
      if (near(point, f.toCanvas(Offset(f.width / 2, -StickerRotateLift * dp)), 20f)) return EditTarget.RotateSticker(d)
    }
    // 2. 고른 사진 손잡이 (자유 배치)
    if (editor.isFreeLayout) {
      val index = page.items.indexOfFirst { it.itemId == editor.selectedId }
      if (index >= 0) {
        val item = page.items[index]
        val f = itemFrame(editor.layout(item, index))
        if (near(point, f.toCanvas(Offset(0f, 0f)), 20f)) return EditTarget.RemoveItem(item)
        if (item.media.type == MediaType.IMAGE && near(point, f.toCanvas(Offset(f.width, 0f)), 20f)) return EditTarget.CoverItem(item)
        if (near(point, f.toCanvas(Offset(f.width, f.height)), 22f)) return EditTarget.ResizeItem(item, index)
        if (near(point, f.toCanvas(Offset(f.width / 2, -ItemRotateLift * dp)), 22f)) return EditTarget.RotateItem(item, index)
      }
    }
    // 3. 스티커 (위에 그린 것부터) — 작아서 둘레 8dp까지
    page.decorations.filter { it.sticker != null }.asReversed().firstOrNull { stickerFrame(editor.stickerLayout(it)).contains(point, 8 * dp) }
      ?.let { return EditTarget.MoveSticker(it) }
    // 4. 사진 (고른 것 → 위에 그린 것부터)
    if (editor.isFreeLayout) {
      val ordered = page.items.withIndex().sortedByDescending { if (it.value.itemId == editor.selectedId) Int.MAX_VALUE else it.index }
      ordered.firstOrNull { itemFrame(editor.layout(it.value, it.index)).contains(point) }?.let { return EditTarget.MoveItem(it.value, it.index) }
    }
    return null
  }

  fun startLayout(editor: ArchiveEditModel, target: EditTarget): ArchiveLayout? = when (target) {
    is EditTarget.MoveItem -> editor.layout(target.item, target.index)
    is EditTarget.ResizeItem -> editor.layout(target.item, target.index)
    is EditTarget.RotateItem -> editor.layout(target.item, target.index)
    is EditTarget.MoveSticker -> editor.stickerLayout(target.decoration)
    is EditTarget.ResizeSticker -> editor.stickerLayout(target.decoration)
    is EditTarget.RotateSticker -> editor.stickerLayout(target.decoration)
    else -> null
  }

  fun drag(editor: ArchiveEditModel, target: EditTarget, base: ArchiveLayout, total: Offset, position: Offset) {
    when (target) {
      is EditTarget.MoveItem ->
        editor.live[target.item.itemId] = clampedItem(base.copy(x = base.x + total.x / w, y = base.y + total.y / h))
      is EditTarget.ResizeItem -> {
        // 돌아간 사진이면 끈 방향을 사진 축으로 돌려서 — 오른쪽 아래로 끌면 커져요
        val ratio = base.height / maxOf(base.width, 0.01)
        val r = -Math.toRadians(base.rotation)
        val dx = total.x * cos(r) - total.y * sin(r)
        val width = (base.width + dx / w).coerceIn(ArchiveLayoutLimit.MIN_WIDTH, ArchiveLayoutLimit.MAX_WIDTH)
        val height = if (isPolaroid) width * w / PolaroidFrame.ASPECT / h else width * ratio
        editor.live[target.item.itemId] = clampedItem(base.copy(width = width, height = height))
      }
      is EditTarget.RotateItem -> editor.live[target.item.itemId] = base.copy(rotation = angle(itemFrame(base).center, position))
      is EditTarget.MoveSticker ->
        editor.liveSticker[target.decoration.decorationId] = clampedSticker(base.copy(x = base.x + total.x / w, y = base.y + total.y / h))
      is EditTarget.ResizeSticker -> {
        val ratio = base.height / maxOf(base.width, 0.001)
        val r = -Math.toRadians(base.rotation)
        val dx = total.x * cos(r) - total.y * sin(r)
        val width = (base.width + dx / w).coerceIn(ArchiveStickerSize.MIN_SIDE, ArchiveStickerSize.MAX_SIDE)
        editor.liveSticker[target.decoration.decorationId] = clampedSticker(base.copy(width = width, height = width * ratio))
      }
      is EditTarget.RotateSticker ->
        editor.liveSticker[target.decoration.decorationId] = base.copy(rotation = angle(stickerFrame(base).center, position))
      else -> Unit
    }
  }

  fun commit(editor: ArchiveEditModel, target: EditTarget) {
    when (target) {
      is EditTarget.MoveItem -> editor.live[target.item.itemId]?.let { editor.commitLayout(target.item, it) }
      is EditTarget.ResizeItem -> editor.live[target.item.itemId]?.let { editor.commitLayout(target.item, it) }
      is EditTarget.RotateItem -> editor.live[target.item.itemId]?.let { editor.commitLayout(target.item, it) }
      is EditTarget.MoveSticker -> editor.liveSticker[target.decoration.decorationId]?.let { editor.commitSticker(target.decoration, it) }
      is EditTarget.ResizeSticker -> editor.liveSticker[target.decoration.decorationId]?.let { editor.commitSticker(target.decoration, it) }
      is EditTarget.RotateSticker -> editor.liveSticker[target.decoration.decorationId]?.let { editor.commitSticker(target.decoration, it) }
      else -> Unit
    }
  }

  /** 가운데에서 손가락 쪽 각도 — 위가 0도, 4도 안쪽이면 0으로 붙여요 (0.1도 단위) */
  private fun angle(center: Offset, point: Offset): Double {
    var angle = Math.toDegrees(atan2((point.y - center.y).toDouble(), (point.x - center.x).toDouble())) + 90
    if (angle > 180) angle -= 360
    if (abs(angle) < 4) angle = 0.0
    return (angle * 10).roundToInt() / 10.0
  }

  /** 쪽 밖으로 나가지 않게 */
  private fun clampedItem(layout: ArchiveLayout): ArchiveLayout {
    val height = (cardHeight(layout) / h).toDouble()
    return layout.copy(
      x = rounded(layout.x.coerceIn(0.0, maxOf(0.0, 1 - layout.width))),
      y = rounded(layout.y.coerceIn(0.0, maxOf(0.0, 1 - height))),
      width = rounded(layout.width),
      height = rounded(layout.height),
    )
  }

  /** 쪽 밖으로 나가지 않게 (서버는 0 ~ 1만 받아요) */
  private fun clampedSticker(layout: ArchiveLayout): ArchiveLayout {
    val width = minOf(layout.width, 1.0)
    val height = minOf(layout.height, 1.0)
    return layout.copy(
      x = rounded(layout.x.coerceIn(0.0, 1 - width)),
      y = rounded(layout.y.coerceIn(0.0, 1 - height)),
      width = rounded(width),
      height = rounded(height),
    )
  }

  private fun rounded(value: Double) = ArchiveStickerSize.rounded(value)
}

/** 손잡이 자리 (dp) */
private const val ItemRotateLift = 34f
private const val StickerHandleGap = 12f
private const val StickerRotateLift = 30f

/** 자유 배치 사진 한 장 — 고르면 빨간 점선 + 손잡이(빼기 · 대표 · 크기 · 회전) */
@Composable
private fun FreeItem(editor: ArchiveEditModel, item: ArchiveItem, index: Int, designKey: String, w: Dp, h: Dp, s: PageScale) {
  val layout = editor.layout(item, index)
  val isSelected = editor.selectedId == item.itemId
  val isPolaroid = editor.theme == ArchiveTheme.POLAROID
  val width = w * layout.width.toFloat()
  val height = if (isPolaroid) width / PolaroidFrame.ASPECT else h * layout.height.toFloat()
  Box(
    Modifier
      .zIndex(if (isSelected) 1f else 0f)
      .offset(w * layout.x.toFloat(), h * layout.y.toFloat())
      .size(width, height)
      .graphicsLayer { rotationZ = layout.rotation.toFloat() }
      .semantics {
        contentDescription = item.spokenLabel
        role = Role.Button
        this.selected = isSelected
        onClick(label = "고르기") { editor.select(item); true }
      },
  ) {
    if (isPolaroid) {
      PolaroidCard(item, PolaroidFrame.of(designKey), width, s, Modifier)
    } else {
      ScrapCard(item, ScrapTape.of(designKey), width, height, s, Modifier.wrapContentHeight(Alignment.Top, unbounded = true))
    }
    if (isSelected) {
      Box(Modifier.matchParentSize().selectionOutline(true))
      HandleCircle(R.drawable.ic_close, RemoveRed, Color.White, Modifier.align(Alignment.TopStart).offset((-12).dp, (-12).dp))
      if (item.media.type == MediaType.IMAGE) {
        Text(
          if (item.isCover) "★" else "☆",
          style = EGFont.body(13.sp, FontWeight.Bold),
          color = Brown,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(12.dp, (-12).dp)
            .size(24.dp)
            .background(CoverYellow, CircleShape)
            .border(2.dp, EditInk, CircleShape)
            .wrapContentHeight(Alignment.CenterVertically)
            .clearAndSetSemantics {},
        )
      }
      Box(
        Modifier
          .align(Alignment.BottomEnd)
          .offset(9.dp, 9.dp)
          .size(18.dp)
          .background(Color.White, RoundedCornerShape(3.dp))
          .border(2.5.dp, SelectionRed, RoundedCornerShape(3.dp)),
      )
      RotateHandle(SelectionRed, 20.dp, ItemRotateLift.dp, 16.dp, Modifier.align(Alignment.TopCenter))
    }
  }
}

/** 붙인 스티커 — 고르면 파란 점선 + 손잡이(떼기 · 크기 · 회전) */
@Composable
private fun FreeSticker(editor: ArchiveEditModel, decoration: ArchiveDecoration, w: Dp, h: Dp) {
  val sticker = decoration.sticker ?: return
  val layout = editor.stickerLayout(decoration)
  val isSelected = editor.selectedStickerId == decoration.decorationId
  Box(
    Modifier
      .zIndex(if (isSelected) 3f else 2f)
      .offset(w * layout.x.toFloat(), h * layout.y.toFloat())
      .size(w * layout.width.toFloat(), h * layout.height.toFloat())
      .graphicsLayer { rotationZ = layout.rotation.toFloat() }
      .semantics {
        contentDescription = "${sticker.label} 스티커"
        role = Role.Button
        this.selected = isSelected
        onClick(label = "고르기") { editor.selectSticker(decoration); true }
      },
  ) {
    PixelArt(sticker.image, Modifier.matchParentSize(), ContentScale.FillBounds)
    if (isSelected) {
      Canvas(Modifier.matchParentSize()) {
        val pad = 5.dp.toPx()
        drawRect(
          HandleBlue,
          topLeft = Offset(-pad, -pad),
          size = androidx.compose.ui.geometry.Size(size.width + pad * 2, size.height + pad * 2),
          style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))),
        )
      }
      HandleCircle(
        R.drawable.ic_close,
        RemoveRed,
        Color.White,
        Modifier.align(Alignment.TopStart).offset((-StickerHandleGap - 12).dp, (-StickerHandleGap - 12).dp),
      )
      Box(
        Modifier
          .align(Alignment.BottomEnd)
          .offset((StickerHandleGap + 7).dp, (StickerHandleGap + 7).dp)
          .size(14.dp)
          .background(Color.White, RoundedCornerShape(3.dp))
          .border(3.dp, HandleBlue, RoundedCornerShape(3.dp)),
      )
      RotateHandle(HandleBlue, 16.dp, StickerRotateLift.dp, 12.dp, Modifier.align(Alignment.TopCenter))
    }
  }
}

@Composable
private fun HandleCircle(icon: Int, fill: Color, tint: Color, modifier: Modifier) {
  Box(
    modifier.size(24.dp).background(fill, CircleShape).border(2.dp, EditInk, CircleShape).clearAndSetSemantics {},
    contentAlignment = Alignment.Center,
  ) { EGIcon(icon, tint = tint, size = 10.dp) }
}

/** 위 손잡이 — 동그라미 가운데가 틀 위 [lift]에 오고, 틀까지 선으로 이어요 */
@Composable
private fun RotateHandle(color: Color, circle: Dp, lift: Dp, line: Dp, modifier: Modifier) {
  Column(
    modifier.offset(y = -lift - circle / 2).clearAndSetSemantics {},
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(Modifier.size(circle).background(Color.White, CircleShape).border(2.5.dp, color, CircleShape))
    Box(Modifier.width(2.dp).height(line).background(color))
  }
}

// 고른 사진 도구 (쪽 위에 떠요)

@Composable
private fun ItemToolbar(
  editor: ArchiveEditModel,
  item: ArchiveItem,
  onCaption: () -> Unit,
  onBeforeAction: () -> Unit,
  onRemove: () -> Unit,
  modifier: Modifier,
) {
  val busy = editor.saveState == ArchiveEditModel.SaveState.SAVING
  fun act(work: () -> Unit) = { onBeforeAction(); work() }
  Row(
    modifier
      .shadow(6.dp, CircleShape)
      .background(ToolbarInk, CircleShape)
      .border(1.5.dp, Color(0x99FFF6E8), CircleShape)
      .padding(4.dp),
    horizontalArrangement = Arrangement.spacedBy(2.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    BarButton(R.drawable.ic_pencil, "캡션", enabled = true, onClick = onCaption)
    if (editor.isFreeLayout) {
      // 대표(☆) · 빼기(✕)는 사진 모서리 손잡이에 있어요
      val page = editor.pageIndex(item)
      BarButton(R.drawable.ic_chevron_right, "앞 쪽", enabled = !busy && page > 0, flipIcon = true, label = "앞 쪽으로 옮기기",
        onClick = act { editor.moveToPage(item, -1) })
      BarButton(R.drawable.ic_chevron_right, "다음 쪽", enabled = !busy && page < ArchiveLayoutLimit.MAX_PAGE, label = "다음 쪽으로 옮기기",
        onClick = act { editor.moveToPage(item, 1) })
    } else {
      val (index, count) = editor.readingPosition(item)
      BarButton(R.drawable.ic_chevron_right, "앞으로", enabled = !busy && index > 0, flipIcon = true, label = "앞 칸과 자리 바꾸기",
        onClick = act { editor.moveInOrder(item, -1) })
      BarButton(R.drawable.ic_chevron_right, "뒤로", enabled = !busy && index < count - 1, label = "뒤 칸과 자리 바꾸기",
        onClick = act { editor.moveInOrder(item, 1) })
      if (item.media.type == MediaType.IMAGE) {
        BarButton(null, if (item.isCover) "★ 대표" else "☆ 대표", enabled = !busy, active = item.isCover,
          label = if (item.isCover) "대표 사진이에요" else "대표 사진으로 정하기", onClick = act { editor.makeCover(item) })
      }
      BarButton(R.drawable.ic_trash, "빼기", enabled = !busy, tint = Color(0xFFFFB4AC), onClick = act { onRemove() })
    }
  }
}

private val ToolbarInk = Color(0xF03B2A1E)

@Composable
private fun BarButton(
  icon: Int?,
  title: String,
  enabled: Boolean,
  active: Boolean = false,
  flipIcon: Boolean = false,
  tint: Color = Color(0xFFFFF6E8),
  label: String? = null,
  onClick: () -> Unit,
) {
  val color = if (active) Brown else tint
  Row(
    Modifier
      .alpha(if (enabled) 1f else 0.35f)
      .height(32.dp)
      .background(if (active) CoverYellow else Color.Transparent, CircleShape)
      .clip(CircleShape)
      .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
      .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
      .padding(horizontal = 9.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (icon != null) {
      Icon(
        painterResource(icon),
        contentDescription = null,
        tint = color,
        modifier = Modifier.size(14.dp).graphicsLayer { if (flipIcon) rotationZ = 180f },
      )
    }
    Text(title, style = EGFont.body(12.sp, FontWeight.Bold), color = color, maxLines = 1)
  }
}

/** 캡션 입력 — 키보드 바로 위에 떠요. 완료 · 키보드 내리기로 저장 */
@Composable
private fun CaptionBar(isBook: Boolean, caption: String, onCaption: (String) -> Unit, onDone: () -> Unit, modifier: Modifier) {
  val focus = remember { FocusRequester() }
  var focused by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { focus.requestFocus() }
  Row(
    modifier
      .fillMaxWidth()
      .background(Panel)
      .drawBehind { drawRect(EditInk, size = androidx.compose.ui.geometry.Size(size.width, 2.dp.toPx())) }
      .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
      BasicTextField(
        caption,
        onCaption,
        Modifier
          .fillMaxWidth()
          .focusRequester(focus)
          .onFocusChanged {
            // 키보드를 내려 칸을 벗어나면 저장
            if (focused && !it.isFocused) onDone()
            focused = it.isFocused
          }
          .background(Color.White, RoundedCornerShape(10.dp))
          .border(1.5.dp, EditInk.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
          .padding(horizontal = 12.dp, vertical = 10.dp)
          .heightIn(min = 20.dp)
          .semantics { contentDescription = "캡션" },
        textStyle = EGFont.body(15.sp).copy(color = EG_TEXT),
        maxLines = 3,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        cursorBrush = SolidColor(EditInk),
        decorationBox = { inner ->
          Box {
            if (caption.isEmpty()) {
              Text(if (isBook) "이 쪽의 이야기" else "캡션을 적어 보세요", style = EGFont.body(15.sp), color = EditInk.copy(alpha = 0.45f))
            }
            inner()
          }
        },
      )
      Text("${caption.length}/${ArchiveLayoutLimit.CAPTION}", style = EGFont.body(11.sp), color = EditInk.copy(alpha = 0.6f))
    }
    EGButton("완료", onDone, role = EGButtonRole.CONFIRM, size = EGButtonSize.SMALL)
  }
}

private val EG_TEXT = Color(0xFF3B2A1E)

// 스티커 서랍

@Composable
private fun StickerDrawer(editor: ArchiveEditModel) {
  val busy = editor.saveState == ArchiveEditModel.SaveState.SAVING
  Column(
    Modifier
      .padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
      .fillMaxWidth()
      .background(Panel, RoundedCornerShape(18.dp))
      .border(2.dp, EditInk, RoundedCornerShape(18.dp))
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("스티커", style = EGFont.display(18.sp), color = Brown)
      Text(
        "${ArchiveSticker.entries.size}종 · 새 스티커가 계속 추가돼요",
        style = EGFont.body(12.sp),
        color = EditInk.copy(alpha = 0.75f),
        modifier = Modifier.weight(1f),
      )
      SmallCircleButton(R.drawable.ic_close, "스티커 닫기") { editor.toggleStickerDrawer() }
    }
    ArchiveSticker.entries.chunked(4).forEach { row ->
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { sticker ->
          Column(
            Modifier
              .weight(1f)
              .alpha(if (busy) 0.5f else 1f)
              .background(Paper, RoundedCornerShape(14.dp))
              .border(2.dp, Color(0xFFE2D3C1), RoundedCornerShape(14.dp))
              .clickable(enabled = !busy, role = Role.Button, onClickLabel = "${sticker.label} 붙이기") { editor.addSticker(sticker) }
              .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Box(Modifier.height(36.dp), contentAlignment = Alignment.Center) {
              PixelArt(sticker.image, Modifier.size((sticker.naturalWidth * 1.6f).dp, (sticker.naturalHeight * 1.6f).dp))
            }
            Text(sticker.label, style = EGFont.body(11.sp, FontWeight.Bold), color = DarkBrown, maxLines = 1)
          }
        }
        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
      }
    }
    Text(
      "누르면 페이지 가운데에 붙어요. 끌어서 원하는 곳으로 옮기세요.",
      style = EGFont.body(12.sp),
      color = EditInk.copy(alpha = 0.75f),
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
private fun SmallCircleButton(icon: Int, label: String, onClick: () -> Unit) {
  Box(
    Modifier.size(44.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
  ) {
    Box(Modifier.offset(y = 3.dp).size(34.dp).background(EditInk, CircleShape))
    Box(
      Modifier.size(34.dp).background(Paper, CircleShape).border(2.dp, EditInk, CircleShape),
      contentAlignment = Alignment.Center,
    ) { EGIcon(icon, tint = DarkBrown, size = 12.dp) }
  }
}

// 아래 버튼

@Composable
private fun EditBottomBar(
  editor: ArchiveEditModel,
  uploading: Boolean,
  canArrange: Boolean,
  onPick: () -> Unit,
  onBeforeAction: () -> Unit,
) {
  val busy = editor.saveState == ArchiveEditModel.SaveState.SAVING
  Column(Modifier.fillMaxWidth().background(Panel)) {
    Box(Modifier.fillMaxWidth().height(2.dp).background(EditInk))
    Row(
      Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (editor.isPreviewing) {
        EGButton("취소", editor::cancelAutoArrange, role = EGButtonRole.SECONDARY)
        EGButton("이대로 적용하기", editor::applyAutoArrange, Modifier.weight(1f), role = EGButtonRole.CONFIRM, enabled = !busy)
      } else {
        EGButton(
          "+ 사진·영상",
          onPick,
          Modifier.weight(1f).semantics { contentDescription = "사진·영상 넣기, 한 번에 ${MediaLimit.BATCH}개까지 고를 수 있어요" },
          size = EGButtonSize.SMALL,
          enabled = !uploading,
        )
        EGButton(
          { onBeforeAction(); editor.toggleStickerDrawer() },
          Modifier.semantics { selected = editor.showsStickerDrawer },
          role = if (editor.showsStickerDrawer) EGButtonRole.CONFIRM else EGButtonRole.SECONDARY,
          size = EGButtonSize.SMALL,
        ) {
          PixelArt(ArchiveSticker.HEART.image, Modifier.size(18.dp, 15.dp))
          Spacer(Modifier.width(4.dp))
          Text("스티커")
        }
        EGButton(
          "자동 배치",
          { onBeforeAction(); editor.startAutoArrange() },
          role = EGButtonRole.SECONDARY,
          size = EGButtonSize.SMALL,
          enabled = canArrange && !busy,
        )
      }
    }
  }
}
