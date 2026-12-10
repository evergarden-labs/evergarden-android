package com.ysj.evergarden.ui.archive

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.ysj.evergarden.archive.ArchiveBackdrop
import com.ysj.evergarden.archive.ArchiveCover
import com.ysj.evergarden.archive.ArchiveDecoration
import com.ysj.evergarden.archive.ArchiveItem
import com.ysj.evergarden.archive.ArchivePage
import com.ysj.evergarden.archive.ArchivePaging
import com.ysj.evergarden.archive.ArchiveProp
import com.ysj.evergarden.archive.ArchiveSlots
import com.ysj.evergarden.archive.ArchiveText
import com.ysj.evergarden.archive.ArchiveTheme
import com.ysj.evergarden.archive.PolaroidFrame
import com.ysj.evergarden.archive.ScrapTape
import com.ysj.evergarden.designsystem.EGFont
import java.time.LocalDate

/**
 * 디자인 쪽 폭(362)을 기준으로 실제 폭에 맞춰 크기를 키우고 줄여요.
 * [d] 길이, [t] 글자 크기 (글꼴 크기 설정과 상관없이 쪽에 맞춰요)
 */
internal class PageScale(val scale: Float, private val density: Density) {
  fun d(value: Float): Dp = (value * scale).dp
  fun t(value: Float): TextUnit = with(density) { d(value).toSp() }
}

private val Ink = Color(0xFF2E1D12)

/**
 * 아카이브 한 쪽 — 테마마다 모양이 달라요 (iOS `ArchiveThemePages.swift`)
 * - 책: 한 쪽에 사진 1장 + 손글씨 캡션, 줄 노트 · 사진 모서리 · 책갈피
 * - 앨범: 2 × 2 칸, 비닐 포켓 · 바인더 링 · 날짜 탭
 * - 폴라로이드: 자유 배치, 고른 틀 · 집게
 * - 스크랩북: 자유 배치, 테이프 · 찢은 종이 캡션
 * 붙인 스티커는 테마와 상관없이 사진 위에 그려요.
 */
@Composable
fun ArchivePageView(
  page: ArchivePage,
  pageCount: Int,
  theme: ArchiveTheme,
  designKey: String,
  startDate: LocalDate?,
  onOpen: (ArchiveItem) -> Unit,
  modifier: Modifier = Modifier,
  /** 빈 쪽 안내 둘째 줄 ('꾸미기'가 없는 미리보기에선 다르게) */
  emptyHint: String = "'꾸미기'에서 첫 사진을 담아 보세요",
  /** 꾸미기에서 고른 사진 (책 · 앨범) — 빨간 점선 */
  selectedId: Long? = null,
  /** 꾸미기의 자유 배치 — 배경만 그리고 사진 · 스티커는 꾸미기 화면이 직접 그려요 */
  backgroundOnly: Boolean = false,
  /** 꾸미기에선 스티커를 위 층에서 따로 그리고 만져요 */
  showsStickers: Boolean = true,
) {
  val density = LocalDensity.current
  BoxWithConstraints(
    modifier
      .aspectRatio(ArchivePaging.PAGE_ASPECT)
      .semantics { contentDescription = "${page.index + 1}쪽, 전체 ${pageCount}쪽" },
  ) {
    val s = PageScale(maxWidth.value / ArchivePaging.DESIGN_WIDTH, density)
    val width = maxWidth
    val height = maxHeight
    when (theme) {
      ArchiveTheme.BOOK -> BookPage(page, s, emptyHint, selectedId, onOpen)
      ArchiveTheme.ALBUM -> AlbumPage(page, ArchiveCover.of(designKey), startDate, s, emptyHint, selectedId, onOpen)
      ArchiveTheme.POLAROID ->
        PolaroidPage(if (backgroundOnly) page.copy(items = emptyList()) else page, PolaroidFrame.of(designKey), width, height, s, emptyHint.takeUnless { backgroundOnly }, onOpen)
      ArchiveTheme.SCRAPBOOK ->
        ScrapbookPage(if (backgroundOnly) page.copy(items = emptyList()) else page, ScrapTape.of(designKey), width, height, s, emptyHint.takeUnless { backgroundOnly }, onOpen)
    }
    if (showsStickers && !backgroundOnly) StickerLayer(page.decorations, width, height)
  }
}

private fun Modifier.openable(item: ArchiveItem, onOpen: (ArchiveItem) -> Unit) =
  clickable(role = Role.Image, onClickLabel = "크게 보기") { onOpen(item) }
    .semantics { contentDescription = item.spokenLabel }

/** 꾸미기에서 고른 사진 자리(화면 기준 px, 점선 바깥까지) — 쪽 위에 작은 도구 줄을 붙일 때 써요 */
internal val LocalSelectedBounds = compositionLocalOf<MutableState<Rect?>?> { null }

/** 꾸미기에서 고른 사진 표시 — 빨간 점선 */
internal fun Modifier.selectionOutline(selected: Boolean, inset: Dp = 6.dp): Modifier =
  if (!selected) this else composed {
    val holder = LocalSelectedBounds.current
    val pad = with(LocalDensity.current) { inset.toPx() }
    if (holder == null) Modifier else Modifier.onGloballyPositioned { coordinates ->
      val r = coordinates.boundsInRoot()
      holder.value = Rect(r.left - pad, r.top - pad, r.right + pad, r.bottom + pad)
    }
  }.drawWithContent {
    drawContent()
    val pad = inset.toPx()
    drawRect(
      SelectionRed,
      topLeft = androidx.compose.ui.geometry.Offset(-pad, -pad),
      size = androidx.compose.ui.geometry.Size(size.width + pad * 2, size.height + pad * 2),
      style = androidx.compose.ui.graphics.drawscope.Stroke(
        width = 3.dp.toPx(),
        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 4.dp.toPx())),
      ),
    )
  }

internal val SelectionRed = Color(0xFFC2554B)

/** 아래로 어긋난 그림자 판 (디자인의 두꺼운 바닥) */
private fun Modifier.dropPlate(color: Color, shape: androidx.compose.ui.graphics.Shape, depth: Dp = 5.dp) =
  drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    translate(top = depth.toPx()) { drawOutline(outline, color = color) }
  }

// 책

@Composable
private fun BookPage(page: ArchivePage, s: PageScale, emptyHint: String, selectedId: Long?, onOpen: (ArchiveItem) -> Unit) {
  val item = page.items.firstOrNull()
  val shape = RoundedCornerShape(topStart = s.d(4f), bottomStart = s.d(4f), topEnd = s.d(10f), bottomEnd = s.d(10f))
  Box(Modifier.fillMaxSize()) {
    // 쪽 옆면 (종이 겹)
    Row(
      Modifier
        .align(Alignment.CenterEnd)
        .fillMaxHeight()
        .padding(vertical = s.d(6f))
        .width(s.d(10f))
        .background(Color(0xFFFFFBF2), RoundedCornerShape(topEnd = s.d(8f), bottomEnd = s.d(8f)))
        .border(2.dp, Ink, RoundedCornerShape(topEnd = s.d(8f), bottomEnd = s.d(8f))),
      horizontalArrangement = Arrangement.spacedBy(s.d(1f), Alignment.CenterHorizontally),
    ) { repeat(3) { Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFFD7C6AF))) } }

    // 종이
    Box(
      Modifier
        .fillMaxSize()
        .padding(end = s.d(8f))
        .dropPlate(Color(0xFF4A2F1E), shape)
        .clip(shape)
        .drawBehind { drawLinedPaper(s) },
    ) {
      Column(
        Modifier.fillMaxSize().padding(start = s.d(40f), top = s.d(16f), end = s.d(20f), bottom = s.d(14f)),
        verticalArrangement = Arrangement.spacedBy(s.d(10f)),
      ) {
        ArchiveText.bookDate(item?.media?.takenAt)?.let {
          Text(it, style = EGFont.handwriting(s.t(24f), bold = true), color = Color(0xFF5A3E2B))
        }
        if (item != null) {
          Box(
            Modifier
              .padding(top = s.d(4f))
              .fillMaxWidth()
              .height(bookPhotoHeight(item, s))
              .selectionOutline(item.itemId == selectedId)
              .openable(item, onOpen),
          ) {
            ArchiveMediaThumb(item.media, Modifier.fillMaxSize().border(2.dp, Ink))
            PhotoCorners(s.d(14f))
            if (item.isCover) CoverBadge(s, Modifier.align(Alignment.TopEnd).padding(s.d(8f)))
          }
          item.caption?.let {
            Text(
              it,
              style = EGFont.handwriting(s.t(20f)).copy(lineHeight = s.t(26f)),
              color = Color(0xFF3B2A1E),
              modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
            )
          }
        } else {
          EmptyPageText(s, dark = false, hint = emptyHint)
        }
        Spacer(Modifier.weight(1f))
        Text(
          "— ${page.index + 1} —",
          style = EGFont.handwriting(s.t(17f)),
          color = Color(0xFF8C7360),
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
        )
      }
      // 책갈피
      Box(
        Modifier
          .align(Alignment.TopEnd)
          .offset(x = -s.d(44f), y = -s.d(6f))
          .size(s.d(16f), s.d(74f))
          .background(Color(0xFFC2554B), BookmarkShape),
      )
      DogEar(s, Modifier.align(Alignment.BottomEnd))
    }
    Box(Modifier.fillMaxSize().padding(end = s.d(8f)).border(3.dp, Ink, shape))
  }
}

/** 사진 비율을 살리되 쪽을 넘지 않게 */
private fun bookPhotoHeight(item: ArchiveItem, s: PageScale): Dp {
  val width = (ArchivePaging.DESIGN_WIDTH - 8 - 60) * s.scale
  val ratio = item.media.aspectRatio ?: return s.d(176f)
  return (width / ratio.toFloat()).coerceIn(150 * s.scale, 230 * s.scale).dp
}

/** 줄 노트 + 왼쪽 묶음 여백 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLinedPaper(s: PageScale) {
  drawRect(Color(0xFFFFFBF2))
  val gap = s.d(28f).toPx()
  var y = s.d(6f).toPx() + gap - 1
  while (y < size.height) {
    drawRect(Color(0xFFEEE3CF), Offset(0f, y), Size(size.width, 1.dp.toPx()))
    y += gap
  }
  drawRect(Color(0xFFEFE3CF), Offset.Zero, Size(s.d(20f).toPx(), size.height))
  drawRect(Color(0xFFD7C6AF), Offset(s.d(20f).toPx(), 0f), Size(s.d(2f).toPx(), size.height))
}

/** 사진 네 귀퉁이 — prop_corner(오른쪽 위 기준)를 돌려서 */
@Composable
private fun PhotoCorners(size: Dp) {
  Box(Modifier.fillMaxSize()) {
    listOf(
      Triple(Alignment.TopEnd, 0f, IntOffset(1, -1)),
      Triple(Alignment.BottomEnd, 90f, IntOffset(1, 1)),
      Triple(Alignment.BottomStart, 180f, IntOffset(-1, 1)),
      Triple(Alignment.TopStart, 270f, IntOffset(-1, -1)),
    ).forEach { (alignment, degrees, dir) ->
      PixelArt(
        ArchiveProp.corner,
        Modifier
          .align(alignment)
          .offset(x = (4 * dir.x).dp, y = (4 * dir.y).dp)
          .size(size)
          .rotate(degrees),
      )
    }
  }
}

/** 책갈피 끈 (아래가 V자로 파임) */
private val BookmarkShape = GenericShape { size, _ ->
  moveTo(0f, 0f)
  lineTo(size.width, 0f)
  lineTo(size.width, size.height)
  lineTo(size.width / 2, size.height * 0.82f)
  lineTo(0f, size.height)
  close()
}

/** 오른쪽 아래 접힌 귀 */
@Composable
private fun DogEar(s: PageScale, modifier: Modifier) {
  Box(
    modifier.size(s.d(34f)).drawBehind {
      val path = Path().apply {
        moveTo(size.width, 0f)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
      }
      drawPath(path, Color(0xFFE5D6BF))
      drawLine(Color(0xFFD7C6AF), Offset(0f, size.height), Offset(size.width, 0f), 2.dp.toPx())
    },
  )
}

// 앨범

@Composable
private fun AlbumPage(
  page: ArchivePage,
  cover: ArchiveCover,
  startDate: LocalDate?,
  s: PageScale,
  emptyHint: String,
  selectedId: Long?,
  onOpen: (ArchiveItem) -> Unit,
) {
  val shape = RoundedCornerShape(topStart = s.d(4f), bottomStart = s.d(4f), topEnd = s.d(12f), bottomEnd = s.d(12f))
  val captionInk = if (cover.hasDarkPage) Color(0xFFE8DCC8) else Color(0xFF6B5240)
  Box(
    Modifier
      .fillMaxSize()
      .dropPlate(Color(0xFF6B4429), shape)
      .clip(shape)
      .background(cover.pageColor)
      .archiveTiled(cover.paper),
  ) {
    Column(
      Modifier.fillMaxSize().padding(start = s.d(34f), top = s.d(12f), end = s.d(14f), bottom = s.d(12f)),
      verticalArrangement = Arrangement.spacedBy(s.d(10f)),
    ) {
      Text(
        ArchiveText.albumTab(page, startDate),
        style = EGFont.body(s.t(12f), FontWeight.Bold),
        color = Color(0xFFFFF1DC),
        modifier = Modifier
          .offset(y = -s.d(12f))
          .background(cover.headerColor, RoundedCornerShape(bottomStart = s.d(8f), bottomEnd = s.d(8f)))
          .padding(horizontal = s.d(10f), vertical = s.d(3f)),
      )
      if (page.items.isEmpty()) {
        EmptyPageText(s, dark = cover.hasDarkPage, hint = emptyHint)
      } else {
        page.items.chunked(2).forEach { row ->
          Row(horizontalArrangement = Arrangement.spacedBy(s.d(10f))) {
            row.forEach { item -> AlbumPocket(item, s, captionInk, item.itemId == selectedId, onOpen, Modifier.weight(1f)) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
          }
        }
      }
    }
    BinderRings(s, Modifier.align(Alignment.CenterStart))
  }
  Box(Modifier.fillMaxSize().border(3.dp, Ink, shape))
}

private val VinylShine = Brush.linearGradient(
  0f to Color.White.copy(alpha = 0.38f), 0.16f to Color.White.copy(alpha = 0.38f),
  0.16f to Color.Transparent, 0.58f to Color.Transparent,
  0.58f to Color.White.copy(alpha = 0.2f), 0.64f to Color.White.copy(alpha = 0.2f),
  0.64f to Color.Transparent,
)

/** 비닐 포켓 한 칸 + 아래 캡션 */
@Composable
private fun AlbumPocket(item: ArchiveItem, s: PageScale, captionInk: Color, selected: Boolean, onOpen: (ArchiveItem) -> Unit, modifier: Modifier) {
  Column(modifier.openable(item, onOpen), verticalArrangement = Arrangement.spacedBy(s.d(5f))) {
    Box(Modifier.selectionOutline(selected, 3.dp)) {
      Box(
        Modifier
          .fillMaxWidth()
          .background(Color.White.copy(alpha = 0.28f), RoundedCornerShape(s.d(6f)))
          .border(1.dp, Ink.copy(alpha = 0.18f), RoundedCornerShape(s.d(6f)))
          .padding(s.d(5f)),
      ) {
        Box(Modifier.fillMaxWidth().height(s.d(128f)).clip(RoundedCornerShape(s.d(4f)))) {
          ArchiveMediaThumb(item.media, Modifier.fillMaxSize())
          Box(Modifier.fillMaxSize().background(VinylShine))
        }
        Box(Modifier.fillMaxWidth().height(s.d(128f)).border(2.dp, Color.White.copy(alpha = 0.75f), RoundedCornerShape(s.d(4f))))
      }
      if (item.isCover) CoverBadge(s, Modifier.align(Alignment.TopEnd).offset(x = s.d(6f), y = -s.d(8f)))
    }
    Text(
      item.caption ?: " ",
      style = EGFont.body(s.t(11f), FontWeight.Bold),
      color = captionInk,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.clearAndSetSemantics {},
    )
  }
}

/** 왼쪽 바인더 링 4개 */
@Composable
private fun BinderRings(s: PageScale, modifier: Modifier) {
  Column(
    modifier.fillMaxHeight().padding(vertical = s.d(30f)).padding(start = s.d(9f)).clearAndSetSemantics {},
    verticalArrangement = Arrangement.SpaceEvenly,
  ) {
    repeat(4) {
      Box(contentAlignment = Alignment.CenterStart) {
        Box(
          Modifier
            .offset(x = -s.d(15f))
            .size(s.d(30f), s.d(14f))
            .border(s.d(3f), Color(0xFFD8D2C6), CircleShape),
        )
        Box(Modifier.size(s.d(12f)).background(Color(0xFF6B4429), CircleShape))
      }
    }
  }
}

// 폴라로이드

@Composable
private fun PolaroidPage(
  page: ArchivePage,
  frame: PolaroidFrame,
  width: Dp,
  height: Dp,
  s: PageScale,
  emptyHint: String?,
  onOpen: (ArchiveItem) -> Unit,
) {
  val shape = RoundedCornerShape(s.d(14f))
  Box(
    Modifier
      .fillMaxSize()
      .dropPlate(Color(0xFFCDBFA9), shape)
      .clip(shape)
      .background(Color(0xFFF5F1EA))
      .archiveTiled(ArchiveBackdrop.WALL.image),
  ) {
    if (page.items.isEmpty() && emptyHint != null) EmptyPageText(s, dark = false, hint = emptyHint, modifier = Modifier.padding(s.d(24f)))
    page.items.forEachIndexed { index, item ->
      val layout = ArchiveSlots.placed(item, index, ArchiveTheme.POLAROID)
      PolaroidCard(
        item,
        frame,
        width * layout.width.toFloat(),
        s,
        Modifier
          .offset(width * layout.x.toFloat(), height * layout.y.toFloat())
          .graphicsLayer { rotationZ = layout.rotation.toFloat() }
          .openable(item, onOpen),
      )
    }
  }
  Box(Modifier.fillMaxSize().border(3.dp, Color(0xFFD9CFBF), shape))
}

/** 고른 틀 그림 안에 사진, 아래 여백에 캡션, 위에 집게 */
@Composable
internal fun PolaroidCard(item: ArchiveItem, frame: PolaroidFrame, width: Dp, s: PageScale, modifier: Modifier) {
  val height = width / PolaroidFrame.ASPECT
  Box(modifier.size(width, height)) {
    ArchiveMediaThumb(
      item.media,
      Modifier
        .offset(width * PolaroidFrame.HOLE_X, height * PolaroidFrame.HOLE_Y)
        .size(width * PolaroidFrame.HOLE_W, height * PolaroidFrame.HOLE_H),
    )
    PixelArt(frame.image, Modifier.fillMaxSize(), ContentScale.FillBounds)
    val bottom = PolaroidFrame.HOLE_Y + PolaroidFrame.HOLE_H
    Box(
      Modifier
        .offset(x = s.d(5f), y = height * bottom)
        .size(width - s.d(10f), height * (1 - bottom)),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        item.caption.orEmpty(),
        style = EGFont.display(s.t(13f)),
        color = Color(0xFF4A3426),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clearAndSetSemantics {},
      )
    }
    PixelArt(ArchiveProp.clip, Modifier.align(Alignment.TopCenter).offset(y = -s.d(12f)).size(s.d(12f), s.d(24f)))
    if (item.isCover) CoverBadge(s, Modifier.align(Alignment.TopEnd).offset(x = s.d(8f), y = -s.d(8f)))
  }
}

// 스크랩북

@Composable
private fun ScrapbookPage(
  page: ArchivePage,
  tape: ScrapTape,
  width: Dp,
  height: Dp,
  s: PageScale,
  emptyHint: String?,
  onOpen: (ArchiveItem) -> Unit,
) {
  val shape = RoundedCornerShape(s.d(10f))
  Box(
    Modifier
      .fillMaxSize()
      .dropPlate(Color(0xFF4A2F1E), shape)
      .clip(shape)
      .background(Color(0xFFCFA270))
      .archiveTiled(ArchiveBackdrop.CORK.image),
  ) {
    if (page.items.isEmpty() && emptyHint != null) EmptyPageText(s, dark = false, hint = emptyHint, modifier = Modifier.padding(s.d(24f)))
    page.items.forEachIndexed { index, item ->
      val layout = ArchiveSlots.placed(item, index, ArchiveTheme.SCRAPBOOK)
      ScrapCard(
        item,
        tape,
        width * layout.width.toFloat(),
        height * layout.height.toFloat(),
        s,
        Modifier
          .offset(width * layout.x.toFloat(), height * layout.y.toFloat())
          .graphicsLayer { rotationZ = layout.rotation.toFloat() }
          .openable(item, onOpen),
      )
    }
  }
  Box(Modifier.fillMaxSize().border(3.dp, Color(0xFF4A2F1E), shape))
}

/** 흰 테두리 사진 + 테이프 + 찢은 종이 캡션 */
@Composable
internal fun ScrapCard(item: ArchiveItem, tape: ScrapTape, width: Dp, photoHeight: Dp, s: PageScale, modifier: Modifier) {
  Column(modifier.width(width)) {
    Box {
      Box(
        Modifier
          .dropPlate(Ink.copy(alpha = 0.3f), RoundedCornerShape(0.dp), 3.dp)
          .background(Color(0xFFFFFDF8))
          .padding(s.d(4f)),
      ) {
        ArchiveMediaThumb(item.media, Modifier.size(width - s.d(8f), maxOf(photoHeight - s.d(8f), 20.dp)))
      }
      PixelArt(
        tape.image,
        Modifier
          .align(Alignment.TopCenter)
          .offset(y = -s.d(10f))
          .size(s.d(52f), s.d(16f))
          .rotate(-4f)
          .graphicsLayer { alpha = 0.95f },
        ContentScale.Crop,
      )
      if (item.isCover) CoverBadge(s, Modifier.align(Alignment.TopEnd).offset(x = s.d(8f), y = -s.d(8f)))
    }
    item.caption?.let {
      Text(
        it,
        style = EGFont.display(s.t(13f)),
        color = Color(0xFF4A3426),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
          .padding(start = s.d(10f))
          .offset(y = -s.d(6f))
          .widthIn(max = width - s.d(10f))
          .rotate(-2f)
          .dropPlate(Ink.copy(alpha = 0.2f), TornPaperShape, 2.dp)
          .background(Color(0xFFFFFDF8), TornPaperShape)
          .padding(start = s.d(10f), top = s.d(5f), end = s.d(10f), bottom = s.d(6f))
          .clearAndSetSemantics {},
      )
    }
  }
}

/** 윗변이 들쭉날쭉한 종이 조각 */
private val TornPaperShape = GenericShape { size, _ ->
  val teeth = listOf(0f to 0.08f, 0.06f to 0f, 0.14f to 0.06f, 0.24f to 0f, 0.36f to 0.05f, 0.5f to 0f, 0.62f to 0.06f, 0.76f to 0f, 0.88f to 0.05f, 1f to 0f)
  teeth.forEachIndexed { index, (x, y) ->
    if (index == 0) moveTo(size.width * x, size.height * y) else lineTo(size.width * x, size.height * y)
  }
  lineTo(size.width, size.height)
  lineTo(0f, size.height)
  close()
}

// 공통

/** 대표 사진 표시 */
@Composable
private fun CoverBadge(s: PageScale, modifier: Modifier = Modifier) {
  Text(
    "대표",
    style = EGFont.body(s.t(10f), FontWeight.Bold),
    color = Color(0xFF3B2A1E),
    modifier = modifier
      .background(Color(0xFFF9D58C), CircleShape)
      .border(2.dp, Color(0xFF5A3E2B), CircleShape)
      .padding(horizontal = s.d(6f), vertical = s.d(1f))
      .semantics { contentDescription = "대표 사진" },
  )
}

/** 빈 쪽 안내 */
@Composable
private fun EmptyPageText(s: PageScale, dark: Boolean, hint: String, modifier: Modifier = Modifier) {
  val color = if (dark) Color(0xFFE8DCC8) else Color(0xFF8C7360)
  Column(
    modifier.fillMaxWidth().heightIn(min = s.d(200f)),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(s.d(6f), Alignment.CenterVertically),
  ) {
    Text("아직 사진이 없어요", style = EGFont.display(s.t(18f)), color = color, textAlign = TextAlign.Center)
    Text(hint, style = EGFont.body(s.t(12f)), color = color, textAlign = TextAlign.Center)
  }
}

/** 붙인 스티커 — 항상 사진 위, zOrder 순서 */
@Composable
private fun StickerLayer(decorations: List<ArchiveDecoration>, width: Dp, height: Dp) {
  Box(Modifier.fillMaxSize().clearAndSetSemantics {}) {
    decorations.forEach { decoration ->
      val sticker = decoration.sticker ?: return@forEach
      val layout = decoration.layout
      PixelArt(
        sticker.image,
        Modifier
          .offset(width * layout.x.toFloat(), height * layout.y.toFloat())
          .size(width * layout.width.toFloat(), height * layout.height.toFloat())
          .graphicsLayer { rotationZ = layout.rotation.toFloat() },
        ContentScale.FillBounds,
      )
    }
  }
}
