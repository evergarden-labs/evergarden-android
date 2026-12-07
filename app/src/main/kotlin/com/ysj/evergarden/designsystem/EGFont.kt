package com.ysj.evergarden.designsystem

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R

/**
 * 글꼴 토큰. iOS `DesignSystem/EGFont.swift`와 크기 · 이름을 맞춰요.
 * - Jua: 화면 제목, 카드 제목, 버튼
 * - Noto Sans KR (400 / 500 / 700): 본문, 설명, 라벨
 * - Gaegu: 아카이브 '책' 테마의 손글씨 이야기
 */
object EGFont {
  val jua = FontFamily(Font(R.font.jua_regular))
  val notoSansKR = FontFamily(
    Font(R.font.notosanskr_regular, FontWeight.Normal),
    Font(R.font.notosanskr_medium, FontWeight.Medium),
    Font(R.font.notosanskr_bold, FontWeight.Bold),
  )
  val gaegu = FontFamily(
    Font(R.font.gaegu_regular, FontWeight.Normal),
    Font(R.font.gaegu_bold, FontWeight.Bold),
  )

  /** Jua — 제목 · 버튼용 둥근 글꼴 */
  fun display(size: TextUnit) = TextStyle(fontFamily = jua, fontSize = size)

  /** Noto Sans KR — 본문용 */
  fun body(size: TextUnit, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = notoSansKR, fontSize = size, fontWeight = weight)

  /** Gaegu — 손글씨 (아카이브 책 테마 캡션) */
  fun handwriting(size: TextUnit, bold: Boolean = false) =
    TextStyle(fontFamily = gaegu, fontSize = size, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
}

/** 자주 쓰는 크기 (디자인 캔버스 기준, iOS `Font.egXxx`와 같은 이름) */
object EGType {
  /** 로그인 화면 로고 58 */
  val logo = EGFont.display(58.sp)
  /** 탭 화면 제목 30 (여행 플래너, 온보딩 질문) */
  val screenTitle = EGFont.display(30.sp)
  /** 상세 · 입력 화면 제목 24 (새 일정) */
  val pageTitle = EGFont.display(24.sp)
  /** 시트 · 확인창 제목 21 */
  val sheetTitle = EGFont.display(21.sp)
  /** 카드 제목 19 */
  val cardTitle = EGFont.display(19.sp)
  /** 통계 숫자 22 (마이페이지 기록 현황) */
  val stat = EGFont.display(22.sp)

  /** 본문 큰 글자 16 (입력값) */
  val bodyLarge = EGFont.body(16.sp)
  /** 본문 15 (목록 항목) */
  val bodyMedium = EGFont.body(15.sp)
  /** 본문 14 (설명) */
  val bodyRegular = EGFont.body(14.sp)
  /** 라벨 13 굵게 (입력칸 이름, 섹션 이름) */
  val label = EGFont.body(13.sp, FontWeight.Bold)
  /** 설명 13 */
  val caption = EGFont.body(13.sp)
  /** 칩 · 안내 12 */
  val captionSmall = EGFont.body(12.sp)
  /** 아주 작은 글자 11 (통계 라벨) */
  val micro = EGFont.body(11.sp)
}
