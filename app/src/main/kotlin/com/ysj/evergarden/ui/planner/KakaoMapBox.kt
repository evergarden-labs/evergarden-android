package com.ysj.evergarden.ui.planner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGType
import kotlin.math.cos

/**
 * 카카오맵 한 장 — 화면이 보일 때만 돌고, 화면이 빠지면 정리해요. 플래너 지도들이 같이 써요.
 * 지도가 준비되면 [content]에 [KakaoMap]을 넘겨줘요 (그리기는 부르는 쪽이 LaunchedEffect로).
 *
 * @param topInset 위쪽 버튼 · 요약에 가리는 높이, [bottomInset] 아래 시트에 가리는 높이 — 카메라를 그 사이에 맞춰요
 */
@Composable
fun KakaoMapBox(
  modifier: Modifier = Modifier,
  topInset: Dp = 0.dp,
  bottomInset: Dp = 0.dp,
  onCameraMoveEnd: (KakaoMap) -> Unit = {},
  content: @Composable BoxScope.(KakaoMap?) -> Unit = {},
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  var kakaoMap by remember { mutableStateOf<KakaoMap?>(null) }
  var failed by remember { mutableStateOf(!KakaoMapSdk.isInitialized()) }
  val cameraEnd by rememberUpdatedState(onCameraMoveEnd)

  Box(modifier.background(EG.mapSky)) {
    if (!failed) {
      val mapView = remember {
        MapView(context).apply {
          start(
            object : MapLifeCycleCallback() {
              override fun onMapDestroy() { kakaoMap = null }
              override fun onMapError(error: Exception) { failed = true }
            },
            object : KakaoMapReadyCallback() {
              override fun onMapReady(map: KakaoMap) {
                map.setPoiVisible(false)
                map.setGestureEnable(GestureType.Tilt, false)
                map.setGestureEnable(GestureType.Rotate, false)
                with(density) { map.setPadding(0, topInset.roundToPx(), 0, bottomInset.roundToPx()) }
                map.setOnCameraMoveEndListener { m, _, _ -> cameraEnd(m) }
                kakaoMap = map
              }

              // 처음엔 한국 전체
              override fun getPosition(): LatLng = KOREA_CENTER
              override fun getZoomLevel(): Int = 6
            },
          )
        }
      }
      DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
          when (event) {
            Lifecycle.Event.ON_RESUME -> mapView.resume()
            Lifecycle.Event.ON_PAUSE -> mapView.pause()
            else -> Unit
          }
        }
        lifecycle.addObserver(observer)
        onDispose {
          lifecycle.removeObserver(observer)
          mapView.finish()
        }
      }
      AndroidView({ mapView }, Modifier.fillMaxSize())
    } else {
      Text(
        "지도를 불러오지 못했어요",
        style = EGType.caption,
        color = EG.textSecondary,
        modifier = Modifier.align(Alignment.Center).offset(y = (-20).dp),
      )
    }
    content(kakaoMap)
  }
}

val KOREA_CENTER: LatLng = LatLng.from(36.3, 127.8)

/** 중심에서 [meters]만큼 떨어진 네 귀퉁이 — 이 둘을 맞추면 그 원이 다 보여요 */
fun circleCorners(lat: Double, lng: Double, meters: Double): List<LatLng> {
  val dLat = meters / 111_320.0
  val dLng = meters / (111_320.0 * cos(Math.toRadians(lat)))
  return listOf(LatLng.from(lat - dLat, lng - dLng), LatLng.from(lat + dLat, lng + dLng))
}

/** 점들이 다 보이게 카메라를 옮겨요. 없으면 한국 전체, 한 점이면 동네 정도로 */
fun KakaoMap.fit(points: List<LatLng>, paddingPx: Int, singleZoom: Int = 14) {
  val animation = CameraAnimation.from(400)
  when (points.size) {
    0 -> moveCamera(CameraUpdateFactory.newCenterPosition(KOREA_CENTER, 6), animation)
    1 -> moveCamera(CameraUpdateFactory.newCenterPosition(points[0], singleZoom), animation)
    else -> moveCamera(CameraUpdateFactory.fitMapPoints(points.toTypedArray(), paddingPx), animation)
  }
}

/** 지도에 찍는 핀 · 라벨 그림 (같은 모양은 한 번만 만들어요) */
class MapBitmaps(context: Context, private val density: Float) {
  private val jua: Typeface? = runCatching { ResourcesCompat.getFont(context, R.font.jua_regular) }.getOrNull()
  private val cache = mutableMapOf<String, Bitmap>()

  /** 숫자가 적힌 동그라미 */
  fun numberPin(number: Int, sizeDp: Float, fill: Int, line: Int, text: Int, strokeDp: Float) =
    cache.getOrPut("pin-$number-$sizeDp-$fill-$line-$text-$strokeDp") {
      val size = (sizeDp * density).toInt()
      val stroke = strokeDp * density
      Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = size / 2f
        paint.color = fill
        canvas.drawCircle(r, r, r - stroke / 2, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.color = line
        canvas.drawCircle(r, r, r - stroke / 2, paint)
        val textPaint = textPaint(sizeDp * 0.53f * density, text).apply { typeface = jua ?: Typeface.DEFAULT_BOLD }
        canvas.drawText(number.toString(), r, r - (textPaint.descent() + textPaint.ascent()) / 2, textPaint)
      }
    }

  /** 일정 장소 핀 (분홍 + 진한 갈색 테두리) */
  fun coursePin(number: Int, sizeDp: Float = 34f) =
    numberPin(number, sizeDp, EG.buttonPrimary.toArgb(), EG.outline.toArgb(), EG.textTitle.toArgb(), if (sizeDp >= 30) 3f else 2f)

  /** 거리 라벨 (흰 캡슐 + 빨간 테두리) */
  fun distanceLabel(text: String): Bitmap = cache.getOrPut("leg-$text") {
    val textSize = 12 * density
    val paint = textPaint(textSize, EG.errorLine.toArgb()).apply { typeface = Typeface.DEFAULT_BOLD }
    val width = (paint.measureText(text) + 16 * density).toInt()
    val height = (textSize + 8 * density).toInt()
    val stroke = 2 * density
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
      val canvas = Canvas(bitmap)
      val rect = RectF(stroke / 2, stroke / 2, width - stroke / 2, height - stroke / 2)
      val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = EG.surface.toArgb() }
      canvas.drawRoundRect(rect, height / 2f, height / 2f, fill)
      fill.style = Paint.Style.STROKE
      fill.strokeWidth = stroke
      fill.color = EG.errorLine.toArgb()
      canvas.drawRoundRect(rect, height / 2f, height / 2f, fill)
      canvas.drawText(text, width / 2f, height / 2f - (paint.descent() + paint.ascent()) / 2, paint)
    }
  }

  private fun textPaint(size: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color
    textSize = size
    textAlign = Paint.Align.CENTER
  }
}
