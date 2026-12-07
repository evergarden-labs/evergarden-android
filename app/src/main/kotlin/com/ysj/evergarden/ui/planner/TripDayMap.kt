package com.ysj.evergarden.ui.planner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kakao.vectormap.GestureType
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.KakaoMapReadyCallback
import com.kakao.vectormap.KakaoMapSdk
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.MapLifeCycleCallback
import com.kakao.vectormap.MapView
import com.kakao.vectormap.camera.CameraAnimation
import com.kakao.vectormap.camera.CameraUpdateFactory
import com.kakao.vectormap.label.LabelOptions
import com.kakao.vectormap.label.LabelStyle
import com.kakao.vectormap.label.LabelStyles
import com.kakao.vectormap.shape.DotPoints
import com.kakao.vectormap.shape.MapPoints
import com.kakao.vectormap.shape.PolygonOptions
import com.kakao.vectormap.shape.PolygonStyle
import com.kakao.vectormap.shape.PolylineOptions
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.planner.GeoDistance
import com.ysj.evergarden.planner.PlaceSummary
import com.ysj.evergarden.planner.TripDay
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max

/**
 * 그날 장소를 번호 핀으로 찍고 방문 순서대로 잇는 코스 지도 (PLAN-10, iOS `TripDayMap`) — 카카오맵
 * - 이동 반경을 원으로, 구간 직선거리를 선 가운데에 표시 (화면에서 짧은 구간은 생략 — 목록엔 나와요)
 * - 총 이동 · 반경 요약은 지도 위 빈 곳에 따로 둬요 ([CourseSummary])
 *
 * @param topInset 위쪽 버튼 · 요약에 가리는 높이, [bottomInset] 아래 시트에 가리는 높이 — 그 사이에 코스를 맞춰요
 */
@Composable
fun TripDayMap(day: TripDay?, modifier: Modifier = Modifier, topInset: Dp = 128.dp, bottomInset: Dp = 100.dp) {
  val places = day?.places?.map { it.place }.orEmpty()
  val context = LocalContext.current
  val density = LocalDensity.current.density
  val painter = remember(context) { CourseMapPainter(MapBitmaps(context, density), density) }

  KakaoMapBox(
    modifier.semantics { contentDescription = mapLabel(day, places) },
    topInset = topInset,
    bottomInset = bottomInset,
    onCameraMoveEnd = painter::drawLegs,
  ) { map ->
    // 날을 바꾸거나 장소를 담고 뺐을 때 다시 그리고 맞춰요
    LaunchedEffect(map, day?.dayNumber, places.map { it.placeId }) {
      if (map != null) painter.draw(map, places)
    }
    if (places.isEmpty() && KakaoMapSdk.isInitialized()) {
      Text(
        "담은 장소가 지도에 표시돼요",
        style = EGType.caption,
        color = EG.textSecondary,
        modifier = Modifier
          .align(Alignment.Center)
          .offset(y = (-40).dp)
          .background(EG.surface.copy(alpha = 0.94f), CircleShape)
          .border(1.5.dp, EG.lineSoft, CircleShape)
          .padding(horizontal = 12.dp, vertical = 8.dp)
          .clearAndSetSemantics {},
      )
    }
  }
}

private fun mapLabel(day: TripDay?, places: List<PlaceSummary>): String {
  if (day == null) return "지도"
  if (places.isEmpty()) return "${day.dayNumber}일차 지도, 장소 없음"
  val radius = if (places.size >= 2) GeoDistance.radius(places) else null
  radius ?: return "${day.dayNumber}일차 지도, ${places.size}곳"
  return "${day.dayNumber}일차 동선 지도, ${places.size}곳, 총 이동 직선 ${GeoDistance.text(GeoDistance.total(places))}, " +
    "이동 반경 ${GeoDistance.text(radius.meters)}"
}

/** 지도 위 요약: 총 이동(직선) · 이동 반경 — 장소가 두 곳 이상일 때만 */
@Composable
fun CourseSummary(places: List<PlaceSummary>, modifier: Modifier = Modifier) {
  if (places.size < 2) return
  val radius = GeoDistance.radius(places) ?: return
  val shape = RoundedCornerShape(14.dp)
  Row(
    modifier
      .background(EG.surface.copy(alpha = 0.94f), shape)
      .border(1.5.dp, EG.lineSoft, shape)
      .padding(horizontal = 12.dp, vertical = 6.dp)
      // 지도 설명에 같은 내용이 있어요
      .clearAndSetSemantics {},
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    SummaryItem("총 이동 (직선)", GeoDistance.text(GeoDistance.total(places)), EG.textTitle, EG.textSecondary)
    Box(Modifier.width(2.dp).height(30.dp).background(EG.lineSoft))
    SummaryItem("이동 반경", GeoDistance.text(radius.meters), EG.errorLine, EG.errorLine)
  }
}

@Composable
private fun SummaryItem(label: String, value: String, color: Color, labelColor: Color) {
  Column {
    Text(label, style = EGType.micro, color = labelColor)
    Text(value, style = EGFont.display(20.sp), color = color)
  }
}

/** 카카오맵에 핀 · 선 · 원 · 구간 라벨을 그려요 */
private class CourseMapPainter(private val bitmaps: MapBitmaps, private val density: Float) {
  private var places: List<PlaceSummary> = emptyList()

  fun draw(map: KakaoMap, places: List<PlaceSummary>) {
    this.places = places
    val shapes = map.shapeManager?.layer ?: return
    shapes.removeAll()

    val radius = if (places.size >= 2) GeoDistance.radius(places) else null
    if (radius != null) {
      shapes.addPolygon(
        PolygonOptions.from(
          DotPoints.fromCircle(LatLng.from(radius.centerLat, radius.centerLng), circleMeters(radius.meters).toFloat()),
          PolygonStyle.from(EG.buttonPrimary.copy(alpha = 0.14f).toArgb(), 2 * density, EG.buttonDanger.toArgb()),
        ),
      )
    }
    if (places.size >= 2) {
      shapes.addPolyline(
        PolylineOptions.from(MapPoints.fromLatLng(places.map { LatLng.from(it.lat, it.lng) }), 3.5f * density, EG.errorLine.toArgb()),
      )
    }
    drawLabels(map, legs = emptyList())
    // 장소가 있으면 반경 원까지 모두 보이게
    val points = if (radius != null) circleCorners(radius.centerLat, radius.centerLng, circleMeters(radius.meters))
    else places.map { LatLng.from(it.lat, it.lng) }
    map.fit(points, (12 * density).toInt())
  }

  /** 카메라가 멈추면 화면에서 충분히 긴 구간에만 거리 라벨 */
  fun drawLegs(map: KakaoMap) {
    if (places.size < 2) return
    val minLength = MIN_LEG_DP * density
    val legs = places.zipWithNext().mapNotNull { (a, b) ->
      val pa = map.toScreenPoint(LatLng.from(a.lat, a.lng)) ?: return@mapNotNull null
      val pb = map.toScreenPoint(LatLng.from(b.lat, b.lng)) ?: return@mapNotNull null
      if (hypot((pb.x - pa.x).toDouble(), (pb.y - pa.y).toDouble()) < minLength) return@mapNotNull null
      Triple((a.lat + b.lat) / 2, (a.lng + b.lng) / 2, GeoDistance.meters(a, b))
    }
    drawLabels(map, legs)
  }

  private fun drawLabels(map: KakaoMap, legs: List<Triple<Double, Double, Double>>) {
    val layer = map.labelManager?.layer ?: return
    layer.removeAll()
    legs.forEach { (lat, lng, meters) ->
      layer.addLabel(
        LabelOptions.from(LatLng.from(lat, lng))
          .setStyles(LabelStyles.from(LabelStyle.from(bitmaps.distanceLabel(GeoDistance.text(meters))).setAnchorPoint(0.5f, 0.5f))),
      )
    }
    places.forEachIndexed { index, place ->
      // 번호가 클수록 위에 (같은 곳을 두 번 들러도 뒤 번호가 보이게)
      layer.addLabel(
        LabelOptions.from(LatLng.from(place.lat, place.lng))
          .setStyles(LabelStyles.from(LabelStyle.from(bitmaps.coursePin(index + 1)).setAnchorPoint(0.5f, 0.5f)))
          .setRank(1000L + index),
      )
    }
  }

  /** 원이 핀에 딱 붙지 않게 조금 넓게 그려요 (숫자는 실제 반경) */
  private fun circleMeters(meters: Double) = max(meters * 1.15, 150.0)

  companion object {
    /** 이보다 짧게 보이는 구간은 라벨이 핀에 가려 생략해요 */
    const val MIN_LEG_DP = 90
  }
}
