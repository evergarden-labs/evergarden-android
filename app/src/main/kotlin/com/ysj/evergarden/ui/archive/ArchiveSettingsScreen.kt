package com.ysj.evergarden.ui.archive

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.archive.ArchiveApi
import com.ysj.evergarden.archive.ArchiveItem
import com.ysj.evergarden.archive.ArchiveSlots
import com.ysj.evergarden.archive.ArchiveTheme
import com.ysj.evergarden.archive.ArchiveUpdateBody
import com.ysj.evergarden.archive.CollaboratorRole
import com.ysj.evergarden.archive.designOptions
import com.ysj.evergarden.archive.designTitle
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGBanner
import com.ysj.evergarden.designsystem.EGBannerKind
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGConfirmDialog
import com.ysj.evergarden.designsystem.EGFieldMessage
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGMenu
import com.ysj.evergarden.designsystem.EGMenuItem
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGTextField
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.network.PageSize
import com.ysj.evergarden.planner.PlannerApi
import com.ysj.evergarden.planner.TripSummary
import com.ysj.evergarden.ui.planner.TripProblem
import kotlinx.coroutines.launch

/**
 * 아카이브 설정 (ARCH-02 이름 · 테마 · 디자인 / ARCH-17 일정 연결 · 해제 / ARCH-09 삭제, iOS `ArchiveSettingsModel`)
 * - 고친 것은 '저장'을 눌러야 보내요. 바뀐 것만 보내고, 결과는 보기 화면 상태에 바로 넣어요
 * - 이름 · 테마 · 디자인은 함께 만드는 사람도 바꿀 수 있어요. 공동 편집이 끝나면 못 바꿔요
 * - 일정 연결 · 삭제는 만든 사람만 (공동 편집이 끝나도 돼요)
 * - 테마를 바꾸면 사진을 보던 순서대로 새 테마 장수 · 자리에 다시 놓아요
 *   (책은 한 쪽에 한 장만 그려서, 자리를 그대로 두면 사진이 가려져요). 사진 · 캡션 · 스티커는 그대로
 */
class ArchiveSettingsModel(val archive: ArchiveDetailViewModel) {
  var title by mutableStateOf(archive.title)
  var theme by mutableStateOf(archive.theme)
    private set
  var designKey by mutableStateOf(archive.designKey)
  /** 연결할 일정. null이면 연결 안 함 */
  var tripId by mutableStateOf(archive.detail?.linkedTripId)
  var trips by mutableStateOf<List<TripSummary>>(emptyList())
    private set
  var tripsFailed by mutableStateOf(false)
    private set
  var isSaving by mutableStateOf(false)
    private set
  var isDeleting by mutableStateOf(false)
    private set
  var titleProblem by mutableStateOf<String?>(null)
  var serverProblem by mutableStateOf<TripProblem?>(null)
  /** 테마를 바꾼 뒤 사진 자리 저장이 실패했으면 다음 저장 때 다시 해요 */
  private var pendingRepack by mutableStateOf<List<ArchiveItem>?>(null)

  val isOwner get() = archive.detail?.myRole == CollaboratorRole.OWNER
  /** 이름 · 테마 · 디자인을 바꿀 수 있는지 */
  val canEditLook get() = !archive.isReadOnly
  val trimmedTitle get() = title.trim()

  private val originalTripId get() = archive.detail?.linkedTripId
  private val titleChanged get() = trimmedTitle != archive.title
  private val themeChanged get() = theme != archive.theme
  private val designChanged get() = theme.designKey(designKey) != archive.designKey
  private val tripChanged get() = isOwner && tripId != originalTripId

  val hasChanges get() = (canEditLook && (titleChanged || themeChanged || designChanged)) || tripChanged || pendingRepack != null
  val canSave get() = hasChanges && trimmedTitle.isNotEmpty() && !isSaving && !isDeleting
  val selectedTrip get() = trips.firstOrNull { it.tripId == tripId }

  /** 고를 수 있는 일정인지 — 다른 아카이브에 연결된 일정은 못 골라요 (ADR-001) */
  fun isAvailable(trip: TripSummary) = trip.linkedArchiveId == null || trip.linkedArchiveId == archive.archiveId

  fun selectTheme(option: ArchiveTheme) {
    if (option == theme) return
    theme = option
    designKey = option.designKey(if (option == archive.theme) archive.designKey else designKey)
    serverProblem = null
  }

  /** 연결할 일정 후보 — 최근 것부터 최대 100개 (만들기 화면과 같아요) */
  suspend fun loadTrips() {
    if (!isOwner) return
    try {
      val all = mutableListOf<TripSummary>()
      for (page in 1..2) {
        val result = Api.client.page(PlannerApi.trips(page, PageSize.MAX))
        all += result.items
        if (!result.meta.hasNext) break
      }
      trips = all
      tripsFailed = false
    } catch (_: ApiError) {
      tripsFailed = true
    }
  }

  /** 다 저장했으면 true */
  suspend fun save(): Boolean {
    if (!canSave) return false
    isSaving = true
    serverProblem = null
    try {
      saveLook()
      pendingRepack?.let { pending ->
        archive.apply(Api.client.data(ArchiveApi.saveLayout(archive.archiveId, pending)))
        pendingRepack = null
      }
      if (tripChanged) {
        val target = tripId
        archive.apply(
          if (target != null) Api.client.data(ArchiveApi.linkTrip(archive.archiveId, target))
          else Api.client.data(ArchiveApi.unlinkTrip(archive.archiveId)),
        )
      }
      ArchiveEvents.changed()
      return true
    } catch (e: ApiError) {
      handle(e)
      return false
    } finally {
      isSaving = false
    }
  }

  /** 이름 · 테마 · 디자인. 테마가 바뀌면 사진 자리도 새 테마에 맞춰 둬요 */
  private suspend fun saveLook() {
    if (!canEditLook || !(titleChanged || themeChanged || designChanged)) return
    val sendTheme = themeChanged
    val body = ArchiveUpdateBody(
      title = trimmedTitle.takeIf { titleChanged },
      theme = theme.takeIf { sendTheme },
      designKey = theme.designKey(designKey).takeIf { sendTheme || designChanged },
    )
    // 바꾸기 전 테마로 나눈 쪽 그대로 — 보던 순서
    val readingOrder = archive.pages.flatMap { it.items }
    archive.apply(Api.client.data(ArchiveApi.update(archive.archiveId, body)))
    title = archive.title
    if (sendTheme && readingOrder.isNotEmpty()) {
      pendingRepack = ArchiveSlots.repacked(readingOrder, archive.theme)
      archive.currentPage = 0
    }
  }

  private suspend fun handle(error: ApiError) {
    when (error.code) {
      ApiErrorCode.TRIP_ARCHIVE_ALREADY_LINKED -> {
        serverProblem = TripProblem("이 일정엔 이미 다른 아카이브가 있어요.", "다른 일정을 골라 주세요.")
        tripId = originalTripId
        loadTrips()
      }
      ApiErrorCode.TRIP_NOT_FOUND -> {
        serverProblem = TripProblem("고른 일정을 찾을 수 없어요.", "지워진 일정이에요. 다른 일정을 골라 주세요.")
        tripId = originalTripId
        loadTrips()
      }
      ApiErrorCode.COLLABORATION_CLOSED -> {
        serverProblem = TripProblem("공동 편집이 끝났어요.", "이름 · 테마는 더 바꿀 수 없어요.")
        archive.load()
      }
      else -> {
        val reason = error.fieldErrors["title"]
        when {
          reason != null -> titleProblem = reason
          pendingRepack != null -> serverProblem = TripProblem("테마는 바꿨지만 사진 자리를 맞추지 못했어요.", "저장을 한 번 더 눌러 주세요.")
          else -> serverProblem = TripProblem("저장하지 못했어요.", error.userMessage)
        }
      }
    }
  }

  /** 지웠으면 true */
  suspend fun delete(): Boolean {
    isDeleting = true
    return try {
      Api.client.execute(ArchiveApi.delete(archive.archiveId))
      ArchiveEvents.changed()
      true
    } catch (e: ApiError) {
      serverProblem = TripProblem("아카이브를 삭제하지 못했어요.", e.userMessage)
      false
    } finally {
      isDeleting = false
    }
  }
}

/**
 * 아카이브 설정 — 디자인 캔버스 '4 아카이브 › ArchiveSettings' (iOS `ArchiveSettingsView`)
 * 이름 → 테마 → 디자인 → 연결된 여행 일정 → 저장 → 이 아카이브 삭제
 * 함께 만드는 사람에겐 일정 연결 · 삭제가 안 보여요 (만든 사람만)
 * [onClose]는 저장했거나 그냥 나갈 때, [onDeleted]는 지웠을 때 (목록으로)
 */
@Composable
fun ArchiveSettingsScreen(archive: ArchiveDetailViewModel, onClose: () -> Unit, onDeleted: () -> Unit) {
  val model = remember(archive) { ArchiveSettingsModel(archive) }
  val scope = rememberCoroutineScope()
  val focus = LocalFocusManager.current
  var confirmLeave by remember { mutableStateOf(false) }
  var confirmDelete by remember { mutableStateOf(false) }

  fun back() {
    if (model.isSaving || model.isDeleting) return
    if (model.hasChanges) confirmLeave = true else onClose()
  }

  LaunchedEffect(model) { model.loadTrips() }
  // 시스템 뒤로 — 보기 화면보다 나중에 그려서 이게 먼저 받아요
  BackHandler { back() }

  Column(
    Modifier
      .fillMaxSize()
      .egPixelBackground(EGPattern.ARCHIVE)
      .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
      .windowInsetsPadding(WindowInsets.statusBars)
      .imePadding(),
  ) {
    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      Box(
        Modifier
          .size(44.dp)
          .clickable(enabled = !model.isSaving && !model.isDeleting, role = Role.Button, onClick = ::back)
          .semantics { contentDescription = "뒤로" },
        contentAlignment = Alignment.Center,
      ) { EGIcon(R.drawable.ic_back, tint = EG.textBody, size = 19.dp) }
      Text("아카이브 설정", style = EGFont.display(24.sp), color = EG.textBody, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
    }

    Column(
      Modifier
        .weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      if (!model.canEditLook) EGBanner(EGBannerKind.WARNING, "이름 · 테마는 바꿀 수 없어요.", title = "공동 편집이 끝났어요")

      EGTextField(
        "이름",
        model.title,
        { model.title = it; model.titleProblem = null },
        placeholder = "예) 제주 겨울 귤밭",
        message = model.titleProblem?.let { EGFieldMessage.Error(it) },
        maxLength = 60,
        enabled = model.canEditLook,
      )

      ThemePicker(model) { focus.clearFocus() }
      DesignPicker(model) { focus.clearFocus() }
      if (model.isOwner) TripSection(model)

      model.serverProblem?.let { EGBanner(EGBannerKind.ERROR, it.message, title = it.title) }

      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EGButton(
          {
            focus.clearFocus()
            scope.launch { if (model.save()) onClose() }
          },
          Modifier.fillMaxWidth().padding(top = 4.dp),
          size = EGButtonSize.LARGE,
          enabled = model.canSave,
        ) {
          if (model.isSaving) CircularProgressIndicator(color = EG.textTitle, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
          else Text("저장")
        }
        if (model.isOwner) {
          Box(
            Modifier
              .fillMaxWidth()
              .height(44.dp)
              .clickable(enabled = !model.isSaving && !model.isDeleting, role = Role.Button) { confirmDelete = true },
            contentAlignment = Alignment.Center,
          ) {
            if (model.isDeleting) {
              CircularProgressIndicator(color = DeleteRed, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            } else {
              Text("이 아카이브 삭제", style = EGFont.body(14.sp, FontWeight.Bold), color = DeleteRed)
            }
          }
          Text(
            "삭제해도 연결된 일정은 남아요 · 공유한 게시물은 '원본 삭제됨'으로 남아요",
            style = EGFont.body(11.sp),
            color = EG.textPlaceholder,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
  }

  if (confirmLeave) {
    EGConfirmDialog(
      title = "저장하지 않고 나갈까요?",
      message = "바꾼 내용은 사라져요.",
      confirmTitle = "나가기",
      onConfirm = onClose,
      onDismiss = { confirmLeave = false },
    )
  }
  if (confirmDelete) {
    EGConfirmDialog(
      title = "이 아카이브를 삭제할까요?",
      message = "사진 · 영상 · 캡션 · 스티커가 모두 사라지고 되돌릴 수 없어요. 연결된 일정은 남아요.",
      confirmTitle = "삭제",
      onConfirm = { scope.launch { if (model.delete()) onDeleted() } },
      onDismiss = { confirmDelete = false },
    )
  }
}

private val DeleteRed = Color(0xFFB3261E)

@Composable
private fun ThemePicker(model: ArchiveSettingsModel, onBefore: () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("테마", style = EGType.label, color = EG.textBody)
    Row(Modifier.alpha(if (model.canEditLook) 1f else 0.5f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      ArchiveTheme.entries.forEach { option ->
        val selected = option == model.theme
        val shape = RoundedCornerShape(12.dp)
        Box(
          Modifier
            .weight(1f)
            .height(40.dp)
            .background(EG.surface, shape)
            .border(if (selected) 3.dp else 2.dp, if (selected) EG.outline else EG.lineMuted, shape)
            .clickable(enabled = model.canEditLook, role = Role.Button) {
              onBefore()
              model.selectTheme(option)
            }
            .semantics {
              contentDescription = option.label
              this.selected = selected
            },
          contentAlignment = Alignment.Center,
        ) {
          Text(
            if (selected) "✓ ${option.label}" else option.label,
            style = EGFont.display(if (option == ArchiveTheme.POLAROID) 14.sp else 15.sp),
            color = EG.textTitle,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics {},
          )
        }
      }
    }
    Text(
      if (model.theme != model.archive.theme) {
        "저장하면 사진을 보던 순서대로 ${model.theme.label} 자리에 다시 놓아요. 사진과 캡션은 그대로예요."
      } else {
        "테마를 바꿔도 사진과 캡션은 그대로예요."
      },
      style = EGFont.body(12.sp),
      color = EG.textSecondary,
    )
  }
}

@Composable
private fun DesignPicker(model: ArchiveSettingsModel, onBefore: () -> Unit) {
  val options = model.theme.designOptions
  Column(Modifier.alpha(if (model.canEditLook) 1f else 0.5f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(model.theme.designTitle, style = EGType.label, color = EG.textBody)
    val rowState = rememberLazyListState()
    // 고른 디자인이 보이게 (테마를 바꿀 때도)
    LaunchedEffect(model.theme) {
      val index = options.indexOfFirst { it.key == model.designKey }
      if (index >= 0) rowState.scrollToItem(index)
    }
    LazyRow(
      Modifier.bleed(20.dp),
      state = rowState,
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      userScrollEnabled = true,
    ) {
      items(options, key = { it.key }) { option ->
        ArchiveDesignTile(option, option.key == model.designKey) {
          if (!model.canEditLook) return@ArchiveDesignTile
          onBefore()
          model.designKey = option.key
        }
      }
    }
  }
}

@Composable
private fun TripSection(model: ArchiveSettingsModel) {
  var open by remember { mutableStateOf(false) }
  val shape = RoundedCornerShape(14.dp)
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("연결된 여행 일정", style = EGType.label, color = EG.textBody)
    Box {
      if (model.tripId != null) {
        val trip = model.selectedTrip
        Row(
          Modifier
            .fillMaxWidth()
            .background(EG.surfaceInput, shape)
            .border(2.dp, EG.outline, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          EGIcon(R.drawable.ic_calendar, tint = EG.green, size = 17.dp)
          Column(
            Modifier
              .weight(1f)
              .clip(RoundedCornerShape(6.dp))
              .clickable(role = Role.Button, onClickLabel = "다른 일정으로 바꾸기") { open = true },
            verticalArrangement = Arrangement.spacedBy(1.dp),
          ) {
            Text(trip?.title ?: "연결된 일정", style = EGFont.body(14.sp, FontWeight.Bold), color = EG.textTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            trip?.let { Text(tripSubtitle(it), style = EGFont.body(12.sp), color = EG.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
          }
          Box(Modifier.height(37.dp)) {
            Box(Modifier.matchParentSize().padding(top = 3.dp).background(EG.outline, CircleShape))
            Box(
              Modifier
                .height(34.dp)
                .background(EG.surface, CircleShape)
                .border(2.dp, EG.outline, CircleShape)
                .clickable(role = Role.Button) { model.tripId = null }
                .padding(horizontal = 12.dp),
              contentAlignment = Alignment.Center,
            ) { Text("연결 해제", style = EGFont.body(12.sp, FontWeight.Bold), color = EG.textBody) }
          }
        }
      } else {
        Row(
          Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(EG.surface)
            .drawBehind {
              drawRoundRect(
                EG.lineDashed,
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
              )
            }
            .clickable(role = Role.Button) { open = true }
            .padding(horizontal = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("+ 일정 연결하기", style = EGFont.body(14.sp, FontWeight.Bold), color = EG.textBody)
          Spacer(Modifier.weight(1f))
          Text("연결 안 됨", style = EGFont.body(12.sp), color = EG.textSecondary)
        }
      }
      EGMenu(
        open,
        { open = false },
        if (model.trips.isEmpty()) {
          listOf(EGMenuItem(if (model.tripsFailed) "일정 목록을 불러오지 못했어요" else "만든 일정이 없어요", enabled = false) {})
        } else {
          model.trips.map { trip ->
            val available = model.isAvailable(trip)
            val mark = if (trip.tripId == model.tripId) "✓ " else ""
            EGMenuItem("$mark${trip.title} · ${if (available) tripSubtitle(trip) else "이미 다른 아카이브와 연결됨"}", enabled = available) {
              model.tripId = trip.tripId
              model.serverProblem = null
            }
          }
        },
      )
    }
    Text(
      if (model.tripsFailed) "일정 목록을 불러오지 못했어요. 잠시 뒤 다시 들어와 주세요." else "연결을 바꾸거나 끊어도 일정과 아카이브 내용은 그대로 남아요.",
      style = EGFont.body(12.sp),
      color = EG.textSecondary,
    )
  }
}
