package com.ysj.evergarden.ui.tabs

import androidx.annotation.DrawableRes
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EGPattern

/** 하단 탭 6칸 (iOS `Models.swift`의 `GardenTab`과 같은 순서 · 그림 · 글자) */
enum class GardenTab(
  /** 하단 탭에 보이는 글자 (디자인 기준, 6칸에 맞게 짧게) */
  val label: String,
  /** 화면 읽기(TalkBack)가 읽는 이름 */
  val accessibilityName: String,
  @DrawableRes val icon: Int,
  /** 그 탭 화면의 픽셀 바탕 */
  val pattern: EGPattern,
) {
  GARDEN("GARDEN", "정원", R.drawable.pixel_icon_garden, EGPattern.GARDEN),
  ARCHIVE("ARCHIVE", "아카이브", R.drawable.pixel_icon_archive, EGPattern.ARCHIVE),
  PLANNER("PLANNER", "플래너", R.drawable.pixel_icon_planner, EGPattern.PLANNER),
  TIME_CAPSULE("CAPSULE", "타임캡슐", R.drawable.pixel_icon_timecapsule, EGPattern.CAPSULE),
  COMMUNITY("COMMUNITY", "커뮤니티", R.drawable.pixel_icon_community, EGPattern.COMMUNITY),
  MY_MENU("MY MENU", "마이 메뉴", R.drawable.pixel_icon_mymenu, EGPattern.MY),
}
