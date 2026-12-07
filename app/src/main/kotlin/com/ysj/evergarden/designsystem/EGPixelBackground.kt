package com.ysj.evergarden.designsystem

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.ysj.evergarden.R

/**
 * 메뉴별 픽셀 배경 (디자인 캔버스 '배경 규칙 (픽셀)', iOS `EGBackground.swift`)
 * - 화면 바탕에 은은한 픽셀 무늬를 144dp 단위로 반복해요 (지도만 192×144).
 * - 무늬는 바탕에만. 버튼 · 카드 · 시트 · 입력칸 · 사진은 자기 바탕색으로 그 위에 올라가요.
 * - 이미 장면이 있는 화면(정원 일러스트, 아카이브 테마 상세, 타임캡슐 밤하늘)은 쓰지 않아요.
 */
enum class EGPattern(@DrawableRes val tile: Int) {
  ARCHIVE(R.drawable.bg_tile_archive),
  PLANNER(R.drawable.bg_tile_planner),
  CAPSULE(R.drawable.bg_tile_capsule),
  COMMUNITY(R.drawable.bg_tile_community),
  MY(R.drawable.bg_tile_my),
  GARDEN(R.drawable.bg_tile_garden),
  MAP(R.drawable.bg_tile_map);

  /** 타일 바깥 · 그려지기 전에 보이는 바탕색 */
  val baseColor: Color get() = if (this == MAP) EG.mapSky else EG.background
}

/** 화면 전체 바탕에 메뉴별 픽셀 무늬를 깔아요. */
@Composable
fun Modifier.egPixelBackground(pattern: EGPattern): Modifier {
  val context = LocalContext.current
  val density = LocalDensity.current.density
  val brush = remember(pattern, density) {
    // 원본은 1x(점 하나 = 1pt) 그림이라 dp 비율만큼 '최근접'으로 키워요 — 부드럽게 키우면 픽셀이 뭉개져요
    val options = BitmapFactory.Options().apply { inScaled = false }
    val source = BitmapFactory.decodeResource(context.resources, pattern.tile, options)
    val scaled = Bitmap.createScaledBitmap(
      source,
      (source.width * density).toInt(),
      (source.height * density).toInt(),
      false,
    )
    ShaderBrush(ImageShader(scaled.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
  }
  return this.background(pattern.baseColor).background(brush)
}
