package com.ysj.evergarden.ui.garden

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.app.AppSession
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGCapsuleButton
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.garden.Garden
import com.ysj.evergarden.garden.GardenApi
import com.ysj.evergarden.garden.GardenArt
import com.ysj.evergarden.garden.UserGardenObject
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.ui.GardenCollectionKey
import com.ysj.evergarden.ui.GardenObjectDetailKey
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.NotificationListKey
import com.ysj.evergarden.ui.TravelMapKey
import com.ysj.evergarden.ui.notification.NotificationBellButton
import com.ysj.evergarden.ui.tabs.GardenTab
import com.ysj.evergarden.ui.tabs.TabRequests
import kotlinx.coroutines.launch

/**
 * 정원 화면 상태 (iOS `GardenModel`, GARDEN-01)
 * - 정원 탭에 들어올 때마다 새로 받아요 (지역 인증으로 식물이 바뀌었을 수 있어서)
 * - 이미 받은 게 있으면 다시 받는 동안에도 그대로 보여 줘요
 * - 식물 하나를 누르면 골라 두고, 다시 누르면 풀어요
 */
class GardenViewModel : ViewModel() {
  enum class Phase { LOADING, LOADED, FAILED }

  var phase by mutableStateOf(Phase.LOADING)
    private set
  var garden by mutableStateOf<Garden?>(null)
    private set
  var error by mutableStateOf<ApiError?>(null)
    private set
  /** 고른 식물 (정보 카드) */
  var selectedId by mutableStateOf<Long?>(null)

  val objects: List<UserGardenObject> get() = garden?.objects.orEmpty()
  val selected: UserGardenObject? get() = selectedId?.let { id -> objects.firstOrNull { it.userGardenObjectId == id } }

  /** 자리 번호 (1부터, 해금 순서) */
  fun slotNumber(plant: UserGardenObject): Int? =
    objects.indexOfFirst { it.userGardenObjectId == plant.userGardenObjectId }.takeIf { it >= 0 }?.plus(1)

  fun toggle(plant: UserGardenObject) {
    selectedId = if (selectedId == plant.userGardenObjectId) null else plant.userGardenObjectId
  }

  suspend fun load() {
    if (garden == null) phase = Phase.LOADING
    try {
      garden = Api.client.data(GardenApi.garden())
      error = null
      phase = Phase.LOADED
      // 고른 식물이 사라졌으면 풀어요
      if (selectedId != null && selected == null) selectedId = null
    } catch (e: ApiError) {
      // 이미 보여 주던 정원이 있으면 그대로 둬요
      if (garden == null) {
        error = e
        phase = Phase.FAILED
      }
    }
  }

  fun retry() { viewModelScope.launch { load() } }
}

/** 탭 바 위로 띄우는 거리 (타임캡슐 '+ 캡슐 묻기'와 같은 높이) */
private val BOTTOM_INSET = 116.dp

/**
 * 정원 탭 (iOS `GardenView`, GARDEN-01) — 디자인 캔버스 '정원 (자동 배치)' · '빈 정원 (첫 방문)'
 * - 화단 배경 위 정해진 16자리에, 해금한 순서대로 1번 자리부터 식물을 심어요(ADR-066)
 * - 위: '○○의 정원' · 식물 수 · 알림 종
 * - 식물을 누르면 위에 정보 카드(이름 · 지역 전용 · 성장 단계 · 해금일 · 자리 번호), 다시 누르면 닫혀요
 * - 아직 식물이 없으면 '아직 정원이 비어 있어요' 카드 → '첫 지역 인증하기'
 * - '여행 지도' 칩 · '지역 인증하고 키우기' 버튼 → 여행 지도(지역 인증). 돌아오면 정원을 다시 받아요
 * - '도감' 칩 → 정원 도감, 정보 카드 '자세히 보기' → 식물 상세. 상세의 '정원에서 보기'는 정원으로 돌아와 그 식물을 골라 둬요
 */
@Composable
fun GardenScreen() {
  val viewModel: GardenViewModel = viewModel()
  val backStack = LocalBackStack.current
  val profile by AppSession.profile.collectAsState()

  // 탭에 들어올 때마다 (지도 · 상세에서 돌아와도) 새로
  LaunchedEffect(viewModel) { viewModel.load() }
  LaunchedEffect(Unit) { RegionCatalog.shared.loadIfNeeded() }
  // 식물 상세 '정원에서 보기'
  LaunchedEffect(Unit) {
    GardenRequests.select.collect { id ->
      if (id != null) {
        viewModel.selectedId = id
        GardenRequests.select.value = null
      }
    }
  }

  Box(Modifier.fillMaxSize()) {
    GardenBed(viewModel.objects, viewModel.selectedId) { viewModel.toggle(it) }

    Column(
      Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(horizontal = 16.dp)
        .padding(top = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Header(profile?.nickname ?: "나", viewModel.objects.size.takeIf { viewModel.phase == GardenViewModel.Phase.LOADED }) {
        backStack.add(NotificationListKey)
      }
      if (viewModel.phase == GardenViewModel.Phase.LOADED) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          GardenChip("여행 지도", R.drawable.ic_map) { backStack.add(TravelMapKey) }
          GardenChip("도감", R.drawable.ic_book) { backStack.add(GardenCollectionKey) }
        }
      }
      // 고른 식물 (닫히는 동안에도 마지막 식물을 그려요)
      var shown by remember { mutableStateOf<UserGardenObject?>(null) }
      viewModel.selected?.let { shown = it }
      AnimatedVisibility(
        visible = viewModel.selected != null,
        enter = slideInVertically { -it / 3 } + fadeIn(),
        exit = slideOutVertically { -it / 3 } + fadeOut(),
      ) {
        shown?.let { plant ->
          InfoCard(plant, viewModel.slotNumber(plant)) { backStack.add(GardenObjectDetailKey(plant)) }
        }
      }
    }

    when (viewModel.phase) {
      GardenViewModel.Phase.LOADING -> EGLoadingView(Modifier.align(Alignment.Center))
      GardenViewModel.Phase.FAILED -> viewModel.error?.let { error ->
        EGErrorStateView(
          error,
          Modifier
            .align(Alignment.Center)
            .padding(horizontal = 16.dp)
            .background(EG.surface, RoundedCornerShape(22.dp))
            .border(2.dp, EG.outline, RoundedCornerShape(22.dp))
            .padding(20.dp),
          retry = viewModel::retry,
        )
      }
      GardenViewModel.Phase.LOADED -> Box(Modifier.align(Alignment.BottomCenter).padding(bottom = BOTTOM_INSET)) {
        if (viewModel.objects.isEmpty()) {
          EmptyCard(
            onVerify = { backStack.add(TravelMapKey) },
            onPlan = { TabRequests.select(GardenTab.PLANNER) },
          )
        } else {
          Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.CenterEnd) {
            EGCapsuleButton(
              onClick = { backStack.add(TravelMapKey) },
              fill = EG.buttonPrimary,
              contentColor = EG.textTitle,
              height = 52.dp,
              horizontalPadding = 20.dp,
              textStyle = EGFont.display(18.sp),
            ) {
              EGIcon(R.drawable.ic_scope, tint = EG.textTitle, size = 20.dp)
              Text("지역 인증하고 키우기", modifier = Modifier.padding(start = 6.dp))
            }
          }
        }
      }
    }
  }
}

// 머리

@Composable
private fun Header(nickname: String, plantCount: Int?, onBell: () -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    val shape = RoundedCornerShape(18.dp)
    Row(
      Modifier
        .weight(1f)
        .background(EG.surface.copy(alpha = 0.94f), shape)
        .border(2.dp, EG.outline, shape)
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        "${nickname}의 정원",
        style = EGFont.display(18.sp),
        color = EG.textBody,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).semantics { heading() },
      )
      if (plantCount != null) {
        Text(
          "식물 $plantCount",
          style = EGFont.body(13.sp, FontWeight.Bold),
          color = EG.greenText,
          modifier = Modifier
            .background(EG.greenTint, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics { contentDescription = "식물 ${plantCount}개" },
        )
      }
    }
    NotificationBellButton(onBell)
  }
}

@Composable
private fun GardenChip(title: String, icon: Int, onClick: () -> Unit) {
  EGCapsuleButton(
    onClick = onClick,
    fill = EG.surface,
    contentColor = EG.textBody,
    height = 40.dp,
    shadowDepth = 3.dp,
    horizontalPadding = 14.dp,
    textStyle = EGFont.body(14.sp, FontWeight.Bold),
  ) {
    EGIcon(icon, tint = EG.textBody, size = 18.dp)
    Text(title, modifier = Modifier.padding(start = 6.dp))
  }
}

// 고른 식물

@Composable
private fun InfoCard(plant: UserGardenObject, slot: Int?, onDetail: () -> Unit) {
  val info = plant.gardenObject
  val growth = if (plant.isFullyGrown) "다 자랐어요" else "성장 ${plant.stage} / ${info.maxStage}단계"
  val slotText = slot?.let { " ${it}번 자리에" }.orEmpty()
  val shape = RoundedCornerShape(18.dp)
  Column(
    Modifier
      .fillMaxWidth()
      .shadow(10.dp, shape, ambientColor = GardenColor.shadow, spotColor = GardenColor.shadow)
      .background(EG.surface, shape)
      .border(2.dp, EG.outline, shape)
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(info.name, style = EGFont.display(20.sp), color = EG.textBody, modifier = Modifier.weight(1f))
      info.region?.let { region ->
        Text(
          "${RegionCatalog.shortName(region.name)} 전용",
          style = EGFont.body(12.sp, FontWeight.Bold),
          color = EG.textTitle,
          modifier = Modifier.background(GardenColor.regionTag, CircleShape).padding(horizontal = 10.dp, vertical = 3.dp),
        )
      }
    }
    Text(
      "$growth · ${GardenDates.day(plant.unlockedAt)}에 해금해서$slotText 자동으로 심겼어요",
      style = EGFont.body(13.sp).copy(lineHeight = 19.sp),
      color = GardenColor.brownText,
    )
    Row(
      Modifier
        .align(Alignment.End)
        .clickable(role = Role.Button, onClick = onDetail)
        .padding(vertical = 2.dp)
        .semantics(mergeDescendants = true) { contentDescription = "${info.name} 자세히 보기" },
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("자세히 보기", style = EGFont.body(13.sp, FontWeight.Bold), color = GardenColor.link)
      EGIcon(R.drawable.ic_chevron_right, tint = GardenColor.link, size = 14.dp)
    }
  }
}

// 빈 정원

@Composable
private fun EmptyCard(onVerify: () -> Unit, onPlan: () -> Unit) {
  val shape = RoundedCornerShape(22.dp)
  Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
    Column(
      Modifier
        .fillMaxWidth()
        .shadow(10.dp, shape, ambientColor = GardenColor.shadow, spotColor = GardenColor.shadow)
        .background(EG.surface, shape)
        .border(2.dp, EG.outline, shape)
        .padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("아직 정원이 비어 있어요", style = EGFont.display(24.sp), color = EG.textBody, modifier = Modifier.semantics { heading() })
      Text(
        "여행지에서 지역 인증을 하면 그 지역의 첫 식물이 정원에 심어져요. 다시 방문하면 식물이 자라요.",
        style = EGFont.body(14.sp).copy(lineHeight = 22.sp),
        color = GardenColor.brownText,
      )
      EGCapsuleButton(
        onClick = onVerify,
        fill = EG.buttonPrimary,
        contentColor = EG.textTitle,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        height = 54.dp,
        textStyle = EGFont.display(19.sp),
      ) { Text("첫 지역 인증하기") }
      Text(
        "먼저 여행 계획 세우기",
        style = EGFont.body(14.sp, FontWeight.Bold),
        color = GardenColor.link,
        modifier = Modifier
          .align(Alignment.CenterHorizontally)
          .clickable(role = Role.Button, onClick = onPlan)
          .padding(10.dp),
      )
    }
    PixelImage(
      R.drawable.mascot_fairy,
      Modifier
        .align(Alignment.TopEnd)
        .offset(x = (-14).dp, y = (-58).dp)
        .width(72.dp),
    )
  }
}

// 화단

/** 디자인 캔버스 크기 — 자리 좌표가 이 기준이에요 */
private const val CANVAS_W = 390f
private const val CANVAS_H = 844f

/** 식물 그림 크기 (32px 픽셀아트를 3배) */
private const val PLANT_SIZE = 96f

/**
 * 자리 16개 — 식물 그림의 아래 가운데가 닿는 점. 1번부터 해금 순서대로 채워요(ADR-066)
 * 디자인 캔버스 '정원 (자동 배치)'의 SLOTS 그대로
 */
private val SLOTS = listOf(
  160f to 532f, 230f to 592f, 250f to 532f, 140f to 592f, 70f to 532f, 320f to 592f, 230f to 472f, 160f to 652f,
  340f to 532f, 50f to 592f, 140f to 472f, 250f to 652f, 320f to 472f, 70f to 652f, 50f to 472f, 340f to 652f,
)

/** 배경 화단과 자동 배치된 식물. 디자인 캔버스(390×844) 좌표를 화면에 채운 비율대로 옮겨요 (넘치는 쪽은 가운데 기준으로 잘림) */
@Composable
private fun GardenBed(objects: List<UserGardenObject>, selectedId: Long?, onPick: (UserGardenObject) -> Unit) {
  BoxWithConstraints(Modifier.fillMaxSize().background(GardenColor.grass)) {
    val density = LocalDensity.current
    val width = with(density) { maxWidth.toPx() }
    val height = with(density) { maxHeight.toPx() }
    val scale = maxOf(width / CANVAS_W, height / CANVAS_H)
    val originX = (width - CANVAS_W * scale) / 2
    val originY = (height - CANVAS_H * scale) / 2
    fun Float.asDp(): Dp = with(density) { this@asDp.toDp() }

    PixelImage(
      R.drawable.garden_bg,
      Modifier
        .offset(originX.asDp(), originY.asDp())
        .requiredSize((CANVAS_W * scale).asDp(), (CANVAS_H * scale).asDp())
        .semantics { contentDescription = "여행하며 모은 식물들이 자라는 정원" },
      contentScale = ContentScale.FillBounds,
    )

    // 자리를 넘는 식물(공통 오브젝트가 생기면)은 아직 그리지 않아요(ADR-066). 아래 자리일수록 앞에 오도록 y 순서로
    val placed = objects.zip(SLOTS).mapIndexed { index, (plant, point) -> Triple(plant, index + 1, point) }
    placed.sortedBy { it.third.second }.forEach { (plant, number, point) ->
      val size = PLANT_SIZE * scale
      PlantSpot(
        plant,
        number,
        selected = plant.userGardenObjectId == selectedId,
        modifier = Modifier
          .offset((originX + point.first * scale - size / 2).asDp(), (originY + (point.second - PLANT_SIZE) * scale).asDp())
          .requiredSize(size.asDp()),
      ) { onPick(plant) }
    }
  }
}

@Composable
private fun PlantSpot(plant: UserGardenObject, number: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  Box(
    modifier
      .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
      .semantics {
        contentDescription = "${number}번 자리, ${plant.gardenObject.name}, ${plant.stage}단계"
        this.selected = selected
      },
    contentAlignment = Alignment.BottomCenter,
  ) {
    if (selected) {
      // 고른 식물 발밑의 점선 동그라미
      Canvas(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(26.dp).offset(y = 6.dp)) {
        val stroke = 3.dp.toPx()
        drawOval(
          color = GardenColor.cream,
          topLeft = Offset(stroke / 2, stroke / 2),
          size = Size(size.width - stroke, size.height - stroke),
          style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
        )
      }
    }
    PixelImage(
      GardenArt.image(plant.gardenObject.name, plant.stage),
      Modifier.fillMaxSize().offset(y = if (pressed) 2.dp else 0.dp),
    )
  }
}
