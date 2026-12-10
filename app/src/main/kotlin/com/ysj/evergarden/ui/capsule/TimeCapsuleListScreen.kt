package com.ysj.evergarden.ui.capsule

import com.ysj.evergarden.ui.tabs.tabBarInset
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.SubcomposeAsyncImage
import com.ysj.evergarden.R
import com.ysj.evergarden.capsule.CapsuleText
import com.ysj.evergarden.capsule.CapsuleUnlockType
import com.ysj.evergarden.capsule.CapsuleUnlockWatcher
import com.ysj.evergarden.capsule.TimeCapsuleApi
import com.ysj.evergarden.capsule.TimeCapsuleStatus
import com.ysj.evergarden.capsule.TimeCapsuleSummary
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGCapsuleButton
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiRequest
import com.ysj.evergarden.network.CursorMeta
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.TimeCapsuleCreateKey
import com.ysj.evergarden.ui.TimeCapsuleDetailKey
import kotlinx.coroutines.launch

/**
 * 타임캡슐 목록 상태 (iOS `TimeCapsuleListModel`, TC-02 · TC-06)
 * - '봉인된 캡슐': GET /time-capsules 중 아직 안 연 것. 열 수 있는 것을 맨 위로
 * - '열어본 기록': GET /time-capsules/opened (최근에 연 순)
 * - '보낸 캡슐': GET /time-capsules/sent — 내가 다른 사람에게 보낸 것
 * - 탭에 들어올 때마다 새로 받아요 (날짜가 지나 열 수 있게 됐을 수 있어서). 캡슐은 많지 않아 끝까지 다 받아요
 */
class TimeCapsuleListViewModel : ViewModel() {
  enum class Phase { LOADING, LOADED, FAILED }

  var tab by mutableStateOf(CapsuleListTab.SEALED)
  var phase by mutableStateOf(Phase.LOADING)
    private set
  var error by mutableStateOf<ApiError?>(null)
    private set
  var isRefreshing by mutableStateOf(false)
    private set
  /** 아직 안 연 캡슐 (열 수 있는 것 먼저) */
  var waiting by mutableStateOf<List<TimeCapsuleSummary>>(emptyList())
    private set
  var opened by mutableStateOf<List<TimeCapsuleSummary>>(emptyList())
    private set
  var sent by mutableStateOf<List<TimeCapsuleSummary>>(emptyList())
    private set

  private var loaded = false

  val items: List<TimeCapsuleSummary>
    get() = when (tab) {
      CapsuleListTab.SEALED -> waiting
      CapsuleListTab.OPENED -> opened
      CapsuleListTab.SENT -> sent
    }

  val unlockableCount get() = waiting.count { it.status == TimeCapsuleStatus.UNLOCKABLE }

  /** 열 수 있는 것이 하나뿐이면 띠를 누를 때 바로 그 캡슐로 */
  val firstUnlockable get() = waiting.firstOrNull { it.status == TimeCapsuleStatus.UNLOCKABLE }

  suspend fun load() {
    if (!loaded) phase = Phase.LOADING
    try {
      val capsules = fetchAll { TimeCapsuleApi.capsules(it) }
      val openedCapsules = fetchAll { TimeCapsuleApi.opened(it) }
      val sentCapsules = fetchAll { TimeCapsuleApi.sent(it) }
      val notOpened = capsules.filter { it.status != TimeCapsuleStatus.OPENED }
      // 열 수 있는 것 먼저, 나머지는 서버 순서(최신순) 그대로
      waiting = notOpened.filter { it.status == TimeCapsuleStatus.UNLOCKABLE } + notOpened.filter { it.status == TimeCapsuleStatus.SEALED }
      opened = openedCapsules
      sent = sentCapsules
      loaded = true
      error = null
      phase = Phase.LOADED
    } catch (e: ApiError) {
      if (!loaded) {
        error = e
        phase = Phase.FAILED
      }
    }
  }

  fun refresh() {
    viewModelScope.launch {
      isRefreshing = true
      load()
      isRefreshing = false
    }
  }

  fun retry() { viewModelScope.launch { load() } }

  private suspend fun fetchAll(request: (String?) -> ApiRequest<List<TimeCapsuleSummary>, CursorMeta>): List<TimeCapsuleSummary> {
    val all = mutableListOf<TimeCapsuleSummary>()
    var cursor: String? = null
    repeat(MAX_PAGES) {
      val page = Api.client.cursorPage(request(cursor))
      val known = all.map { it.capsuleId }.toSet()
      all += page.items.filterNot { it.capsuleId in known }
      val next = page.meta.nextCursor
      if (!page.meta.hasNext || next == null) return all
      cursor = next
    }
    return all
  }

  private companion object {
    const val MAX_PAGES = 10
  }
}

// 글자 · 등불과 겹치지 않는 자리 (제목 오른쪽, 설명 아래)
private val listStars = listOf(
  SkyStar(172f / 390, 50.dp, 4.dp, false), SkyStar(226f / 390, 70.dp, 6.dp, false), SkyStar(262f / 390, 132.dp, 4.dp, true),
  SkyStar(40f / 390, 168.dp, 4.dp, true), SkyStar(190f / 390, 166.dp, 4.dp, false), SkyStar(360f / 390, 172.dp, 6.dp, false),
)

/** 밤하늘 최소 높이 (화면 맨 위부터). 글자가 커지면 그만큼 더 길어져요 */
private val SKY_HEIGHT = 190.dp

/** 등불 원본 그림의 가로 픽셀 수 */
private const val LANTERN_PX = 78

/** 등불 최대 너비 · 오른쪽 여백. 제목 · 설명은 이만큼 오른쪽을 비워 둬요 */
private val LANTERN_MAX = 66.dp
private val LANTERN_END = 28.dp

/**
 * 등불 — 픽셀 그림이라 원본을 2배 · 3배처럼 딱 떨어지는 배율로만 키워요.
 * (3.5배처럼 어중간하면 어떤 픽셀은 3칸, 어떤 픽셀은 4칸이 되어 테두리가 깨져 보여요)
 */
@Composable
private fun Lantern(modifier: Modifier = Modifier) {
  val density = LocalDensity.current
  // 내림 — 어떤 폰에서도 LANTERN_MAX를 넘지 않아서 설명 글자와 겹치지 않아요
  val scale = with(density) { (LANTERN_MAX.toPx() / LANTERN_PX).toInt().coerceAtLeast(1) }
  Image(
    ImageBitmap.imageResource(R.drawable.capsule_lantern),
    contentDescription = null,
    filterQuality = FilterQuality.None,
    contentScale = ContentScale.FillWidth,
    modifier = modifier.width(with(density) { (LANTERN_PX * scale).toDp() }),
  )
}

/**
 * 타임캡슐 탭 (iOS `TimeCapsuleListView`, TC-02 · TC-06)
 * - 위: 밤하늘 · '타임캡슐' · 등불. 열 수 있는 캡슐이 있으면 '지금 열 수 있는 캡슐이 n개 있어요' 띠
 * - '봉인된 캡슐 / 열어본 기록 / 보낸 캡슐' 탭 → 카드를 누르면 상세
 * - 오른쪽 아래 '+ 캡슐 묻기' → 만들기
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeCapsuleListScreen() {
  val viewModel: TimeCapsuleListViewModel = viewModel()
  val backStack = LocalBackStack.current
  // 탭에 들어올 때마다 (상세에서 돌아와도) 새로
  LaunchedEffect(viewModel) { viewModel.load() }
  // 상세에서 '열어본 기록 보기' 같은 탭 요청
  LaunchedEffect(Unit) {
    CapsuleListRequests.tab.collect { tab ->
      if (tab != null) {
        viewModel.tab = tab
        CapsuleListRequests.tab.value = null
      }
    }
  }
  // 앱을 켤 때 위치 캡슐이 새로 열렸으면 목록도 다시
  LaunchedEffect(Unit) {
    var first = true
    CapsuleUnlockWatcher.revision.collect {
      if (!first) viewModel.load()
      first = false
    }
  }

  fun openDetail(id: Long) = backStack.add(TimeCapsuleDetailKey(id))

  // 밤하늘이 상태 표시줄 뒤에 있는 동안만 밝은 글자
  val scroll = rememberScrollState()
  val density = LocalDensity.current
  val skyBehindStatusBar by remember { derivedStateOf { scroll.value < with(density) { (SKY_HEIGHT - 40.dp).toPx() } } }
  LightStatusBarIcons(skyBehindStatusBar)

  Box(Modifier.fillMaxSize().egPixelBackground(EGPattern.CAPSULE)) {
    PullToRefreshBox(viewModel.isRefreshing, viewModel::refresh, Modifier.fillMaxSize()) {
      Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        // 화면 맨 위(상태 표시줄 뒤)부터 밤하늘 — 띠가 있으면 그만큼 더 길어져요
        Box(Modifier.fillMaxWidth().heightIn(min = SKY_HEIGHT).clipToBounds()) {
          NightSky(listStars, Modifier.matchParentSize())
          Lantern(
            Modifier
              .align(Alignment.TopEnd)
              .windowInsetsPadding(WindowInsets.statusBars)
              .padding(end = LANTERN_END, top = 14.dp),
          )
          Column(
            Modifier
              .fillMaxWidth()
              .windowInsetsPadding(WindowInsets.statusBars)
              .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 22.dp),
          ) {
            // 등불 자리(오른쪽 여백 20dp 바깥 부분 + 8dp 틈)만큼 글자 칸을 좁혀요
            Header(Modifier.padding(end = LANTERN_MAX + LANTERN_END - 20.dp + 8.dp))
            if (viewModel.phase == TimeCapsuleListViewModel.Phase.LOADED && viewModel.unlockableCount > 0) {
              Spacer(Modifier.height(18.dp))
              UnlockableBanner(viewModel.unlockableCount) {
                val first = viewModel.firstUnlockable
                if (viewModel.unlockableCount == 1 && first != null) openDetail(first.capsuleId) else viewModel.tab = CapsuleListTab.SEALED
              }
            }
          }
        }
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = tabBarInset(86.dp))) {
          Tabs(viewModel.tab) { viewModel.tab = it }
          Spacer(Modifier.height(16.dp))
          when (viewModel.phase) {
            TimeCapsuleListViewModel.Phase.LOADING -> EGLoadingView(Modifier.padding(top = 60.dp).height(80.dp))
            TimeCapsuleListViewModel.Phase.FAILED -> viewModel.error?.let { error ->
              EGErrorStateView(
                error,
                Modifier
                  .fillMaxWidth()
                  .background(EG.surface, RoundedCornerShape(22.dp))
                  .border(2.dp, EG.outline, RoundedCornerShape(22.dp))
                  .padding(20.dp),
                retry = viewModel::retry,
              )
            }
            TimeCapsuleListViewModel.Phase.LOADED ->
              if (viewModel.items.isEmpty()) {
                Empty(viewModel.tab)
              } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                  viewModel.items.forEach { capsule ->
                    CapsuleRow(capsule, isSent = viewModel.tab == CapsuleListTab.SENT) { openDetail(capsule.capsuleId) }
                  }
                }
              }
          }
        }
      }
    }

    // '+ 캡슐 묻기' — 탭 바 위 오른쪽에 떠 있어요
    EGCapsuleButton(
      onClick = { backStack.add(TimeCapsuleCreateKey(null)) },
      fill = CapsuleColor.pink,
      contentColor = CapsuleColor.ink,
      height = 52.dp,
      shadowDepth = 4.dp,
      horizontalPadding = 20.dp,
      textStyle = EGFont.display(18.sp),
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 20.dp, bottom = tabBarInset(14.dp))
        .semantics { contentDescription = "캡슐 묻기" },
    ) { Text("+ 캡슐 묻기") }
  }
}

@Composable
private fun Header(modifier: Modifier = Modifier) {
  Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text("타임캡슐", style = EGFont.display(32.sp), color = CapsuleColor.skyText, modifier = Modifier.semantics { heading() })
    Text(
      "날짜가 되거나 그 장소에 가면\n미래의 나 · 소중한 사람에게 열려요",
      style = EGFont.body(14.sp).copy(lineHeight = 22.sp),
      color = CapsuleColor.skySubtext,
    )
  }
}

@Composable
private fun UnlockableBanner(count: Int, onClick: () -> Unit) {
  val shape = RoundedCornerShape(18.dp)
  Box(Modifier.fillMaxWidth()) {
    Box(Modifier.matchParentSize().padding(top = 4.dp).background(EG.outline, shape))
    Row(
      Modifier
        .fillMaxWidth()
        .padding(bottom = 4.dp)
        .background(Color(0xFFFFF1C9), shape)
        .border(2.dp, EG.outline, shape)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 12.dp)
        .semantics(mergeDescendants = true) {},
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(20.dp).background(CapsuleColor.amber.copy(alpha = 0.3f), CircleShape))
        Box(Modifier.size(12.dp).background(CapsuleColor.amber, CircleShape))
      }
      Text(
        "지금 열 수 있는 캡슐이 ${count}개 있어요",
        style = EGFont.body(15.sp, FontWeight.Bold),
        color = EG.textTitle,
        modifier = Modifier.weight(1f),
      )
      if (count == 1) EGIcon(R.drawable.ic_chevron_right, tint = EG.textBody, size = 14.dp)
    }
  }
}

@Composable
private fun Tabs(selected: CapsuleListTab, onSelect: (CapsuleListTab) -> Unit) {
  Row(
    Modifier
      .fillMaxWidth()
      .background(CapsuleColor.segment, CircleShape)
      .border(2.dp, EG.outline, CircleShape)
      .padding(3.dp),
  ) {
    CapsuleListTab.entries.forEach { tab ->
      val isSelected = tab == selected
      Box(
        Modifier
          .weight(1f)
          .height(38.dp)
          .clip(CircleShape)
          .background(if (isSelected) CapsuleColor.card else Color.Transparent)
          .clickable(role = Role.Tab) { onSelect(tab) }
          .semantics { this.selected = isSelected },
        contentAlignment = Alignment.Center,
      ) {
        Text(tab.title, style = EGFont.display(16.sp), color = EG.textTitle, maxLines = 1)
      }
    }
  }
}

@Composable
private fun Empty(tab: CapsuleListTab) {
  val (title, message) = when (tab) {
    CapsuleListTab.SEALED -> "아직 묻은 캡슐이 없어요" to "날짜나 장소를 정해 두면, 그때 미래의 내가 열어 볼 수 있어요."
    CapsuleListTab.OPENED -> "아직 열어본 캡슐이 없어요" to "봉인한 캡슐이 열리면 여기에 모여요."
    CapsuleListTab.SENT -> "아직 보낸 캡슐이 없어요" to
      "캡슐을 묻을 때 '다른 사람에게'를 고르면 소중한 사람에게 보낼 수 있어요. 받은 사람이 열면 알려 드려요."
  }
  Column(
    Modifier.fillMaxWidth().padding(top = 40.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // 나무 배경을 지운 새싹 병 (목록 카드의 썸네일은 배경 있는 그림 그대로)
    Image(
      ImageBitmap.imageResource(R.drawable.capsule_jar_seed_clear),
      contentDescription = null,
      filterQuality = FilterQuality.None,
      contentScale = ContentScale.Fit,
      modifier = Modifier.height(96.dp),
    )
    Text(title, style = EGFont.display(20.sp), color = EG.textTitle)
    Text(message, style = EGFont.body(14.sp), color = EG.textSecondary, textAlign = TextAlign.Center)
  }
}

/** 카드 — '보낸 캡슐' 탭이면 받는 사람을 보여 주고, 상태는 받는 사람 쪽 기준이에요 */
@Composable
private fun CapsuleRow(capsule: TimeCapsuleSummary, isSent: Boolean, onClick: () -> Unit) {
  val ready = capsule.status == TimeCapsuleStatus.UNLOCKABLE
  // 보낸 사람은 열 수 없어요 — '열 수 있음' 대신 상대에게 '도착'했다고만
  val label = if (isSent && ready) "도착" else capsule.status.badge.label
  val person = if (isSent) capsule.recipient?.let { "${it.nickname}님에게" } else capsule.sender?.let { "${it.nickname}님이 보냄" }
  val condition = conditionText(capsule)
  val shape = RoundedCornerShape(20.dp)
  Row(
    Modifier
      .fillMaxWidth()
      .clip(shape)
      .background(if (ready && !isSent) CapsuleColor.cardReady else CapsuleColor.card)
      .border(2.dp, if (ready && !isSent) EG.outline else CapsuleColor.cardLine, shape)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 10.dp)
      .clearAndSetSemantics { contentDescription = listOfNotNull(capsule.title, person, condition, label).joinToString(", ") },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    CapsuleThumb(capsule, Modifier.size(width = 58.dp, height = 74.dp))
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(capsule.title, style = EGFont.body(16.sp, FontWeight.Bold), color = EG.textTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
      CapsuleIconLine(
        if (capsule.unlockType == CapsuleUnlockType.DATE) R.drawable.ic_calendar else R.drawable.ic_pin,
        condition, EG.textSecondary, 13.dp, EGFont.body(13.sp),
      )
      if (person != null) {
        CapsuleIconLine(
          if (isSent) R.drawable.ic_send else R.drawable.ic_mail_open,
          person, CapsuleColor.person, 12.dp, EGFont.body(12.sp, FontWeight.Bold),
        )
      }
    }
    CapsuleStatusPill(capsule.status.badge, label = label)
  }
}

/** 열어본 캡슐은 첫 사진(둥근 틀), 없으면 배경 없는 유리병 */
@Composable
private fun CapsuleThumb(capsule: TimeCapsuleSummary, modifier: Modifier) {
  val jar = @Composable {
    Image(
      ImageBitmap.imageResource(capsule.jarClearImage),
      contentDescription = null,
      filterQuality = FilterQuality.None,
      contentScale = ContentScale.Fit,
      modifier = Modifier.fillMaxSize(),
    )
  }
  val url = capsule.thumbnailUrl
  Box(if (url == null) modifier else modifier.clip(RoundedCornerShape(12.dp))) {
    if (url == null) {
      jar()
    } else {
      SubcomposeAsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        loading = { jar() },
        error = { jar() },
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}

/** "2030.01.01 · D-1130" / "2026.11.29 열림" / "해운대해수욕장 근처에서" / "2026.06.10 열어봄" */
private fun conditionText(capsule: TimeCapsuleSummary): String {
  val openedAt = capsule.openedAt
  if (capsule.status == TimeCapsuleStatus.OPENED && openedAt != null) return "${CapsuleText.dotted(openedAt)} 열어봄"
  return when (capsule.unlockType) {
    CapsuleUnlockType.DATE -> {
      val date = capsule.unlockDate ?: return "날짜가 되면"
      if (capsule.status == TimeCapsuleStatus.UNLOCKABLE) return "${CapsuleText.dotted(date)} 열림"
      val days = capsule.daysLeft() ?: 0
      "${CapsuleText.dotted(date)} · ${if (days == 0) "오늘 열림" else "D-$days"}"
    }
    CapsuleUnlockType.LOCATION -> "${capsule.placeName ?: "정해 둔 장소"} 근처에서"
  }
}
