package com.ysj.evergarden.ui.capsule

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.label.LabelOptions
import com.kakao.vectormap.label.LabelStyle
import com.kakao.vectormap.label.LabelStyles
import com.kakao.vectormap.shape.DotPoints
import com.kakao.vectormap.shape.PolygonOptions
import com.kakao.vectormap.shape.PolygonStyle
import com.ysj.evergarden.R
import com.ysj.evergarden.capsule.CapsulePlace
import com.ysj.evergarden.capsule.CapsuleText
import com.ysj.evergarden.capsule.CurrentLocation
import com.ysj.evergarden.capsule.LocalPlace
import com.ysj.evergarden.capsule.TimeCapsuleApi
import com.ysj.evergarden.capsule.rememberLocationRequester
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGSearchField
import com.ysj.evergarden.designsystem.EGTextField
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.ui.planner.KakaoMapBox
import com.ysj.evergarden.ui.planner.circleCorners
import com.ysj.evergarden.ui.planner.fit
import kotlinx.coroutines.launch

/**
 * 타임캡슐이 열릴 장소 고르기 (iOS `CapsulePlacePicker`, TC-01 · TC-04)
 * - 이름 · 주소로 찾기(GET /places/local-search, 카카오맵과 같은 결과 — 아파트 · 학교 · 가게까지) → 고르면 지도에 핀과 반경
 * - 지도를 눌러 핀을 옮기거나 '지금 위치로'
 * - 이름은 고친 그대로 저장돼요(placeName, 60자). 비워 두면 '정해 둔 장소'로 보여요
 * 만들기 화면 위를 덮어요 (뒤로 가기로 닫혀요)
 */
@Composable
fun CapsulePlacePicker(initial: CapsulePlace?, radius: Int, onPick: (CapsulePlace) -> Unit, onDismiss: () -> Unit) {
  val scope = rememberCoroutineScope()
  val focus = LocalFocusManager.current
  val requester = rememberLocationRequester()
  var place by remember { mutableStateOf(initial) }
  var keyword by remember { mutableStateOf("") }
  var results by remember { mutableStateOf<List<LocalPlace>>(emptyList()) }
  var searching by remember { mutableStateOf(false) }
  var searchMessage by remember { mutableStateOf<String?>(null) }
  var locating by remember { mutableStateOf(false) }
  /** 카메라를 옮겨 달라는 요청 (고르기 · 지금 위치) */
  var cameraTarget by remember { mutableStateOf(initial?.let { it.lat to it.lng }) }

  BackHandler(onBack = onDismiss)

  fun search() {
    val text = keyword.trim()
    if (text.isEmpty()) return
    focus.clearFocus()
    scope.launch {
      searching = true
      searchMessage = null
      try {
        // 이미 고른 곳이 있으면 그 근처를 먼저
        val found = Api.client.data(TimeCapsuleApi.searchLocalPlaces(text.take(50), place?.let { it.lat to it.lng }))
        results = found
        if (found.isEmpty()) searchMessage = "'$text'(으)로 찾은 장소가 없어요. 지도를 눌러 직접 골라도 돼요."
      } catch (e: ApiError) {
        searchMessage = e.userMessage
      } finally {
        searching = false
      }
    }
  }

  fun pick(result: LocalPlace) {
    place = CapsulePlace(result.lat, result.lng, result.name.take(TimeCapsuleCreateViewModel.TITLE_LIMIT))
    results = emptyList()
    searchMessage = null
    keyword = ""
    focus.clearFocus()
    cameraTarget = result.lat to result.lng
  }

  fun useCurrentLocation() {
    scope.launch {
      locating = true
      try {
        val here = requester.fetch()
        place = CapsulePlace(here.latitude, here.longitude, place?.name)
        cameraTarget = here.latitude to here.longitude
      } catch (e: CurrentLocation.LocationException) {
        searchMessage = if (e.failure == CurrentLocation.Failure.DENIED) {
          "위치 권한이 꺼져 있어요. 설정에서 위치 접근을 허용하거나 장소를 찾아 골라 주세요."
        } else {
          "지금 위치를 못 찾았어요. 장소를 찾거나 지도를 눌러 골라 주세요."
        }
      } finally {
        locating = false
      }
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(EG.background)
      // 아래 만들기 화면을 못 누르게
      .clickable(remember { MutableInteractionSource() }, indication = null) {}
      .windowInsetsPadding(WindowInsets.statusBars)
      .windowInsetsPadding(WindowInsets.navigationBars)
      .imePadding(),
  ) {
    Column(Modifier.fillMaxSize()) {
      Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp)) {
        Text(
          "닫기",
          style = EGFont.body(16.sp),
          color = EG.textBody,
          modifier = Modifier
            .align(Alignment.CenterStart)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onDismiss)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        )
        Text(
          "열릴 장소",
          style = EGFont.body(17.sp, FontWeight.Bold),
          color = EG.textTitle,
          modifier = Modifier.align(Alignment.Center).semantics { heading() },
        )
      }
      EGSearchField(
        value = keyword,
        onValueChange = {
          keyword = it
          if (it.isEmpty()) {
            results = emptyList()
            searchMessage = null
          }
        },
        placeholder = "장소 이름이나 주소로 찾기",
        onSubmit = ::search,
        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp),
      )
      if (searching || results.isNotEmpty() || searchMessage != null) {
        ResultList(searching, searchMessage, results, ::pick, Modifier.weight(1f))
      } else {
        PickerMap(place, radius, cameraTarget, locating, Modifier.weight(1f), ::useCurrentLocation) { lat, lng ->
          place = CapsulePlace(lat, lng, place?.name)
        }
        Text(
          if (place == null) "장소를 찾거나 지도를 눌러 핀을 꽂아 주세요."
          else "지도를 누르면 핀을 옮길 수 있어요. 반경 ${CapsuleText.meters(radius.toDouble())} 안에서 열려요.",
          style = EGFont.body(12.sp),
          color = EG.textSecondary,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        )
        place?.let { current ->
          EGTextField(
            label = "이 장소를 뭐라고 부를까요?",
            value = current.name.orEmpty(),
            onValueChange = { place = current.copy(name = it) },
            placeholder = "예) 해운대해수욕장",
            maxLength = TimeCapsuleCreateViewModel.TITLE_LIMIT,
            modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
          )
        }
        EGButton(
          "이 장소로 정하기",
          onClick = {
            place?.let(onPick)
            onDismiss()
          },
          enabled = place != null,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp),
        )
      }
    }
  }
}

@Composable
private fun ResultList(
  searching: Boolean,
  message: String?,
  results: List<LocalPlace>,
  pick: (LocalPlace) -> Unit,
  modifier: Modifier,
) {
  LazyColumn(modifier.fillMaxWidth()) {
    when {
      searching -> item {
        Box(Modifier.fillMaxWidth().padding(top = 30.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(Modifier.size(24.dp), color = EG.textSecondary, strokeWidth = 3.dp)
        }
      }
      message != null -> item {
        Text(message, style = EGFont.body(14.sp), color = EG.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(30.dp))
      }
    }
    if (!searching) {
      items(results, key = { "${it.name}|${it.lat}|${it.lng}" }) { result ->
        Row(
          Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { pick(result) }
            .padding(horizontal = 20.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          EGIcon(R.drawable.ic_pin, tint = CapsuleColor.wax, size = 22.dp)
          Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
              Text(result.name, style = EGFont.body(15.sp, FontWeight.Bold), color = EG.textTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
              result.category?.let { Text(it, style = EGFont.body(11.sp), color = EG.textSecondary, maxLines = 1) }
            }
            Text(result.address, style = EGFont.body(12.sp), color = EG.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
        HorizontalDivider(Modifier.padding(start = 54.dp), color = EG.divider)
      }
    }
  }
}

@Composable
private fun PickerMap(
  place: CapsulePlace?,
  radius: Int,
  cameraTarget: Pair<Double, Double>?,
  locating: Boolean,
  modifier: Modifier,
  useCurrentLocation: () -> Unit,
  onTap: (Double, Double) -> Unit,
) {
  val density = LocalDensity.current.density
  val pin = remember(density) { pinBitmap(density) }
  val shape = RoundedCornerShape(18.dp)
  Box(
    modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
      .clip(shape)
      .border(2.dp, EG.outline, shape)
      .semantics { contentDescription = place?.let { "열릴 장소 지도, ${it.name ?: "고른 곳"}" } ?: "열릴 장소 지도, 아직 고르지 않았어요" },
  ) {
    KakaoMapBox(Modifier.fillMaxSize()) { map ->
      LaunchedEffect(map) {
        map?.setOnMapClickListener { _, position, _, _ -> onTap(position.latitude, position.longitude) }
        // 처음엔 서울시청 근처 (고른 장소가 있으면 거기)
        if (map != null && cameraTarget == null) map.fit(circleCorners(37.5665, 126.9780, radius * 3.0), 0)
      }
      LaunchedEffect(map, cameraTarget) {
        val target = cameraTarget
        if (map != null && target != null) map.fit(circleCorners(target.first, target.second, radius * 3.0), 0)
      }
      LaunchedEffect(map, place?.lat, place?.lng, radius) {
        if (map != null) draw(map, place, radius, pin, density)
      }
    }
    Row(
      Modifier
        .align(Alignment.BottomEnd)
        .padding(10.dp)
        .height(36.dp)
        .clip(CircleShape)
        .background(EG.surface)
        .border(2.dp, EG.outline, CircleShape)
        .clickable(enabled = !locating, role = Role.Button, onClick = useCurrentLocation)
        .padding(horizontal = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      EGIcon(R.drawable.ic_location, tint = EG.textTitle, size = 14.dp)
      Text(if (locating) "찾는 중…" else "지금 위치로", style = EGFont.body(13.sp, FontWeight.Bold), color = EG.textTitle)
    }
  }
  Spacer(Modifier.height(0.dp))
}

/** 반경 원 + 핀 */
private fun draw(map: KakaoMap, place: CapsulePlace?, radius: Int, pin: Bitmap, density: Float) {
  val shapes = map.shapeManager?.layer
  val labels = map.labelManager?.layer
  shapes?.removeAll()
  labels?.removeAll()
  if (place == null) return
  val center = LatLng.from(place.lat, place.lng)
  shapes?.addPolygon(
    PolygonOptions.from(
      DotPoints.fromCircle(center, radius.toFloat()),
      PolygonStyle.from(CapsuleColor.pink.copy(alpha = 0.3f).toArgb(), 2 * density, CapsuleColor.wax.toArgb()),
    ),
  )
  labels?.addLabel(
    LabelOptions.from(center).setStyles(LabelStyles.from(LabelStyle.from(pin).setAnchorPoint(0.5f, 0.5f))).setRank(1000L),
  )
}

/** 봉랍 색 동그라미 핀 */
private fun pinBitmap(density: Float): Bitmap {
  val size = (26 * density).toInt()
  val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)
  val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  val r = size / 2f
  paint.color = EG.outline.toArgb()
  canvas.drawCircle(r, r, r, paint)
  paint.color = android.graphics.Color.WHITE
  canvas.drawCircle(r, r, r - 2 * density, paint)
  paint.color = CapsuleColor.wax.toArgb()
  canvas.drawCircle(r, r, r - 5 * density, paint)
  return bitmap
}
