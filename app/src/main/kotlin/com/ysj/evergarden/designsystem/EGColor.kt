package com.ysj.evergarden.designsystem

import androidx.compose.ui.graphics.Color

/**
 * 디자인 캔버스(EverGarden 앱 디자인)의 색 토큰.
 * iOS `DesignSystem/EGColor.swift`와 값 · 이름을 똑같이 맞춰요. 화면에서는 hex를 직접 쓰지 말고 `EG.xxx`를 써요.
 */
object EG {
  // 바탕 · 표면
  /** 화면 바탕 (픽셀 무늬 아래 깔리는 크림색) */
  val background = Color(0xFFFBF4E8)
  /** 카드 · 보조 버튼 · 확인창 바탕 */
  val surface = Color(0xFFFFFAF2)
  /** 입력칸 바탕 */
  val surfaceInput = Color(0xFFFFFFFF)
  /** 지도 화면 하늘색 바탕 */
  val mapSky = Color(0xFF8FC4EC)
  /** 한 단계 가라앉은 바탕 (프로필 원, 토스트·배너 묶음 바탕) */
  val surfaceMuted = Color(0xFFF1E8DB)
  /** 지난 항목 카드, 액션 시트 항목 */
  val surfaceSunken = Color(0xFFF3EADD)

  // 글자
  /** 제목 · 버튼 글자 */
  val textTitle = Color(0xFF3B2A1E)
  /** 본문 */
  val textBody = Color(0xFF4A3426)
  /** 보조 설명, 날짜, 개수 */
  val textSecondary = Color(0xFF6B5240)
  /** 진한 바탕 위 글자 (토스트, 로고) */
  val textOnDark = Color(0xFFFFF6E4)
  /** 입력칸 안내 글자 (placeholder) */
  val textPlaceholder = Color(0xFF8C7360)

  // 선
  /** 버튼 테두리와 단단한 그림자, 진한 입력칸 테두리 */
  val outline = Color(0xFF5A3E2B)
  /** 카드 · 배지 테두리 (연한 테두리) */
  val lineSoft = Color(0xFFE2D3C1)
  /** 기본 입력칸 · 검색창 테두리 */
  val lineMuted = Color(0xFFDCCBB8)
  /** 목록 구분선 */
  val divider = Color(0xFFEADCCB)
  /** 추천 칩의 점선 테두리 */
  val lineDashed = Color(0xFFA88E76)

  // 버튼 (역할별 바탕색)
  /** 주요 (분홍) */
  val buttonPrimary = Color(0xFFF4A9A3)
  /** 확인 · 진행 · 만들기 (초록) */
  val buttonConfirm = Color(0xFF8CC47E)
  val onButtonConfirm = Color(0xFF22331C)
  /** 위험 (삭제 등) */
  val buttonDanger = Color(0xFFE07A72)
  val onButtonDanger = Color(0xFFFFFFFF)
  /** 비활성 */
  val buttonDisabled = Color(0xFFE8D9C7)
  val buttonDisabledLine = Color(0xFFC9B49B)
  val onButtonDisabled = Color(0xFFA8927C)

  // 브랜드 초록 (링크, 섹션 제목, 성공 칩)
  val green = Color(0xFF2F6E55)
  val greenDeep = Color(0xFF1F4F3C)
  val greenTint = Color(0xFFE3F0DC)
  val greenText = Color(0xFF2F5A27)

  // 상태 배너 (주의 · 진행 · 연결 · 오류)
  val warningTint = Color(0xFFFFF1C9)
  val warningLine = Color(0xFFC98A2E)
  val warningText = Color(0xFF7A4E0E)

  val successTint = greenTint
  val successLine = green
  val successText = greenText

  val infoTint = Color(0xFFDDE6F0)
  val infoLine = Color(0xFF3E6E8E)
  val infoText = Color(0xFF2D4F6A)

  val errorTint = Color(0xFFFBE1DD)
  val errorLine = Color(0xFFC2554B)
  val errorText = Color(0xFF8C1D18)
  /** 입력 오류 문구, 위험 메뉴 글자 */
  val errorEmphasis = Color(0xFFB3261E)
  /** 오류가 난 입력칸 바탕 */
  val errorInput = Color(0xFFFFF6F4)

  // 남색 장면 (계정 안내 머리, 타임캡슐 밤하늘)
  val navy = Color(0xFF2E4F74)
  /** 남색 위 보조 글자 */
  val onNavySecondary = Color(0xFFDCE7F3)

  // 배지
  /** 알림 개수, D-day */
  val badge = Color(0xFFC2554B)

  // 하단 탭
  // 하단 탭 (게임 메뉴 창)
  /** 창 바탕 (크림) */
  val navBackground = Color(0xFFFFF6E4)
  /** 창 바깥 픽셀 테두리 */
  val navBorder = Color(0xFF3B2A22)
  /** 바깥 테두리 안쪽의 베이지 띠 */
  val navInnerBorder = Color(0xFFE9D3AE)
  /** 고른 탭 글자 · 테두리 */
  val navActive = Color(0xFF2F6B3A)
  val navActiveBorder = Color(0xFF5B8C4A)
  /** 고른 탭 바탕 (연두) */
  val navActiveHighlight = Color(0xFFD8EDC6)
  val navInactive = Color(0xFF7B6352)

  // 토스트 · 딤
  val toast = Color(0xFF3B2A1E)
  /** 시트 뒤 어둡게 */
  val dim = Color(40, 28, 20, alpha = (0.45f * 255).toInt())
  /** 확인창 뒤 어둡게 */
  val dimStrong = Color(40, 28, 20, alpha = (0.5f * 255).toInt())
  /** 축하 · 결과 카드 뒤 (남색 톤) */
  val dimCelebrate = Color(24, 40, 60, alpha = (0.55f * 255).toInt())
  /** 모달 · 시트의 흐린 그림자 */
  val softShadow = Color(40, 28, 20, alpha = (0.18f * 255).toInt())
}
