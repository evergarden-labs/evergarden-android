package com.ysj.evergarden.ui.garden

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIconButton
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.garden.GardenApi
import com.ysj.evergarden.garden.GardenArt
import com.ysj.evergarden.garden.GardenObject
import com.ysj.evergarden.garden.UserGardenObject
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.planner.RegionSummary
import com.ysj.evergarden.ui.GardenObjectDetailKey
import com.ysj.evergarden.ui.LocalBackStack
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 정원 도감 상태 (iOS `GardenCollectionModel`, GARDEN-01)
 * - 도감 전체(GET /garden-objects)와 내 정원(GET /garden)을 id로 합쳐요
 * - 해금한 것(해금 순서) 다음에 아직인 것(도감 순서)
 */
class GardenCollectionViewModel : ViewModel() {
  enum class Phase { LOADING, LOADED, FAILED }

  /** 도감 한 칸. 해금했으면 [owned]가 내 식물 */
  data class Entry(val plant: GardenObject, val owned: UserGardenObject?)

  var phase by mutableStateOf(Phase.LOADING)
    private set
  var entries by mutableStateOf<List<Entry>>(emptyList())
    private set
  var error by mutableStateOf<ApiError?>(null)
    private set
  /** 고른 지역 코드 (null = 전체) */
  var filter by mutableStateOf<String?>(null)

  val unlockedCount: Int get() = entries.count { it.owned != null }

  /** 칩에 놓을 지역 (도감 순서, 겹치지 않게) */
  val regions: List<RegionSummary> get() = entries.mapNotNull { it.plant.region }.distinctBy { it.code }

  val shown: List<Entry> get() = filter?.let { code -> entries.filter { it.plant.region?.code == code } } ?: entries

  suspend fun load() {
    if (entries.isEmpty()) phase = Phase.LOADING
    try {
      val (plants, garden) = coroutineScope {
        val all = async { Api.client.data(GardenApi.gardenObjects()) }
        val mine = async { Api.client.data(GardenApi.garden()) }
        all.await() to mine.await()
      }
      entries = merge(plants, garden.objects)
      error = null
      phase = Phase.LOADED
    } catch (e: ApiError) {
      if (entries.isEmpty()) {
        error = e
        phase = Phase.FAILED
      }
    }
  }

  fun retry() { viewModelScope.launch { load() } }

  companion object {
    fun merge(plants: List<GardenObject>, owned: List<UserGardenObject>): List<Entry> {
      val ownedIds = owned.map { it.gardenObject.gardenObjectId }.toSet()
      val unlocked = owned.mapNotNull { mine ->
        plants.firstOrNull { it.gardenObjectId == mine.gardenObject.gardenObjectId }?.let { Entry(it, mine) }
      }.distinctBy { it.plant.gardenObjectId }
      val locked = plants.filter { it.gardenObjectId !in ownedIds }.map { Entry(it, null) }
      return unlocked + locked
    }
  }
}

/**
 * 정원 → 도감 (iOS `GardenCollectionView`, GARDEN-01) — 디자인 캔버스 '정원 도감'
 * - 위: 뒤로 · '정원 도감' · n / 16 해금
 * - 지역 칩: 전체 + 식물이 있는 시/도
 * - 3열 카드. 해금한 건 그림 · 이름 · 단계 점 · '부산 전용 · 다 자람' → 누르면 식물 상세
 *   아직인 건 그림자 실루엣 + '?' · '???' · '부산에서 해금' (누를 수 없어요)
 */
@Composable
fun GardenCollectionScreen() {
  val viewModel: GardenCollectionViewModel = viewModel()
  val backStack = LocalBackStack.current
  val back: () -> Unit = { backStack.removeLastOrNull() }

  LaunchedEffect(viewModel) { viewModel.load() }

  Column(Modifier.fillMaxSize().egPixelBackground(EGPattern.GARDEN).windowInsetsPadding(WindowInsets.statusBars)) {
    Row(
      Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      EGIconButton(R.drawable.ic_back, "뒤로", back)
      Text("정원 도감", style = EGFont.display(26.sp), color = EG.textTitle, modifier = Modifier.weight(1f).semantics { heading() })
      if (viewModel.phase == GardenCollectionViewModel.Phase.LOADED) {
        Text(
          "${viewModel.unlockedCount} / ${viewModel.entries.size} 해금",
          style = EGFont.body(13.sp, FontWeight.Bold),
          color = EG.greenText,
          modifier = Modifier.background(EG.greenTint, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
        )
      }
    }

    when (viewModel.phase) {
      GardenCollectionViewModel.Phase.LOADING -> EGLoadingView(Modifier.weight(1f))
      GardenCollectionViewModel.Phase.FAILED -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        viewModel.error?.let { error ->
          EGErrorStateView(
            error,
            Modifier
              .padding(16.dp)
              .background(EG.surface, RoundedCornerShape(22.dp))
              .border(2.dp, EG.outline, RoundedCornerShape(22.dp))
              .padding(20.dp),
            retry = viewModel::retry,
            back = back,
          )
        }
      }
      GardenCollectionViewModel.Phase.LOADED -> {
        Row(
          Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .padding(bottom = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          RegionChip("전체", viewModel.filter == null) { viewModel.filter = null }
          viewModel.regions.forEach { region ->
            RegionChip(RegionCatalog.shortName(region.name), viewModel.filter == region.code) {
              viewModel.filter = if (viewModel.filter == region.code) null else region.code
            }
          }
        }
        LazyVerticalGrid(
          columns = GridCells.Fixed(3),
          modifier = Modifier.weight(1f),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(viewModel.shown, key = { it.plant.gardenObjectId }) { entry ->
            val owned = entry.owned
            if (owned != null) {
              UnlockedCard(entry.plant, owned) { backStack.add(GardenObjectDetailKey(owned)) }
            } else {
              LockedCard(entry.plant)
            }
          }
          item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
          }
        }
      }
    }
  }
}

@Composable
private fun RegionChip(title: String, selected: Boolean, onClick: () -> Unit) {
  Box(
    Modifier
      .height(34.dp)
      .background(if (selected) GardenColor.chipOn else GardenColor.cardPaper, CircleShape)
      .border(if (selected) 2.dp else 1.5.dp, if (selected) EG.outline else GardenColor.chipLine, CircleShape)
      .clickable(role = Role.Button, onClick = onClick)
      .semantics { this.selected = selected }
      .padding(horizontal = 14.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(title, style = EGFont.body(13.sp, FontWeight.Bold), color = if (selected) EG.textTitle else EG.textBody)
  }
}

@Composable
private fun UnlockedCard(plant: GardenObject, owned: UserGardenObject, onClick: () -> Unit) {
  val region = plant.region?.let { "${RegionCatalog.shortName(it.name)} 전용" } ?: "공통"
  val sub = if (owned.isFullyGrown) "$region · 다 자람" else region
  val shape = RoundedCornerShape(16.dp)
  Column(
    Modifier
      .background(GardenColor.cardPaper, shape)
      .border(2.dp, EG.outline, shape)
      .clickable(role = Role.Button, onClick = onClick)
      .clearAndSetSemantics {
        contentDescription = "${plant.name}, $region, ${owned.stage}단계 / ${plant.maxStage}단계, 식물 상세 보기"
        role = Role.Button
      }
      .padding(8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(
      Modifier.fillMaxWidth().height(84.dp).background(GardenColor.leaf, RoundedCornerShape(12.dp)),
      contentAlignment = Alignment.Center,
    ) { PixelImage(GardenArt.image(plant.name, owned.stage), Modifier.size(64.dp)) }
    Text(plant.name, style = EGFont.body(14.sp, FontWeight.Bold), color = EG.textTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    StageDots(owned.stage, plant.maxStage)
    Text(sub, style = EGFont.body(11.sp, FontWeight.Bold), color = EG.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
private fun LockedCard(plant: GardenObject) {
  val region = plant.region?.let { RegionCatalog.shortName(it.name) }
  val shape = RoundedCornerShape(16.dp)
  Column(
    Modifier
      .background(GardenColor.sunken, shape)
      .border(1.5.dp, GardenColor.chipLine, shape)
      .clearAndSetSemantics { contentDescription = region?.let { "아직 모르는 식물, ${it}에서 해금" } ?: "아직 모르는 식물" }
      .padding(8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(
      Modifier.fillMaxWidth().height(84.dp).background(GardenColor.soil, RoundedCornerShape(12.dp)),
      contentAlignment = Alignment.Center,
    ) {
      PixelImage(GardenArt.image(plant.name, GardenArt.DRAWN_STAGES), Modifier.size(64.dp), silhouette = true)
      Text("?", style = EGFont.display(26.sp), color = GardenColor.mutedText)
    }
    Text("???", style = EGFont.body(14.sp, FontWeight.Bold), color = GardenColor.mutedText)
    // 해금한 카드와 높이를 맞추려고 자리만 잡아요
    StageDots(0, plant.maxStage, Modifier.alpha(0f))
    Text(
      region?.let { "${it}에서 해금" } ?: "아직 못 얻었어요",
      style = EGFont.body(11.sp, FontWeight.Bold),
      color = GardenColor.mutedText,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
