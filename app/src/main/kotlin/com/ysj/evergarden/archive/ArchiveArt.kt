package com.ysj.evergarden.archive

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG

/*
 * 아카이브 픽셀 그림 (iOS `ArchiveArt.swift`) — 디자인 캔버스 '아카이브 픽셀 에셋 · 기본 세트'
 * - 서버에는 키만 저장돼요(design_key / sticker_key — ADR-071, ADR-072). 그림은 앱에 내장하고 키로 찾아요.
 * - 서버는 키의 접두사만 검사해서 이 앱이 모르는 키가 올 수 있어요 → 같은 종류의 기본 그림으로 보여 줘요.
 *   받은 키는 그대로 두고 바꾸지 않아요.
 * - 그림 1px = 1dp. 반드시 보간 없이(FilterQuality.None) 키워야 또렷해요 → `PixelArt`
 */

/** 표지 (책 · 앨범 공통). 책은 표지 + 같은 색 책등, 앨범은 앞표지 + 속지 무늬 */
enum class ArchiveCover(
  val key: String,
  val label: String,
  @DrawableRes val image: Int,
  @DrawableRes val spine: Int,
  @DrawableRes val paper: Int,
  /** 표지 바탕색 */
  val color: Color,
  /** 상세 머리띠 색 — 표지 base 색 (color보다 한 톤 진해요) */
  val headerColor: Color,
  /** 앨범 속지 바탕색 (그 위에 paper 무늬를 깔아요) */
  val pageColor: Color,
) {
  FOREST("cover_forest", "숲", R.drawable.cover_forest, R.drawable.spine_forest, R.drawable.paper_forest, Color(0xFF5F8B57), Color(0xFF4E7A45), Color(0xFFF3EEDC)),
  SEA("cover_sea", "바다", R.drawable.cover_sea, R.drawable.spine_sea, R.drawable.paper_sea, Color(0xFF3C6F9C), Color(0xFF2F5B8A), Color(0xFFEEF3F3)),
  SUNSET("cover_sunset", "노을", R.drawable.cover_sunset, R.drawable.spine_sunset, R.drawable.paper_sunset, Color(0xFFE18860), Color(0xFFD8744E), Color(0xFFFBEFE2)),
  BLOSSOM("cover_blossom", "벚꽃", R.drawable.cover_blossom, R.drawable.spine_blossom, R.drawable.paper_blossom, Color(0xFFEBACB5), Color(0xFFE59AA6), Color(0xFFFBF1F0)),
  NIGHT("cover_night", "밤하늘", R.drawable.cover_night, R.drawable.spine_night, R.drawable.paper_night, Color(0xFF3A406A), Color(0xFF2C2F57), Color(0xFF33302B)),
  TANGERINE("cover_tangerine", "귤밭", R.drawable.cover_tangerine, R.drawable.spine_tangerine, R.drawable.paper_tangerine, Color(0xFFEEB74F), Color(0xFFE9A93F), Color(0xFFFBF3E2)),
  MAPLE("cover_maple", "단풍", R.drawable.cover_maple, R.drawable.spine_maple, R.drawable.paper_maple, Color(0xFFAE4F3C), Color(0xFF9C3B2E), Color(0xFFF5ECE0)),
  SNOW("cover_snow", "눈꽃", R.drawable.cover_snow, R.drawable.spine_snow, R.drawable.paper_snow, Color(0xFFAEC4D3), Color(0xFF9FB7C9), Color(0xFFF2F5F7));

  /** 표지 색 위 글자색 — 밝은 표지(벚꽃 · 귤밭 · 눈꽃)는 진한 글씨 */
  val textColor: Color get() = if (this == BLOSSOM || this == TANGERINE || this == SNOW) EG.textTitle else EG.textOnDark

  /** 속지가 어두운지 (밤하늘) — 글자를 밝게 */
  val hasDarkPage get() = this == NIGHT

  companion object {
    const val KEY_PREFIX = "cover_"
    /** 모르는 키는 숲 표지로 */
    fun of(designKey: String?) = entries.firstOrNull { it.key == designKey } ?: FOREST
  }
}

/** 폴라로이드 틀 102×120 · 가운데 사진 자리는 투명 */
enum class PolaroidFrame(val key: String, val label: String, @DrawableRes val image: Int) {
  WHITE("polaroid_white", "하양", R.drawable.polaroid_white),
  CREAM("polaroid_cream", "크림", R.drawable.polaroid_cream),
  MINT("polaroid_mint", "민트", R.drawable.polaroid_mint);

  companion object {
    const val KEY_PREFIX = "polaroid_"
    fun of(designKey: String?) = entries.firstOrNull { it.key == designKey } ?: WHITE
    /** 틀의 가로 ÷ 세로 */
    const val ASPECT = 102f / 120f
    /** 틀에서 사진이 들어갈 투명한 자리 — 틀 크기에 대한 비율 (x, y, 폭, 높이) */
    const val HOLE_X = 9f / 102f
    const val HOLE_Y = 9f / 120f
    const val HOLE_W = 84f / 102f
    const val HOLE_H = 84f / 120f
  }
}

/** 스크랩북 테이프 60×15 */
enum class ScrapTape(val key: String, val label: String, @DrawableRes val image: Int) {
  PINK("tape_pink", "분홍", R.drawable.tape_pink),
  MINT("tape_mint", "민트", R.drawable.tape_mint),
  YELLOW("tape_yellow", "노랑", R.drawable.tape_yellow),
  BLUE("tape_blue", "하늘", R.drawable.tape_blue);

  companion object {
    const val KEY_PREFIX = "tape_"
    fun of(designKey: String?) = entries.firstOrNull { it.key == designKey } ?: PINK
  }
}

/** 사용자가 붙이는 스티커. 모르는 키면 [of]가 null → 그리지 않아요 */
enum class ArchiveSticker(val key: String, val label: String, @DrawableRes val image: Int) {
  HEART("st_heart", "하트", R.drawable.st_heart),
  STAR("st_star", "별", R.drawable.st_star),
  FLOWER("st_flower", "꽃", R.drawable.st_flower),
  LEAF("st_leaf", "잎", R.drawable.st_leaf),
  FLAG_RED("flag_red", "깃발 빨강", R.drawable.flag_red),
  FLAG_YELLOW("flag_yellow", "깃발 노랑", R.drawable.flag_yellow),
  FLAG_GREEN("flag_green", "깃발 초록", R.drawable.flag_green),
  FLAG_BLUE("flag_blue", "깃발 파랑", R.drawable.flag_blue);

  /** 그림 원래 크기(dp) — 처음 붙일 때 이 비율로 놓아요 */
  val naturalWidth: Float
    get() = when (this) {
      HEART, STAR, FLOWER, FLAG_RED, FLAG_YELLOW, FLAG_GREEN, FLAG_BLUE -> 21f
      LEAF -> 15f
    }
  val naturalHeight: Float
    get() = when (this) {
      HEART, STAR -> 18f
      FLOWER, LEAF -> 15f
      FLAG_RED, FLAG_YELLOW, FLAG_GREEN, FLAG_BLUE -> 12f
    }

  companion object {
    fun of(key: String) = entries.firstOrNull { it.key == key }
  }
}

/** 스티커 크기 — 디자인에서 긴 변 34dp(쪽 폭 362 기준)로 붙여요 */
object ArchiveStickerSize {
  const val INITIAL_SIDE = 34.0
  /** 긴 변이 쪽 폭에서 차지하는 비율 최소 · 최대 */
  const val MIN_SIDE = 0.05
  const val MAX_SIDE = 0.5

  /** 지금 쪽 가운데, 그림 비율 그대로 */
  fun initialLayout(sticker: ArchiveSticker, page: Int): ArchiveLayout {
    val longest = maxOf(sticker.naturalWidth, sticker.naturalHeight).toDouble()
    val width = INITIAL_SIDE * sticker.naturalWidth / longest / ArchivePaging.DESIGN_WIDTH
    val height = INITIAL_SIDE * sticker.naturalHeight / longest / (ArchivePaging.DESIGN_WIDTH / ArchivePaging.PAGE_ASPECT)
    return ArchiveLayout(rounded(0.5 - width / 2), rounded(0.5 - height / 2), rounded(width), rounded(height), 0.0, page)
  }

  fun rounded(value: Double) = Math.round(value * 1000) / 1000.0
}

/** 테마가 알아서 붙이는 소품 (서버 저장 없음) */
object ArchiveProp {
  /** 집게 12×24 — 폴라로이드 */
  @DrawableRes val clip = R.drawable.prop_clip
  /** 압정 18×21 — 스크랩북 */
  @DrawableRes val pin = R.drawable.prop_pin
  /** 사진 모서리 18×18 — 오른쪽 위 기준, 돌려서 네 귀퉁이에 */
  @DrawableRes val corner = R.drawable.prop_corner
}

/** 테마별 바탕 무늬 96×96 반복 */
enum class ArchiveBackdrop(@DrawableRes val image: Int) {
  /** 나무 책장 — 책 · 앨범 · 스크랩북 상세 */
  SHELF(R.drawable.bg_archive_shelf),
  /** 벽 — 폴라로이드 */
  WALL(R.drawable.bg_archive_wall),
  /** 코르크 — 스크랩북 */
  CORK(R.drawable.bg_archive_cork),
}

/** 테마에서 고를 수 있는 디자인 한 개 (만들기 · 설정) */
data class ArchiveDesignOption(val key: String, val label: String, @DrawableRes val image: Int, val previewHeight: Float)

/** 고르기 칸 제목 */
val ArchiveTheme.designTitle: String
  get() = when (this) {
    ArchiveTheme.BOOK -> "표지 · 앨범과 공통"
    ArchiveTheme.ALBUM -> "표지 · 책과 공통"
    ArchiveTheme.POLAROID -> "폴라로이드 틀"
    ArchiveTheme.SCRAPBOOK -> "테이프"
  }

val ArchiveTheme.designOptions: List<ArchiveDesignOption>
  get() = when (this) {
    ArchiveTheme.BOOK, ArchiveTheme.ALBUM -> ArchiveCover.entries.map { ArchiveDesignOption(it.key, it.label, it.image, 78f) }
    ArchiveTheme.POLAROID -> PolaroidFrame.entries.map { ArchiveDesignOption(it.key, it.label, it.image, 72f) }
    ArchiveTheme.SCRAPBOOK -> ScrapTape.entries.map { ArchiveDesignOption(it.key, "${it.label} 테이프", it.image, 15f) }
  }

/** 테마 고르기 카드 아래 설명 */
val ArchiveTheme.summary: String
  get() = when (this) {
    ArchiveTheme.BOOK -> "책장에 꽂히는 앨범. 쪽을 넘겨 봐요"
    ArchiveTheme.POLAROID -> "사진마다 캡션을 다는 즉석 사진"
    ArchiveTheme.ALBUM -> "칸이 나뉜 깔끔한 사진첩"
    ArchiveTheme.SCRAPBOOK -> "크라프트지에 테이프로 붙인 느낌"
  }

/** 받침 — "책이" / "앨범이" / "폴라로이드가" / "스크랩북이" */
val ArchiveTheme.subjectParticle: String
  get() {
    val last = label.last()
    val hangul = last.code in 0xAC00..0xD7A3
    return if (hangul && (last.code - 0xAC00) % 28 != 0) "이" else "가"
  }

/** 테마별 상세 화면 바탕 · 머리띠 */
data class ArchiveDetailStyle(
  val headerColor: Color,
  /** 머리띠에 빗금 무늬 (책) */
  val headerStripes: Boolean,
  val background: Color,
  val backdrop: ArchiveBackdrop?,
  /** "BOOK · 책" */
  val badge: String,
) {
  companion object {
    fun of(theme: ArchiveTheme, designKey: String): ArchiveDetailStyle {
      val cover = ArchiveCover.of(designKey)
      return when (theme) {
        ArchiveTheme.BOOK -> ArchiveDetailStyle(cover.headerColor, true, Color(0xFFB98456), ArchiveBackdrop.SHELF, "BOOK · 책")
        ArchiveTheme.ALBUM -> ArchiveDetailStyle(cover.headerColor, false, Color(0xFFB98456), ArchiveBackdrop.SHELF, "ALBUM · 앨범")
        ArchiveTheme.POLAROID -> ArchiveDetailStyle(Color(0xFF4F8A8B), false, Color(0xFFEDE6DA), null, "POLAROID · 폴라로이드")
        ArchiveTheme.SCRAPBOOK -> ArchiveDetailStyle(Color(0xFF7A5C3E), false, Color(0xFF8A5A36), ArchiveBackdrop.SHELF, "SCRAPBOOK · 스크랩북")
      }
    }
  }
}
