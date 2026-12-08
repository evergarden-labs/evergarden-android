package com.ysj.evergarden.archive

import com.ysj.evergarden.network.ApiJson
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveModelsTest {
  private fun media(id: Long, type: MediaType = MediaType.IMAGE) = Media(id, type, "https://a/$id.jpg")

  /** 서버 기본 배치 (x 0.1 · 폭 0.8 · 높이 0.3 · 회전 0) */
  private fun unplaced(id: Long, order: Int, type: MediaType = MediaType.IMAGE) =
    ArchiveItem(id, media(id, type), order, ArchiveLayout(0.1, 0.05 + 0.3 * (order % 3), 0.8, 0.3, 0.0, order / 3))

  private fun placed(id: Long, order: Int, page: Int) =
    ArchiveItem(id, media(id), order, ArchiveLayout(0.2, 0.2, 0.4, 0.4, 5.0, page))

  @Test
  fun `상세 디코딩 — 빈 캡션 · 썸네일은 null, 모르는 키는 무시`() {
    val json = """
      {"archiveId":5,"title":"제주","theme":"POLAROID","designKey":"polaroid_mint","coverImageUrl":"",
       "startDate":"2026-12-19","endDate":"2026-12-20","itemCount":1,"collaborationStatus":"CLOSED","myRole":"EDITOR",
       "linkedTripId":null,"createdAt":"2026-12-01T10:00:00",
       "items":[{"itemId":1,"media":{"mediaId":9,"type":"VIDEO","url":"https://a/v.mp4","thumbnailUrl":"","durationMs":42000},
                 "sortOrder":0,"layout":{"x":0.1,"y":0.05,"width":0.8,"height":0.3,"rotation":0,"page":0},"caption":"","isCover":true}],
       "collaborators":[],"decorations":[{"decorationId":3,"stickerKey":"st_unknown","layout":{"x":0.5,"y":0.5,"width":0.1,"height":0.1},"zOrder":1}]}
    """.trimIndent()
    val detail = ApiJson.decodeFromString<ArchiveDetail>(json)
    assertNull(detail.coverImageUrl)
    assertEquals(LocalDate.of(2026, 12, 19), detail.startDate)
    assertTrue(detail.isReadOnly)
    assertFalse(detail.summary.isOwner)
    val item = detail.items.single()
    assertNull(item.caption)
    assertNull(item.media.thumbnailUrl)
    assertEquals("https://a/v.mp4", item.media.previewUrl)
    assertEquals("영상", item.spokenLabel)
    assertNull(detail.decorations.single().sticker)
  }

  @Test
  fun `테마를 바꾸면 접두사가 맞는 디자인만 남겨요`() {
    assertEquals("cover_sea", ArchiveTheme.ALBUM.designKey("cover_sea"))
    assertEquals("cover_sea", ArchiveTheme.BOOK.designKey("cover_sea"))
    assertEquals(PolaroidFrame.WHITE.key, ArchiveTheme.POLAROID.designKey("cover_sea"))
    assertEquals(ScrapTape.PINK.key, ArchiveTheme.SCRAPBOOK.designKey(null))
  }

  @Test
  fun `쪽 나누기 — 사진이 없어도 빈 쪽 하나`() {
    val pages = ArchivePaging.pages(ArchiveTheme.ALBUM, emptyList(), emptyList())
    assertEquals(1, pages.size)
    assertTrue(pages[0].items.isEmpty())
  }

  @Test
  fun `쪽 나누기 — 서버 기본 배치는 테마 장수대로 다시 나눠요`() {
    val items = (0 until 7).map { unplaced(it.toLong() + 1, it) }
    val album = ArchivePaging.pages(ArchiveTheme.ALBUM, items, emptyList())
    assertEquals(listOf(4, 3), album.map { it.items.size })
    val book = ArchivePaging.pages(ArchiveTheme.BOOK, items, emptyList())
    assertEquals(7, book.size)
    val polaroid = ArchivePaging.pages(ArchiveTheme.POLAROID, items, emptyList())
    assertEquals(listOf(5, 2), polaroid.map { it.items.size })
  }

  @Test
  fun `쪽 나누기 — 자리를 정한 사진이 있는 쪽은 건너뛰고, 스티커 쪽까지 늘려요`() {
    val items = listOf(placed(100, 0, page = 0)) + (1..5).map { unplaced(it.toLong(), it) }
    val sticker = ArchiveDecoration(1, "st_heart", ArchiveLayout(0.5, 0.5, 0.1, 0.1, 0.0, 3), zOrder = 0)
    val pages = ArchivePaging.pages(ArchiveTheme.SCRAPBOOK, items, listOf(sticker))
    assertEquals(4, pages.size)
    assertEquals(listOf(100L), pages[0].items.map { it.itemId })
    assertEquals(listOf(1L, 2L, 3L, 4L), pages[1].items.map { it.itemId })
    assertEquals(listOf(5L), pages[2].items.map { it.itemId })
    assertEquals(1, pages[3].decorations.size)
    assertEquals(2, ArchivePaging.pageIndex(5, pages))
  }

  @Test
  fun `다시 채우기 — 읽는 순서대로 테마 장수 · 자리, 순서는 1부터`() {
    val items = (1..6).map { placed(it.toLong(), it * 10, page = 3) }
    val album = ArchiveSlots.repacked(items, ArchiveTheme.ALBUM)
    assertEquals((1..6).toList(), album.map { it.sortOrder })
    assertEquals(listOf(0, 0, 0, 0, 1, 1), album.map { it.layout.page })
    assertEquals(ArchiveSlots.slot(ArchiveTheme.ALBUM, 1).copy(page = 0), album[1].layout)
    assertEquals(ArchiveSlots.slot(ArchiveTheme.ALBUM, 0).copy(page = 1), album[4].layout)
    val book = ArchiveSlots.repacked(items, ArchiveTheme.BOOK)
    assertEquals((0..5).toList(), book.map { it.layout.page })
  }

  @Test
  fun `다시 채우기 — 쪽은 99를 넘지 않아요`() {
    val items = (1..102).map { placed(it.toLong(), it, page = 0) }
    assertEquals(99, ArchiveSlots.repacked(items, ArchiveTheme.BOOK).last().layout.page)
  }

  @Test
  fun `새 자리 — 사진이 있는 마지막 쪽 빈자리부터 이어서`() {
    val empty = ArchivePaging.pages(ArchiveTheme.POLAROID, emptyList(), emptyList())
    assertEquals(listOf(0, 0), ArchiveSlots.newLayouts(2, ArchiveTheme.POLAROID, empty).map { it.page })

    val three = ArchivePaging.pages(ArchiveTheme.SCRAPBOOK, (1..3).map { placed(it.toLong(), it, page = 0) }, emptyList())
    val next = ArchiveSlots.newLayouts(3, ArchiveTheme.SCRAPBOOK, three)
    assertEquals(listOf(0, 1, 1), next.map { it.page })
    assertEquals(ArchiveSlots.slot(ArchiveTheme.SCRAPBOOK, 3).copy(page = 0), next[0])
    assertEquals(ArchiveSlots.slot(ArchiveTheme.SCRAPBOOK, 0).copy(page = 1), next[1])

    val full = ArchivePaging.pages(ArchiveTheme.BOOK, listOf(placed(1, 1, page = 0)), emptyList())
    assertEquals(listOf(1, 2), ArchiveSlots.newLayouts(2, ArchiveTheme.BOOK, full).map { it.page })
  }

  @Test
  fun `스티커 처음 자리 — 쪽 가운데, 긴 변 34 · 그림 비율`() {
    val heart = ArchiveStickerSize.initialLayout(ArchiveSticker.HEART, page = 2)
    assertEquals(2, heart.page)
    assertEquals(0.094, heart.width, 0.0001)
    assertEquals(0.5, heart.x + heart.width / 2, 0.001)
    assertEquals(0.5, heart.y + heart.height / 2, 0.001)
    // 하트는 21 × 18 — 화면에선 폭 : 높이 = 21 : 18
    val ratio = (heart.width * ArchivePaging.DESIGN_WIDTH) / (heart.height * ArchivePaging.DESIGN_WIDTH / ArchivePaging.PAGE_ASPECT)
    assertEquals(21.0 / 18, ratio, 0.02)
    val leaf = ArchiveStickerSize.initialLayout(ArchiveSticker.LEAF, page = 0)
    assertEquals(0.094, leaf.width, 0.0001)
  }

  @Test
  fun `항목 고치기 — 보낸 필드만, 캡션 지우기는 빈 문자열`() {
    assertEquals("""{"caption":""}""", ApiJson.encodeToString(ArchiveItemUpdateBody(caption = "")))
    val layout = ArchiveItemUpdateBody(layout = ArchiveLayout(0.1, 0.2, 0.3, 0.4, -5.0, 1))
    assertEquals("""{"layout":{"x":0.1,"y":0.2,"width":0.3,"height":0.4,"rotation":-5.0,"page":1}}""", ApiJson.encodeToString(layout))
    assertEquals("""{"zOrder":4}""", ApiJson.encodeToString(ArchiveDecorationUpdateBody(zOrder = 4)))
    // 회전 0도 빠지지 않아요 (서버는 double)
    assertEquals(
      """{"stickerKey":"st_heart","layout":{"x":0.5,"y":0.5,"width":0.1,"height":0.1,"rotation":0.0,"page":0}}""",
      ApiJson.encodeToString(ArchiveDecorationCreateBody("st_heart", ArchiveLayout(0.5, 0.5, 0.1, 0.1, page = 0))),
    )
  }

  @Test
  fun `기간 · 머리 문구`() {
    val d = { m: Int, day: Int -> LocalDate.of(2026, m, day) }
    assertNull(ArchiveText.period(null, null))
    assertEquals("2026.10.11", ArchiveText.period(d(10, 11), d(10, 11)))
    assertEquals("2026.12.19 – 12.20", ArchiveText.period(d(12, 19), d(12, 20)))
    assertEquals("2026.12.30 – 2027.01.02", ArchiveText.period(d(12, 30), LocalDate.of(2027, 1, 2)))
    val items = listOf(unplaced(1, 0), unplaced(2, 1, MediaType.VIDEO))
    assertEquals("2026.12.19 – 12.20 · 사진 촬영일 기준 · 사진 1 · 영상 1", ArchiveText.subtitle(d(12, 19), d(12, 20), items))
    assertEquals("사진 0", ArchiveText.subtitle(null, null, emptyList()))
    assertEquals("0:42", ArchiveText.duration(42_000))
    assertEquals("1:05", ArchiveText.duration(64_600))
    assertNull(ArchiveText.duration(0))
  }

  @Test
  fun `검색어 — 연 · 월이면 기간도, 아니면 이름만`() {
    assertNull(ArchiveSearchQuery.of("   "))

    val name = ArchiveSearchQuery.of(" 제주 ")!!
    assertEquals("제주", name.keyword)
    assertFalse(name.isPeriod)

    val month = ArchiveSearchQuery.of("2026.12")!!
    assertEquals(LocalDate.of(2026, 12, 1), month.from)
    assertEquals(LocalDate.of(2026, 12, 31), month.to)
    assertEquals("2026년 12월", month.periodLabel)

    val february = ArchiveSearchQuery.of("2028년 2월")!!
    assertEquals(LocalDate.of(2028, 2, 29), february.to)

    val dash = ArchiveSearchQuery.of("2026-7")!!
    assertEquals(LocalDate.of(2026, 7, 1), dash.from)

    val year = ArchiveSearchQuery.of("2026")!!
    assertEquals(LocalDate.of(2026, 1, 1), year.from)
    assertEquals(LocalDate.of(2026, 12, 31), year.to)
    assertEquals("2026년", year.periodLabel)

    assertFalse(ArchiveSearchQuery.of("2026.13")!!.isPeriod)
    assertFalse(ArchiveSearchQuery.of("1234")!!.isPeriod)
    assertFalse(ArchiveSearchQuery.of("2026 부산")!!.isPeriod)
  }
}
