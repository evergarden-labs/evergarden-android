package com.ysj.evergarden.archive

import com.ysj.evergarden.network.ApiDateCoding
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 한 쪽에 놓인 것 (iOS `ArchivePaging.swift`)
 * 디자인은 네 테마 모두 쪽을 넘기는 방식이에요. 쪽 번호는 서버 배치의 layout.page(ADR-076, 0부터)
 */
data class ArchivePage(val index: Int, val items: List<ArchiveItem>, val decorations: List<ArchiveDecoration>)

object ArchivePaging {
  /** 쪽 가로 ÷ 세로 (디자인 362 × 440) */
  const val PAGE_ASPECT = 362f / 440f
  /** 디자인 기준 쪽 폭 — 글자 · 테두리를 이 폭에 맞춰 키우고 줄여요 */
  const val DESIGN_WIDTH = 362f

  /** 한 쪽에 넣는 장수 */
  fun perPage(theme: ArchiveTheme) = when (theme) {
    ArchiveTheme.BOOK -> 1
    ArchiveTheme.ALBUM -> 4
    ArchiveTheme.POLAROID -> 5
    ArchiveTheme.SCRAPBOOK -> 4
  }

  /**
   * 항목 · 스티커를 쪽으로 나눠요. 사진이 없어도 빈 쪽 하나는 있어요.
   * 서버 기본 배치(layout 없이 담긴 것)는 테마 상관없이 한 쪽에 3장이라, 아직 자리를 안 정한 것으로 보고
   * 1쪽부터 테마 장수대로 다시 나눠 그려요 (자리를 정한 사진이 있는 쪽은 건너뜀)
   */
  fun pages(theme: ArchiveTheme, items: List<ArchiveItem>, decorations: List<ArchiveDecoration>): List<ArchivePage> {
    val sorted = items.sortedBy { it.sortOrder }
    val placed = sorted.filterNot { ArchiveSlots.isServerDefault(it.layout) }
    val unplaced = sorted.filter { ArchiveSlots.isServerDefault(it.layout) }

    val itemPage = placed.map { maxOf(0, it.layout.page ?: 0) to it }.toMutableList()
    val taken = itemPage.map { it.first }.toSet()
    val per = perPage(theme)
    var page = 0
    var filled = 0
    for (item in unplaced) {
      while (page in taken) { page += 1; filled = 0 }
      itemPage += page to item
      filled += 1
      if (filled == per) { page += 1; filled = 0 }
    }
    val decorationPage = decorations.map { maxOf(0, it.layout.page ?: 0) to it }
    val lastPage = maxOf(itemPage.maxOfOrNull { it.first } ?: 0, decorationPage.maxOfOrNull { it.first } ?: 0)
    return (0..lastPage).map { index ->
      ArchivePage(
        index,
        itemPage.filter { it.first == index }.map { it.second }.sortedBy { it.sortOrder },
        decorationPage.filter { it.first == index }.map { it.second }.sortedBy { it.zOrder },
      )
    }
  }

  /** 몇 번째 쪽에 이 항목이 있는지 */
  fun pageIndex(itemId: Long, pages: List<ArchivePage>) = pages.firstOrNull { p -> p.items.any { it.itemId == itemId } }?.index
}

/**
 * 테마 디자인의 사진 자리 (자유 배치 — 폴라로이드 · 스크랩북).
 * 서버 기본 배치는 겹쳐 쌓기만 해서 그대로 그리지 않고 쪽 안 순번에 맞는 자리에 놓아요.
 */
object ArchiveSlots {
  /** 서버 기본 배치인지 — x 0.1 · 폭 0.8 · 높이 0.3 · 회전 0 (y · page는 순번에 따라 달라요) */
  fun isServerDefault(layout: ArchiveLayout) =
    abs(layout.x - 0.1) < 0.0001 && abs(layout.width - 0.8) < 0.0001 && abs(layout.height - 0.3) < 0.0001 && layout.rotation == 0.0

  /** 그릴 자리 — 서버 기본값이면 쪽 안 순번에 맞는 디자인 자리 */
  fun placed(item: ArchiveItem, indexInPage: Int, theme: ArchiveTheme): ArchiveLayout =
    if (isServerDefault(item.layout)) slot(theme, indexInPage) else item.layout

  /** 읽는 순서대로 테마 장수 · 디자인 자리에 다시 채워요 (책 · 앨범 순서 바꾸기, 자동 배치, 테마 바꾸기) */
  fun repacked(list: List<ArchiveItem>, theme: ArchiveTheme): List<ArchiveItem> {
    val per = ArchivePaging.perPage(theme)
    return list.mapIndexed { index, item ->
      item.copy(
        layout = slot(theme, index % per).copy(page = minOf(index / per, ArchiveLayoutLimit.MAX_PAGE)),
        sortOrder = index + 1,
      )
    }
  }

  /** 새로 담을 [count]장의 쪽 · 자리 — 사진이 있는 마지막 쪽의 빈자리부터 이어서 */
  fun newLayouts(count: Int, theme: ArchiveTheme, pages: List<ArchivePage>): List<ArchiveLayout> {
    val per = ArchivePaging.perPage(theme)
    val lastWithItems = pages.lastOrNull { it.items.isNotEmpty() }
    var page = lastWithItems?.index ?: 0
    var used = lastWithItems?.items?.size ?: 0
    if (used >= per) { page += 1; used = 0 }
    return (0 until count).map { offset ->
      val position = used + offset
      slot(theme, position % per).copy(page = minOf(page + position / per, ArchiveLayoutLimit.MAX_PAGE))
    }
  }

  /** 테마의 n번째 자리 (쪽 번호 없음) */
  fun slot(theme: ArchiveTheme, index: Int): ArchiveLayout {
    val slots = when (theme) {
      ArchiveTheme.BOOK -> book
      ArchiveTheme.ALBUM -> album
      ArchiveTheme.POLAROID -> polaroid
      ArchiveTheme.SCRAPBOOK -> scrapbook
    }
    return slots[index % slots.size]
  }

  private fun slot(x: Float, y: Float, width: Float, height: Float? = null, rotation: Double, framed: Boolean = false): ArchiveLayout {
    val w = ArchivePaging.DESIGN_WIDTH
    val h = w / ArchivePaging.PAGE_ASPECT
    val box = height ?: if (framed) width / PolaroidFrame.ASPECT else width
    return ArchiveLayout((x / w).toDouble(), (y / h).toDouble(), (width / w).toDouble(), (box / h).toDouble(), rotation)
  }

  /** 책 1자리 — 쪽 위쪽 사진 */
  private val book = listOf(slot(40f, 56f, 294f, 220f, 0.0))

  /** 앨범 4자리 — 2 × 2 포켓 */
  private val album = listOf(
    slot(34f, 30f, 152f, 160f, 0.0), slot(196f, 30f, 152f, 160f, 0.0),
    slot(34f, 200f, 152f, 160f, 0.0), slot(196f, 200f, 152f, 160f, 0.0),
  )

  /** 폴라로이드 5자리. 높이는 틀 비율(102:120)로 그려서 참고값 */
  private val polaroid = listOf(
    slot(14f, 30f, 108f, rotation = -5.0, framed = true),
    slot(127f, 40f, 108f, rotation = 2.0, framed = true),
    slot(240f, 28f, 108f, rotation = 6.0, framed = true),
    slot(44f, 238f, 118f, rotation = 4.0, framed = true),
    slot(196f, 240f, 118f, rotation = -4.0, framed = true),
  )

  /** 스크랩북 4자리. 높이 = 테두리 포함 사진 높이 */
  private val scrapbook = listOf(
    slot(18f, 22f, 170f, 128f, -4.0),
    slot(204f, 40f, 140f, 116f, 5.0),
    slot(30f, 226f, 138f, 104f, 3.0),
    slot(194f, 238f, 152f, 106f, -3.0),
  )
}

/** 아카이브 표시 문구 */
object ArchiveText {
  /** "2026.12.19 – 12.20" · 하루면 "2026.10.11" · 해를 넘기면 끝도 연도까지. 촬영 정보가 없으면 null */
  fun period(start: LocalDate?, end: LocalDate?): String? {
    start ?: return null
    val head = "%04d.%02d.%02d".format(start.year, start.monthValue, start.dayOfMonth)
    if (end == null || end == start) return head
    if (end.year != start.year) return "$head – %04d.%02d.%02d".format(end.year, end.monthValue, end.dayOfMonth)
    return "$head – %02d.%02d".format(end.monthValue, end.dayOfMonth)
  }

  /** "2026.12.19 – 12.20 · 사진 촬영일 기준 · 사진 14 · 영상 2" */
  fun subtitle(start: LocalDate?, end: LocalDate?, items: List<ArchiveItem>): String {
    val photos = items.count { !it.isVideo }
    val videos = items.size - photos
    val parts = mutableListOf<String>()
    period(start, end)?.let { parts += listOf(it, "사진 촬영일 기준") }
    parts += "사진 $photos"
    if (videos > 0) parts += "영상 $videos"
    return parts.joinToString(" · ")
  }

  private val bookDateFormat = DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREAN)

  /** 책 쪽 머리 — "12월 19일 토요일" */
  fun bookDate(time: Instant?): String? = time?.let { ApiDateCoding.dateOf(it).format(bookDateFormat) }

  /** 앨범 쪽 머리 — "1일차 · 01.10". 촬영일이 없으면 "3쪽" */
  fun albumTab(page: ArchivePage, start: LocalDate?): String {
    val taken = page.items.mapNotNull { it.media.takenAt }.minOrNull()
    if (taken == null || start == null) return "${page.index + 1}쪽"
    val day = ApiDateCoding.dateOf(taken)
    val days = ChronoUnit.DAYS.between(start, day).toInt()
    return "%d일차 · %02d.%02d".format(maxOf(0, days) + 1, day.monthValue, day.dayOfMonth)
  }

  /** 영상 길이 "0:42" */
  fun duration(ms: Int?): String? {
    if (ms == null || ms <= 0) return null
    val seconds = (ms / 1000.0).roundToInt()
    return "%d:%02d".format(seconds / 60, seconds % 60)
  }

  /** 화면 읽기용 — "부산 바다 산책, 2026.12.19 – 12.20, 사진 12장, 공동 편집 중" */
  fun shelfLabel(archive: ArchiveSummary): String {
    val parts = mutableListOf(archive.title)
    period(archive.startDate, archive.endDate)?.let { parts += it }
    parts += "사진 ${archive.itemCount}장"
    when (archive.collaborationStatus) {
      CollaborationStatus.OPEN -> parts += "공동 편집 중"
      CollaborationStatus.CLOSED -> parts += "공동 편집 종료, 보기만 가능"
      CollaborationStatus.NONE -> Unit
    }
    if (archive.myRole == CollaboratorRole.EDITOR) parts += "초대받은 아카이브"
    return parts.joinToString(", ")
  }

  /** 같은 아카이브는 늘 같은 값 (책 높이 · 카드 기울기) */
  fun <T> wobble(archive: ArchiveSummary, values: List<T>): T = values[(abs(archive.archiveId) % values.size).toInt()]
}

/**
 * 검색창 한 칸을 이름 검색 또는 기간 검색으로 (iOS `ArchiveSearchQuery`)
 * "2026", "2026.12", "2026-7", "2026년 12월"처럼 연·월이면 기간과 이름 둘 다로 찾아 합쳐요
 */
data class ArchiveSearchQuery(
  /** 이름 검색어 — 항상 있어요 */
  val keyword: String,
  val from: LocalDate? = null,
  val to: LocalDate? = null,
  /** 화면 안내용 — "2026년 12월" */
  val periodLabel: String? = null,
) {
  val isPeriod get() = from != null

  companion object {
    private val pattern = Regex("""^(\d{4})\s*(?:년)?\s*(?:[.\-/]?\s*(\d{1,2})\s*(?:월)?)?\.?$""")

    /** 빈 글자면 null (검색 끔) */
    fun of(text: String): ArchiveSearchQuery? {
      val trimmed = text.trim()
      if (trimmed.isEmpty()) return null
      val keyword = trimmed.take(60)
      val match = pattern.matchEntire(trimmed) ?: return ArchiveSearchQuery(keyword)
      val year = match.groupValues[1].toInt()
      if (year !in 1900..2100) return ArchiveSearchQuery(keyword)
      val monthText = match.groupValues[2]
      if (monthText.isEmpty()) {
        return ArchiveSearchQuery(keyword, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), "${year}년")
      }
      val month = monthText.toInt()
      if (month !in 1..12) return ArchiveSearchQuery(keyword)
      val ym = YearMonth.of(year, month)
      return ArchiveSearchQuery(keyword, ym.atDay(1), ym.atEndOfMonth(), "${year}년 ${month}월")
    }
  }
}
