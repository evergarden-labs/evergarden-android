package com.ysj.evergarden.ui.community

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.ysj.evergarden.R
import com.ysj.evergarden.community.CommunityApi
import com.ysj.evergarden.community.MyArchiveSummary
import com.ysj.evergarden.community.PostCreateBody
import com.ysj.evergarden.community.PostDetail
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGCardStyle
import com.ysj.evergarden.designsystem.EGConfirmDialog
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGSheet
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egCard
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.planner.PlannerApi
import com.ysj.evergarden.planner.RegionSummary
import com.ysj.evergarden.planner.TripFormatting
import com.ysj.evergarden.planner.TripSummary
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.PostComposeKey
import com.ysj.evergarden.ui.PostDetailKey
import com.ysj.evergarden.ui.archive.ArchiveMediaUpload
import com.ysj.evergarden.ui.planner.RegionPicker
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * 게시물 쓰기 상태 (COMM-04, iOS `PostComposeModel.swift`)
 * - 무엇을 공유할지: 코스 · 아카이브 · 둘 다 (아무것도 안 고르는 경우는 탭으로 막아요 — INVALID_SHARE_TARGET)
 * - 코스는 내 일정에서, 아카이브는 내가 만든(OWNER) 것에서만 골라요. 남의 것은 서버가 403
 * - 코스를 공유하면 지역은 서버가 일정에서 뽑고, 코스 없이 올리면 지역을 꼭 골라야 해요 (REGION_REQUIRED)
 * - '둘 다'에서 코스를 고르면 연결된 아카이브를(반대도) 비어 있을 때 같이 채워 줘요
 * - 사진을 10장까지 붙일 수 있어요 (ADR-080). 올리기를 누르면 먼저 올리고, 그 mediaId로 글을 올려요
 */
class PostComposeViewModel(
  context: Context,
  /** 일정 상세의 '코스 공유'로 열 때 미리 골라 둔 코스 — 그대로면 '버릴까요?'를 묻지 않아요 */
  private val presetCourse: TripSummary? = null,
) : ViewModel() {
  enum class Kind(val label: String) {
    COURSE("코스"), ARCHIVE("아카이브"), BOTH("둘 다");

    val includesCourse get() = this != ARCHIVE
    val includesArchive get() = this != COURSE
  }

  enum class ListPhase { IDLE, LOADING, LOADED, FAILED }

  // 연결된 아카이브가 있으면 '둘 다'로 열고, 아카이브 목록을 받은 뒤 내가 만든 것이면 같이 골라요
  var kind by mutableStateOf(if (presetCourse == null || presetCourse.linkedArchiveId != null) Kind.BOTH else Kind.COURSE)
  var course by mutableStateOf(presetCourse)
    private set
  var archive by mutableStateOf<MyArchiveSummary?>(null)
    private set
  var regions by mutableStateOf<List<RegionSummary>>(emptyList())
    private set
  var content by mutableStateOf("")
  /** 붙일 사진 — 고른 순서 그대로 */
  var photos by mutableStateOf<List<Uri>>(emptyList())
    private set
  /** 사진 올리기 진행 */
  val upload = ArchiveMediaUpload(context)

  var trips by mutableStateOf<List<TripSummary>>(emptyList())
    private set
  var archives by mutableStateOf<List<MyArchiveSummary>>(emptyList())
    private set
  var tripsPhase by mutableStateOf(ListPhase.IDLE)
    private set
  var archivesPhase by mutableStateOf(ListPhase.IDLE)
    private set
  var isPosting by mutableStateOf(false)
    private set

  private val _messages = Channel<String>(Channel.BUFFERED)
  val messages = _messages.receiveAsFlow()

  init {
    loadTrips()
    loadArchives()
  }

  val needsRegion get() = !kind.includesCourse
  private val trimmedContent get() = content.trim()
  val isContentOver get() = content.length > MAX_CONTENT

  /** 올리기를 누를 수 없는 이유 (아래 안내에 써요). 다 됐으면 null */
  val missing: String?
    get() = when {
      kind.includesCourse && course == null -> "공유할 코스를 골라 주세요"
      kind.includesArchive && archive == null -> "공유할 아카이브를 골라 주세요"
      needsRegion && regions.isEmpty() -> "여행 지역을 골라 주세요"
      trimmedContent.isEmpty() -> "한마디를 써 주세요"
      isContentOver -> "${MAX_CONTENT}자까지 쓸 수 있어요"
      else -> null
    }

  val canPost get() = missing == null && !isPosting

  /** 닫을 때 버릴지 물어볼 만큼 뭔가 했는지 */
  val hasChanges: Boolean
    get() {
      val courseChanged = course?.tripId != presetCourse?.tripId
      // 미리 고른 코스의 연결 아카이브를 자동으로 고른 것도 손대지 않은 걸로 봐요
      val archiveChanged = archive != null && archive?.archiveId != presetCourse?.linkedArchiveId
      return courseChanged || archiveChanged || regions.isNotEmpty() || trimmedContent.isNotEmpty() || photos.isNotEmpty()
    }

  // 사진

  fun addPhotos(uris: List<Uri>) {
    photos = (photos + uris.filterNot { it in photos }).take(PHOTO_LIMIT)
  }

  fun removePhoto(uri: Uri) { photos = photos - uri }

  // 고르기

  fun pick(trip: TripSummary) {
    course = trip
    // 둘 다 공유 중이고 아카이브가 비어 있으면 연결된 아카이브를 같이 (내가 만든 것일 때만)
    if (kind == Kind.BOTH && archive == null) {
      archive = archives.firstOrNull { it.archiveId == trip.linkedArchiveId }
    }
  }

  fun pick(item: MyArchiveSummary) {
    archive = item
    if (kind == Kind.BOTH && course == null) {
      course = trips.firstOrNull { it.tripId == item.linkedTripId }
    }
  }

  fun removeCourse() { course = null }

  fun removeArchive() { archive = null }

  /** 지역은 5곳까지 */
  fun pickRegions(list: List<RegionSummary>) {
    if (list.size > MAX_REGIONS) {
      regions = list.take(MAX_REGIONS)
      viewModelScope.launch { _messages.send("지역은 ${MAX_REGIONS}곳까지 고를 수 있어요") }
    } else {
      regions = list
    }
  }

  fun loadTrips() {
    if (tripsPhase == ListPhase.LOADING || tripsPhase == ListPhase.LOADED) return
    tripsPhase = ListPhase.LOADING
    viewModelScope.launch {
      try {
        val all = mutableListOf<TripSummary>()
        var page = 1
        while (page <= MAX_PAGES) {
          val result = Api.client.page(PlannerApi.trips(page))
          all += result.items
          if (!result.meta.hasNext) break
          page += 1
        }
        trips = all
        tripsPhase = ListPhase.LOADED
      } catch (e: ApiError) {
        tripsPhase = ListPhase.FAILED
      }
    }
  }

  fun loadArchives() {
    if (archivesPhase == ListPhase.LOADING || archivesPhase == ListPhase.LOADED) return
    archivesPhase = ListPhase.LOADING
    viewModelScope.launch {
      try {
        val all = mutableListOf<MyArchiveSummary>()
        var cursor: String? = null
        repeat(MAX_PAGES) {
          val result = Api.client.cursorPage(CommunityApi.myArchives(cursor, 50))
          all += result.items
          val next = result.meta.nextCursor
          if (!result.meta.hasNext || next == null) return@repeat
          cursor = next
        }
        // 함께 만드는 남의 아카이브는 공유할 수 없어요
        archives = all.filter { it.isMine }.distinctBy { it.archiveId }
        archivesPhase = ListPhase.LOADED
        // 미리 골라 둔 코스의 연결 아카이브 — 내 것이 아니면(공동 편집 참여) 코스만 공유
        val linked = course?.linkedArchiveId
        if (presetCourse != null && kind == Kind.BOTH && archive == null && linked != null) {
          val match = archives.firstOrNull { it.archiveId == linked }
          if (match != null) archive = match else kind = Kind.COURSE
        }
      } catch (e: ApiError) {
        archivesPhase = ListPhase.FAILED
      }
    }
  }

  /** 성공하면 올린 게시물 */
  suspend fun post(): PostDetail? {
    if (!canPost) return null
    isPosting = true
    return try {
      // 1. 사진 올리기 — 한 장도 못 올렸으면 글도 올리지 않아요 (사진 없이 올라가면 놀라니까)
      var mediaIds = emptyList<Long>()
      if (photos.isNotEmpty()) {
        mediaIds = upload.upload(photos)
        if (mediaIds.isEmpty()) {
          _messages.send(upload.failure ?: ArchiveMediaUpload.GENERIC_FAILURE)
          return null
        }
      }
      // 2. 글 올리기
      val body = PostCreateBody(
        content = trimmedContent,
        tripId = if (kind.includesCourse) course?.tripId else null,
        archiveId = if (kind.includesArchive) archive?.archiveId else null,
        regionCodes = if (needsRegion) regions.map { it.code } else null,
        mediaIds = mediaIds.ifEmpty { null },
      )
      val posted = Api.client.data(CommunityApi.createPost(body))
      if (upload.skipped.isNotEmpty()) _messages.send("사진 ${upload.skipped.size}장은 넣지 못했어요")
      posted
    } catch (e: ApiError) {
      when (e.code) {
        ApiErrorCode.TRIP_NOT_FOUND -> {
          course = null
          tripsPhase = ListPhase.IDLE
          _messages.send("그 사이 지워진 코스예요. 다시 골라 주세요.")
        }
        ApiErrorCode.ARCHIVE_NOT_FOUND -> {
          archive = null
          archivesPhase = ListPhase.IDLE
          _messages.send("그 사이 지워진 아카이브예요. 다시 골라 주세요.")
        }
        ApiErrorCode.NOT_RESOURCE_OWNER -> _messages.send("내가 만든 코스 · 아카이브만 공유할 수 있어요.")
        ApiErrorCode.REGION_REQUIRED -> _messages.send("코스 없이 올리려면 여행 지역을 골라 주세요.")
        ApiErrorCode.MEDIA_NOT_FOUND, ApiErrorCode.INVALID_MEDIA_FORMAT -> _messages.send("사진을 붙이지 못했어요. 사진을 다시 골라 주세요.")
        else -> _messages.send(e.userMessage)
      }
      null
    } finally {
      isPosting = false
    }
  }

  companion object {
    const val MAX_CONTENT = 2000
    const val MAX_REGIONS = 5
    /** 서버와 같은 한도 (ADR-080) */
    const val PHOTO_LIMIT = 10
    /** 목록을 끝까지 받되 너무 많으면 여기까지만 (고르기 시트용) */
    private const val MAX_PAGES = 5
  }
}

/**
 * 게시물 쓰기 (COMM-04) — 디자인 캔버스 'PostCompose'
 * 위: 닫기 · 게시물 쓰기 · 올리기
 * 무엇을 공유할까요?(코스 · 아카이브 · 둘 다) → 고른 코스 · 아카이브 카드(바꾸기) →
 * (코스 없이 올리면) 여행 지역 → 한마디 → 사진(10장까지) → 가져가면 어떻게 되는지 안내
 * 올리면 닫히고 피드 맨 위에 붙은 뒤 그 게시물 상세로 가요
 */
@Composable
fun PostComposeScreen(course: TripSummary? = null) {
  val context = LocalContext.current
  val viewModel = viewModel { PostComposeViewModel(context.applicationContext, course) }
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()
  val scope = rememberCoroutineScope()
  val focusManager = LocalFocusManager.current
  var askDiscard by remember { mutableStateOf(false) }
  var showCoursePicker by remember { mutableStateOf(false) }
  var showArchivePicker by remember { mutableStateOf(false) }

  val close = { if (viewModel.hasChanges) askDiscard = true else backStack.removeLastOrNull() }
  BackHandler(enabled = !viewModel.isPosting) { close() }
  LaunchedEffect(viewModel) { viewModel.messages.collect { toast.show(it) } }

  val submit: () -> Unit = {
    focusManager.clearFocus()
    scope.launch {
      val posted = viewModel.post() ?: return@launch
      CommunityEvents.rememberPosted(posted)
      CommunityEvents.posted(posted.summary)
      CommunityEvents.messageForDetail("게시물을 올렸어요")
      // 쓰기 화면을 빼고 그 글을 열어요
      backStack.removeAll { it is PostComposeKey }
      backStack.add(PostDetailKey(posted.summary))
    }
  }

  Box(Modifier.fillMaxSize().egPixelBackground(EGPattern.COMMUNITY)) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).imePadding()) {
      // 머리
      Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 20.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        EGIconButton(R.drawable.ic_close, "닫기", { close() }, enabled = !viewModel.isPosting)
        Text(
          "게시물 쓰기",
          style = EGType.pageTitle,
          color = EG.textBody,
          modifier = Modifier.padding(start = 8.dp).weight(1f).semantics { heading() },
        )
        EGButton(
          onClick = submit,
          role = EGButtonRole.PRIMARY,
          size = EGButtonSize.SMALL,
          enabled = viewModel.canPost,
        ) {
          if (viewModel.isPosting) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              CircularProgressIndicator(color = EG.onButtonDisabled, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
              when (viewModel.upload.phase) {
                ArchiveMediaUpload.Phase.PREPARING, ArchiveMediaUpload.Phase.UPLOADING ->
                  Text("${Math.round(viewModel.upload.progress * 100)}%")
                else -> Unit
              }
            }
          } else Text("올리기")
        }
      }

      Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Label("무엇을 공유할까요?")
        SegmentTabs(PostComposeViewModel.Kind.entries, viewModel.kind, { it.label }, EGFont.display(15.sp), { viewModel.kind = it })

        if (viewModel.kind.includesCourse) {
          val course = viewModel.course
          if (course != null) FilledSlot(
            thumb = { ShareThumb(course.thumbnailUrl, R.drawable.ic_map, Color(0xFFEAF3E0), Color(0xFFCFE6C6), size = 44.dp, radius = 10.dp) },
            title = course.title,
            detail = "코스 · ${courseDetail(course)} · 지역은 코스에서 자동으로",
            kindName = "코스",
            onClick = { showCoursePicker = true },
            onRemove = viewModel::removeCourse,
          ) else EmptySlot("공유할 코스 고르기", R.drawable.ic_map) { showCoursePicker = true }
        }
        if (viewModel.kind.includesArchive) {
          val archive = viewModel.archive
          if (archive != null) FilledSlot(
            thumb = { ShareThumb(archive.coverImageUrl, R.drawable.ic_photo, Color(0xFF8E3B3B), EG.outline, iconColor = Color.White, size = 44.dp, radius = 10.dp) },
            title = archive.title,
            detail = "아카이브 · ${archiveDetail(archive)}",
            kindName = "아카이브",
            onClick = { showArchivePicker = true },
            onRemove = viewModel::removeArchive,
          ) else EmptySlot("공유할 아카이브 고르기", R.drawable.ic_photo) { showArchivePicker = true }
        }

        if (viewModel.needsRegion) {
          Text(
            buildAnnotatedString {
              withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("여행 지역 ") }
              withStyle(SpanStyle(color = Color(0xFFA0521A))) { append("· 코스 없이 올리면 꼭 골라주세요") }
            },
            style = EGFont.body(13.sp),
            color = EG.textBody,
            modifier = Modifier.padding(top = 4.dp),
          )
          RegionPicker(viewModel.regions, viewModel::pickRegions)
        }

        Label("한마디", Modifier.padding(top = 4.dp))
        ContentEditor(viewModel)
        PhotoSection(viewModel)
        Note(viewModel.kind)
        val missing = viewModel.missing
        if (missing != null && viewModel.hasChanges) {
          Text(missing, style = EGType.caption, color = EG.warningText)
        }
      }
    }
    EGToastHost(toast, bottomInset = 40.dp)
  }

  if (askDiscard) {
    EGConfirmDialog(
      title = "쓰던 글을 버릴까요?",
      message = "지금 나가면 고른 것과 쓴 글이 사라져요.",
      confirmTitle = "버리기",
      onConfirm = { backStack.removeLastOrNull() },
      onDismiss = { askDiscard = false },
    )
  }

  if (showCoursePicker) {
    EGSheet("공유할 코스", { showCoursePicker = false }) {
      PickList(
        viewModel.tripsPhase,
        viewModel.trips.size,
        "아직 만든 일정이 없어요.\n플래너에서 먼저 여행 일정을 만들어 주세요.",
        viewModel::loadTrips,
      ) {
        viewModel.trips.forEachIndexed { index, trip ->
          PickRow(trip.title, courseDetail(trip), viewModel.course?.tripId == trip.tripId) {
            viewModel.pick(trip)
            showCoursePicker = false
          }
          if (index != viewModel.trips.lastIndex) HorizontalDivider(color = EG.lineSoft)
        }
      }
    }
  }

  if (showArchivePicker) {
    EGSheet("공유할 아카이브", { showArchivePicker = false }) {
      PickList(
        viewModel.archivesPhase,
        viewModel.archives.size,
        "내가 만든 아카이브가 없어요.\n함께 만드는 남의 아카이브는 공유할 수 없어요.",
        viewModel::loadArchives,
      ) {
        viewModel.archives.forEachIndexed { index, item ->
          PickRow(item.title, archiveDetail(item), viewModel.archive?.archiveId == item.archiveId) {
            viewModel.pick(item)
            showArchivePicker = false
          }
          if (index != viewModel.archives.lastIndex) HorizontalDivider(color = EG.lineSoft)
        }
      }
    }
  }
}

private fun courseDetail(trip: TripSummary) = "${TripFormatting.length(trip.startDate, trip.endDate)} · ${trip.placeCount}곳"

private fun archiveDetail(item: MyArchiveSummary) = "${item.theme.label} · 사진·영상 ${item.itemCount}"

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) {
  Text(text, style = EGFont.body(13.sp, FontWeight.Bold), color = EG.textBody, modifier = modifier)
}

/** 고른 카드: 누르면 다른 걸로 바꾸고, 오른쪽 ✕로 빼요 */
@Composable
private fun FilledSlot(
  thumb: @Composable () -> Unit,
  title: String,
  detail: String,
  kindName: String,
  onClick: () -> Unit,
  onRemove: () -> Unit,
) {
  val shape = RoundedCornerShape(16.dp)
  Row(
    Modifier
      .fillMaxWidth()
      .clip(shape)
      .background(EG.surface)
      .border(2.dp, EG.outline, shape),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      Modifier
        .weight(1f)
        .clickable(role = Role.Button, onClickLabel = "다른 ${kindName}로 바꾸기", onClick = onClick)
        .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      thumb()
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(title, style = EGFont.body(14.sp, FontWeight.Bold), color = EG.textBody, maxLines = 1)
        Text(detail, style = EGFont.body(12.sp), color = EG.textSecondary, maxLines = 2)
      }
      Text("바꾸기", style = EGFont.body(13.sp, FontWeight.Bold), color = EG.green)
    }
    Box(
      Modifier
        .size(48.dp)
        .clickable(role = Role.Button, onClick = onRemove)
        .semantics { contentDescription = "$kindName 빼기" },
      contentAlignment = Alignment.Center,
    ) {
      Box(Modifier.size(26.dp).clip(CircleShape).background(EG.outline.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
        EGIcon(R.drawable.ic_close, tint = EG.textSecondary, size = 12.dp)
      }
    }
  }
}

@Composable
private fun EmptySlot(title: String, icon: Int, onClick: () -> Unit) {
  val shape = RoundedCornerShape(16.dp)
  Row(
    Modifier
      .fillMaxWidth()
      .heightIn(min = 64.dp)
      .clip(shape)
      .background(EG.surface)
      .dashedBorder(EG.lineDashed, 16.dp)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    EGIcon(R.drawable.ic_plus, tint = EG.textBody, size = 16.dp)
    Text(title, style = EGFont.body(14.sp, FontWeight.Bold), color = EG.textBody, modifier = Modifier.weight(1f))
    EGIcon(icon, tint = EG.textSecondary, size = 18.dp)
  }
}

@Composable
private fun ContentEditor(viewModel: PostComposeViewModel) {
  var focused by remember { mutableStateOf(false) }
  val shape = RoundedCornerShape(14.dp)
  Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    BasicTextField(
      value = viewModel.content,
      onValueChange = { viewModel.content = it },
      textStyle = EGFont.body(14.sp).copy(color = EG.textTitle, lineHeight = 21.sp),
      cursorBrush = SolidColor(EG.textTitle),
      minLines = 5,
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 110.dp)
        .background(EG.surfaceInput, shape)
        .border(2.dp, if (viewModel.isContentOver) EG.errorLine else if (focused) EG.outline else EG.lineMuted, shape)
        .onFocusChanged { focused = it.isFocused }
        .semantics { contentDescription = "한마디" },
      decorationBox = { inner ->
        Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
          if (viewModel.content.isEmpty()) Text("어떤 여행이었는지 들려주세요", style = EGFont.body(14.sp), color = EG.textPlaceholder)
          inner()
        }
      },
    )
    Text(
      "${viewModel.content.length}/${PostComposeViewModel.MAX_CONTENT}",
      style = EGType.caption,
      color = if (viewModel.isContentOver) EG.errorText else EG.textSecondary,
    )
  }
}

/** 디자인 아래 안내 — 고른 종류에 따라 문장이 바뀌어요 */
// 사진

@Composable
private fun PhotoSection(viewModel: PostComposeViewModel) {
  val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(PostComposeViewModel.PHOTO_LIMIT)) {
    viewModel.addPhotos(it)
  }
  Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Label("사진")
      Text("${viewModel.photos.size} / ${PostComposeViewModel.PHOTO_LIMIT} · 고르지 않아도 돼요", style = EGFont.body(12.sp), color = EG.textSecondary)
    }
    Row(
      Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp, end = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      viewModel.photos.forEachIndexed { index, uri ->
        ComposePhotoTile(uri, isCover = index == 0, enabled = !viewModel.isPosting) { viewModel.removePhoto(uri) }
      }
      if (viewModel.photos.size < PostComposeViewModel.PHOTO_LIMIT) {
        val dash = Color(0xFFA88E76)
        Column(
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
            .clickable(enabled = !viewModel.isPosting, role = Role.Button) {
              picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            .semantics { contentDescription = "사진 추가" },
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          EGIcon(R.drawable.ic_plus, tint = EG.textSecondary, size = 22.dp)
          Text("사진 추가", style = EGFont.body(11.sp, FontWeight.Bold), color = EG.textSecondary)
        }
      }
    }
  }
}

@Composable
private fun ComposePhotoTile(uri: Uri, isCover: Boolean, enabled: Boolean, onRemove: () -> Unit) {
  val shape = RoundedCornerShape(14.dp)
  Box {
    AsyncImage(
      model = uri,
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.size(76.dp).clip(shape).background(EG.surfaceMuted).border(2.dp, EG.outline, shape),
    )
    if (isCover) {
      Text(
        "대표",
        style = EGFont.body(10.sp, FontWeight.Bold),
        color = EG.textBody,
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(5.dp)
          .background(Color(0xFFFAD889), CircleShape)
          .border(1.5.dp, EG.outline, CircleShape)
          .padding(horizontal = 6.dp, vertical = 1.dp),
      )
    }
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

@Composable
private fun Note(kind: PostComposeViewModel.Kind) {
  val text = listOfNotNull(
    if (kind.includesCourse) "코스는 다른 사람이 시작일만 정해서 자기 일정으로 가져갈 수 있어요." else null,
    if (kind.includesArchive) "아카이브는 틀(테마·배치)만 가져갈 수 있고 사진은 복사되지 않아요." else null,
  ).joinToString(" ")
  Text(
    text,
    style = EGFont.body(12.sp).copy(lineHeight = 18.sp),
    color = EG.textSecondary,
    modifier = Modifier.fillMaxWidth().background(EG.surfaceSunken, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
  )
}

/** 고르기 시트 — 불러오는 중 · 실패 · 비었음 · 목록 */
@Composable
private fun PickList(phase: PostComposeViewModel.ListPhase, count: Int, emptyText: String, retry: () -> Unit, rows: @Composable () -> Unit) {
  LaunchedEffect(phase) { if (phase == PostComposeViewModel.ListPhase.IDLE) retry() }
  when {
    phase == PostComposeViewModel.ListPhase.FAILED -> Column(
      Modifier.fillMaxWidth().height(160.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
      Text("목록을 불러오지 못했어요.", style = EGType.caption, color = EG.textSecondary)
      EGButton("다시 시도", retry, role = EGButtonRole.SECONDARY, size = EGButtonSize.SMALL)
    }
    phase != PostComposeViewModel.ListPhase.LOADED -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
      CircularProgressIndicator(color = EG.textSecondary, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
    }
    count == 0 -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
      Text(emptyText, style = EGType.caption.copy(lineHeight = 19.sp), color = EG.textSecondary, textAlign = TextAlign.Center)
    }
    else -> Column(Modifier.fillMaxWidth().egCard(EGCardStyle.STANDARD, padding = 0.dp, radius = 16.dp)) { rows() }
  }
}

@Composable
private fun PickRow(title: String, detail: String, picked: Boolean, onClick: () -> Unit) {
  Row(
    Modifier
      .fillMaxWidth()
      .heightIn(min = 56.dp)
      .clickable(role = Role.Button, onClick = onClick)
      .semantics { selected = picked }
      .padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, style = EGFont.body(15.sp, FontWeight.Medium), color = EG.textBody, maxLines = 1)
      Text(detail, style = EGType.captionSmall, color = EG.textSecondary)
    }
    if (picked) EGIcon(R.drawable.ic_check, tint = EG.green, size = 16.dp)
  }
}
