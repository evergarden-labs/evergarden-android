package com.ysj.evergarden.ui.archive

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.archive.ArchiveApi
import com.ysj.evergarden.archive.ArchiveBackdrop
import com.ysj.evergarden.archive.ArchiveCover
import com.ysj.evergarden.archive.ArchiveCreateBody
import com.ysj.evergarden.archive.ArchiveDesignOption
import com.ysj.evergarden.archive.ArchiveProp
import com.ysj.evergarden.archive.ArchiveSticker
import com.ysj.evergarden.archive.ArchiveTheme
import com.ysj.evergarden.archive.PolaroidFrame
import com.ysj.evergarden.archive.ScrapTape
import com.ysj.evergarden.archive.designOptions
import com.ysj.evergarden.archive.designTitle
import com.ysj.evergarden.archive.summary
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
import com.ysj.evergarden.planner.TripFormatting
import com.ysj.evergarden.planner.TripSummary
import com.ysj.evergarden.ui.ArchiveDetailKey
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.planner.TripProblem
import kotlinx.coroutines.launch

/**
 * 새 아카이브 · ARCH-01 — 디자인 캔버스 '4 아카이브 › ArchiveCreate' (iOS `ArchiveCreateView`)
 * - 이름(1~60자) · 테마 4종 · 테마별 디자인(표지 · 틀 · 테이프) · 여행 일정 연결(선택)
 * - 디자인 키 접두사는 테마와 맞아야 해요(ADR-071). 테마를 바꾸면 그 테마의 디자인으로 바꿔 둬요
 * - 일정 하나엔 아카이브 하나만(ADR-001) — 이미 연결된 일정은 고를 수 없게
 * - 기간은 입력받지 않아요. 사진 촬영일로 서버가 채워요(ADR-030)
 */
@Composable
fun ArchiveCreateScreen() {
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val focus = LocalFocusManager.current

  var title by rememberSaveable { mutableStateOf("") }
  var theme by rememberSaveable { mutableStateOf(ArchiveTheme.ALBUM) }
  var designKey by rememberSaveable { mutableStateOf(ArchiveTheme.ALBUM.defaultDesignKey) }
  var tripId by rememberSaveable { mutableStateOf<Long?>(null) }
  var trips by remember { mutableStateOf<List<TripSummary>>(emptyList()) }
  var tripsFailed by remember { mutableStateOf(false) }
  var isSaving by rememberSaveable { mutableStateOf(false) }
  var titleProblem by rememberSaveable { mutableStateOf<String?>(null) }
  var serverProblem by remember { mutableStateOf<TripProblem?>(null) }
  var confirmClose by rememberSaveable { mutableStateOf(false) }

  val trimmedTitle = title.trim()
  val close: () -> Unit = { if (trimmedTitle.isEmpty()) backStack.removeLastOrNull() else confirmClose = true }
  BackHandler(enabled = !isSaving) { close() }

  /** 연결할 일정 후보 — 최근 것부터 최대 100개면 충분 */
  suspend fun loadTrips() {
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

  LaunchedEffect(Unit) { loadTrips() }

  fun create() {
    isSaving = true
    scope.launch {
      try {
        val detail = Api.client.data(ArchiveApi.create(ArchiveCreateBody(trimmedTitle, theme, theme.designKey(designKey), tripId)))
        ArchiveEvents.rememberCreated(detail)
        ArchiveEvents.changed()
        // 이 화면을 닫고 그 자리에 만든 아카이브를 쌓아요
        backStack.removeLastOrNull()
        backStack.add(ArchiveDetailKey(detail.summary))
      } catch (e: ApiError) {
        when (e.code) {
          ApiErrorCode.TRIP_ARCHIVE_ALREADY_LINKED -> {
            serverProblem = TripProblem("이 일정엔 이미 다른 아카이브가 있어요.", "다른 일정을 고르거나 연결하지 않고 만들어 주세요.")
            tripId = null
            // 목록에 바로 '이미 연결됨'으로 보이게 다시 받아요
            loadTrips()
          }
          ApiErrorCode.TRIP_NOT_FOUND -> {
            serverProblem = TripProblem("고른 일정을 찾을 수 없어요.", "지워진 일정이에요. 다른 일정을 골라 주세요.")
            tripId = null
            loadTrips()
          }
          else -> {
            val reason = e.fieldErrors["title"]
            if (reason != null) titleProblem = reason else serverProblem = TripProblem("아카이브를 만들지 못했어요.", e.userMessage)
          }
        }
      } finally {
        isSaving = false
      }
    }
  }

  Column(
    Modifier
      .fillMaxSize()
      .egPixelBackground(EGPattern.ARCHIVE)
      .windowInsetsPadding(WindowInsets.statusBars)
      .imePadding(),
  ) {
    // 머리
    Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      Box(
        Modifier
          .size(44.dp)
          .clickable(enabled = !isSaving, role = Role.Button, onClick = close)
          .semantics { contentDescription = "닫기" },
        contentAlignment = Alignment.Center,
      ) { EGIcon(R.drawable.ic_close, tint = EG.textBody, size = 18.dp) }
      Text("새 아카이브", style = EGFont.display(24.sp), color = EG.textBody, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
    }

    // 입력
    Column(
      Modifier
        .weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      EGTextField(
        "이름",
        title,
        { title = it; titleProblem = null },
        placeholder = "예) 제주 겨울 귤밭",
        message = titleProblem?.let { EGFieldMessage.Error(it) },
        maxLength = 60,
      )

      // 테마
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("테마", "· 나중에 바꿀 수 있어요")
        ArchiveTheme.entries.chunked(2).forEach { row ->
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { option ->
              ThemeCard(option, option == theme, Modifier.weight(1f)) {
                focus.clearFocus()
                if (option != theme) {
                  theme = option
                  designKey = option.designKey(designKey)
                  serverProblem = null
                }
              }
            }
          }
        }
      }

      // 디자인
      val options = theme.designOptions
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(theme.designTitle, "${options.size}종 · 새 디자인이 계속 추가돼요")
        val rowState = rememberLazyListState()
        // 테마를 바꾸면 고른 디자인이 보이게
        LaunchedEffect(theme) {
          val index = options.indexOfFirst { it.key == designKey }
          if (index >= 0) rowState.animateScrollToItem(index)
        }
        LazyRow(
          Modifier.bleed(20.dp),
          state = rowState,
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(options, key = { it.key }) { option ->
            ArchiveDesignTile(option, option.key == designKey) {
              focus.clearFocus()
              designKey = option.key
            }
          }
        }
      }

      // 일정
      TripPicker(trips, tripId, tripsFailed) {
        tripId = it
        serverProblem = null
      }

      serverProblem?.let { EGBanner(EGBannerKind.ERROR, it.message, title = it.title) }

      Text(
        "여행 기간은 따로 입력하지 않아요. 아카이브에 넣은 사진의 촬영일로 자동으로 채워져요.",
        style = EGFont.body(12.sp).copy(lineHeight = 18.sp),
        color = EG.textSecondary,
        modifier = Modifier
          .fillMaxWidth()
          .background(Color(0xFFF3EADD), RoundedCornerShape(14.dp))
          .padding(horizontal = 12.dp, vertical = 10.dp),
      )
    }

    // 아래 버튼
    Column(
      Modifier
        .fillMaxWidth()
        .background(EG.background)
        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp)
        .navigationBarsPadding(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (trimmedTitle.isEmpty()) Text("이름을 적어 주세요", style = EGType.captionSmall, color = EG.textSecondary)
      EGButton(::create, Modifier.fillMaxWidth(), size = EGButtonSize.LARGE, enabled = trimmedTitle.isNotEmpty() && !isSaving) {
        if (isSaving) CircularProgressIndicator(color = EG.textTitle, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
        else Text("${theme.label} 아카이브 만들기")
      }
    }
  }

  if (confirmClose) {
    EGConfirmDialog(
      title = "만들던 아카이브를 닫을까요?",
      message = "적은 내용은 저장되지 않아요.",
      confirmTitle = "닫기",
      onConfirm = { backStack.removeLastOrNull() },
      onDismiss = { confirmClose = false },
    )
  }
}

/** 부모의 좌우 여백을 넘어 화면 끝까지 펼쳐요 (가로 줄이 가장자리에서 잘리지 않게) */
internal fun Modifier.bleed(horizontal: Dp) = layout { measurable, constraints ->
  val extra = (horizontal * 2).roundToPx()
  val width = constraints.maxWidth + extra
  val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
  layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}

@Composable
internal fun SectionLabel(title: String, note: String) {
  Text(
    buildAnnotatedString {
      append("$title ")
      withStyle(SpanStyle(color = EG.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Normal)) { append(note) }
    },
    style = EGType.label,
    color = EG.textBody,
  )
}

/** 여행 일정 연결 (선택) — 누르면 메뉴. 이미 연결된 일정은 흐리게 */
@Composable
private fun TripPicker(trips: List<TripSummary>, tripId: Long?, failed: Boolean, onPick: (Long?) -> Unit) {
  var open by remember { mutableStateOf(false) }
  val selected = trips.firstOrNull { it.tripId == tripId }
  val shape = RoundedCornerShape(16.dp)
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SectionLabel("여행 일정 연결", "· 선택")
    Box {
      Row(
        Modifier
          .fillMaxWidth()
          .height(56.dp)
          .clip(shape)
          .background(Color.White)
          .border(2.dp, EG.outline, shape)
          .clickable(role = Role.Button) { open = true }
          .semantics(mergeDescendants = true) { contentDescription = "여행 일정 연결, ${selected?.title ?: "연결 안 함"}" }
          .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        EGIcon(R.drawable.ic_calendar, tint = EG.textSecondary, size = 18.dp)
        Column(Modifier.weight(1f).clearAndSetSemantics {}) {
          Text(selected?.title ?: "연결 안 함", style = EGFont.body(15.sp, FontWeight.Bold), color = EG.textTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
          if (selected != null) Text(tripSubtitle(selected), style = EGFont.body(12.sp), color = EG.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        EGIcon(R.drawable.ic_chevron_down, tint = EG.textBody, size = 14.dp)
      }
      EGMenu(
        open,
        { open = false },
        listOf(EGMenuItem(if (tripId == null) "✓ 연결 안 함" else "연결 안 함") { open = false; onPick(null) }) +
          trips.map { trip ->
            val linked = trip.linkedArchiveId != null
            val mark = if (trip.tripId == tripId) "✓ " else ""
            EGMenuItem("$mark${trip.title} · ${if (linked) "이미 연결됨" else tripSubtitle(trip)}", enabled = !linked) {
              open = false
              onPick(trip.tripId)
            }
          },
      )
    }
    Text(
      if (failed) "일정 목록을 불러오지 못했어요. 연결은 나중에 설정에서 할 수 있어요." else "일정 하나에는 아카이브 하나만 연결돼요.",
      style = EGFont.body(12.sp),
      color = EG.textSecondary,
    )
  }
}

/** "2027.01.10 – 01.12 · 제주특별자치도" */
internal fun tripSubtitle(trip: TripSummary): String {
  val period = TripFormatting.period(trip.startDate, trip.endDate)
  val regions = trip.regions.joinToString(", ") { it.name }
  return if (regions.isEmpty()) period else "$period · $regions"
}

private val CardFill = Color(0xFFFFFAF2)
private val CardLine = Color(0xFFDCCBB8)
private val CheckFill = Color(0xFF8CC47E)

/** 테마 카드 — 작은 장면 + 이름 + 한 줄 설명 */
@Composable
private fun ThemeCard(theme: ArchiveTheme, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
  val shape = RoundedCornerShape(18.dp)
  Box(
    modifier
      .clip(shape)
      .background(CardFill)
      .border(if (selected) 3.dp else 2.dp, if (selected) EG.outline else CardLine, shape)
      .clickable(role = Role.Button, onClick = onClick)
      .semantics(mergeDescendants = true) {
        contentDescription = "${theme.label}, ${theme.summary}"
        this.selected = selected
      },
  ) {
    Column(Modifier.padding(10.dp).clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(8.dp)) {
      ThemeScene(theme, Modifier.fillMaxWidth().height(86.dp).clip(RoundedCornerShape(12.dp)))
      Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(theme.label, style = EGFont.display(18.sp), color = EG.textTitle)
        Text(theme.summary, style = EGFont.body(12.sp), color = EG.textSecondary, minLines = 2, maxLines = 2)
      }
    }
    if (selected) {
      Box(
        Modifier
          .align(Alignment.TopEnd)
          .padding(8.dp)
          .size(26.dp)
          .background(CheckFill, CircleShape)
          .border(2.dp, EG.outline, CircleShape),
        contentAlignment = Alignment.Center,
      ) { EGIcon(R.drawable.ic_check, tint = Color(0xFF22331C), size = 12.dp) }
    }
  }
}

/** 테마 카드 위 작은 장면 (디자인 캔버스 그대로) */
@Composable
private fun ThemeScene(theme: ArchiveTheme, modifier: Modifier) {
  BoxWithConstraints(modifier) {
    val midX = maxWidth / 2
    /** (x, y)를 가운데로 놓기 */
    fun Modifier.at(x: Dp, y: Dp, w: Dp, h: Dp) = this.offset(x - w / 2, y - h / 2).size(w, h)
    when (theme) {
      ArchiveTheme.BOOK -> {
        Box(Modifier.fillMaxSize().background(Color(0xFFB98456)).archiveTiled(ArchiveBackdrop.SHELF.image))
        Row(
          Modifier.fillMaxSize().padding(bottom = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
          verticalAlignment = Alignment.Bottom,
        ) {
          listOf(ArchiveCover.SEA to 72, ArchiveCover.MAPLE to 64, ArchiveCover.FOREST to 76).forEach { (cover, h) ->
            PixelArt(cover.spine, Modifier.height(h.dp))
          }
          PixelArt(
            ArchiveCover.NIGHT.spine,
            Modifier.height(68.dp).graphicsLayer { rotationZ = 8f; transformOrigin = TransformOrigin(0f, 1f) },
          )
        }
      }
      ArchiveTheme.POLAROID -> {
        Box(Modifier.fillMaxSize().background(Color(0xFFF5F1EA)).archiveTiled(ArchiveBackdrop.WALL.image))
        SampleFrame(PolaroidFrame.WHITE, Color(0xFF8FC4EC), Modifier.at(midX - 22.dp, 44.dp, 64.dp * PolaroidFrame.ASPECT, 64.dp).rotate(-6f))
        SampleFrame(PolaroidFrame.MINT, Color(0xFFF6C9A8), Modifier.at(midX + 26.dp, 48.dp, 64.dp * PolaroidFrame.ASPECT, 64.dp).rotate(5f))
        PixelArt(ArchiveProp.clip, Modifier.at(midX, 12.dp, 10.dp, 20.dp))
      }
      ArchiveTheme.ALBUM -> {
        Box(Modifier.fillMaxSize().background(Color(0xFFB98456)).archiveTiled(ArchiveBackdrop.SHELF.image))
        PixelArt(ArchiveCover.FOREST.image, Modifier.at(midX - 20.dp, 44.dp, 56.dp, 72.dp).rotate(-4f))
        PixelArt(ArchiveCover.TANGERINE.image, Modifier.at(midX + 22.dp, 46.dp, 56.dp, 72.dp).rotate(5f))
      }
      ArchiveTheme.SCRAPBOOK -> {
        Box(Modifier.fillMaxSize().background(Color(0xFFCFA270)).archiveTiled(ArchiveBackdrop.CORK.image))
        Box(
          Modifier
            .at(midX - 18.dp, 42.dp, 56.dp, 46.dp)
            .rotate(-7f)
            .background(SkyGrass(Color(0xFF8FC4EC), 0.55f))
            .border(3.dp, Color(0xFFFFFDF8)),
        )
        PixelArt(ScrapTape.PINK.image, Modifier.at(midX - 18.dp, 18.dp, 44.dp, 11.dp).rotate(-12f), ContentScale.FillBounds)
        PixelArt(ArchiveSticker.STAR.image, Modifier.at(midX + 34.dp, 30.dp, 21.dp, 21.dp))
        PixelArt(ArchiveSticker.HEART.image, Modifier.at(midX + 30.dp, 60.dp, 18.dp, 18.dp))
      }
    }
  }
}

/** 위는 하늘, 아래는 풀 */
private fun SkyGrass(sky: Color, split: Float) = Brush.verticalGradient(
  0f to sky, split to sky, split to Color(0xFF8CC47E), 1f to Color(0xFF8CC47E),
)

/** 하늘 · 풀 그림이 든 작은 폴라로이드 */
@Composable
private fun SampleFrame(frame: PolaroidFrame, sky: Color, modifier: Modifier) {
  BoxWithConstraints(modifier) {
    Box(
      Modifier
        .offset(maxWidth * PolaroidFrame.HOLE_X, maxHeight * PolaroidFrame.HOLE_Y)
        .size(maxWidth * PolaroidFrame.HOLE_W, maxHeight * PolaroidFrame.HOLE_H)
        .background(SkyGrass(sky, 0.5f)),
    )
    PixelArt(frame.image, Modifier.fillMaxSize(), ContentScale.FillBounds)
  }
}

/** 디자인 칸 (나중에 설정 화면에서도 써요) */
@Composable
fun ArchiveDesignTile(option: ArchiveDesignOption, selected: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(14.dp)
  Column(
    Modifier
      .width(76.dp)
      .clip(shape)
      .background(if (selected) Color(0xFFFFF1C9) else CardFill)
      .border(if (selected) 3.dp else 2.dp, if (selected) EG.outline else Color(0xFFE2D3C1), shape)
      .clickable(role = Role.Button, onClick = onClick)
      .semantics(mergeDescendants = true) {
        contentDescription = option.label
        this.selected = selected
      }
      .padding(horizontal = 4.dp, vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Box(Modifier.height(78.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
      PixelArt(option.image, Modifier.height(option.previewHeight.dp).width(64.dp))
    }
    Text(
      option.label,
      style = EGFont.body(12.sp, FontWeight.Bold),
      color = EG.textTitle,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.clearAndSetSemantics {},
    )
  }
}
