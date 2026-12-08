package com.ysj.evergarden.planner

import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiRequest
import com.ysj.evergarden.network.HttpMethod
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** 지역 목록 한 줄. RegionSummary + 상위 시/도 코드 + 중심 좌표 */
@Serializable
data class RegionListItem(
  val code: String,
  val name: String,
  val level: RegionSummary.Level,
  /** 시군구면 속한 시/도 코드, 시/도면 null */
  val parentCode: String? = null,
  val centerLat: Double = 0.0,
  val centerLng: Double = 0.0,
) {
  val summary get() = RegionSummary(code, name, level)
}

/**
 * 전체 지역 목록 (GET /regions — ADR-073, iOS `RegionCatalog.swift`). 285건뿐이라 한 번 받아 두고 앱 안에서 찾아요.
 * 화면 이름: 시/도는 "제주특별자치도", 시군구는 "제주 제주시"처럼 시/도 줄임말을 앞에 붙여요.
 */
class RegionCatalog(items: List<RegionListItem> = emptyList()) {
  enum class Phase { IDLE, LOADING, LOADED, FAILED }

  private val _phase = MutableStateFlow(if (items.isEmpty()) Phase.IDLE else Phase.LOADED)
  val phase: StateFlow<Phase> = _phase.asStateFlow()

  private val _items = MutableStateFlow(items)
  /** 받은 목록 (이름 표시가 목록을 받은 뒤 다시 그려지도록 관찰해요) */
  val items: StateFlow<List<RegionListItem>> = _items.asStateFlow()

  var error: ApiError? = null
    private set

  private var byCode: Map<String, RegionListItem> = items.associateBy { it.code }
  private val lock = Mutex()

  /** 아직 안 받았거나 실패했으면 받아요 */
  suspend fun loadIfNeeded() = lock.withLock {
    if (_phase.value == Phase.LOADED) return@withLock
    _phase.value = Phase.LOADING
    try {
      apply(Api.client.data(ApiRequest.of<List<RegionListItem>>(HttpMethod.GET, "/regions")))
      error = null
    } catch (e: CancellationException) {
      _phase.value = Phase.IDLE
      throw e
    } catch (e: ApiError) {
      error = e
      _phase.value = Phase.FAILED
    }
  }

  private fun apply(list: List<RegionListItem>) {
    byCode = list.associateBy { it.code }
    _items.value = list
    _phase.value = Phase.LOADED
  }

  // 이름

  /** "제주특별자치도" / "제주 제주시". 목록을 아직 못 받았으면 받은 이름 그대로 */
  fun displayName(region: RegionSummary): String {
    if (region.level != RegionSummary.Level.SIGUNGU) return region.name
    val parent = byCode[region.code]?.parentCode?.let { byCode[it] } ?: return region.name
    return "${shortName(parent.name)} ${region.name}"
  }

  /** 시군구가 속한 시/도 (목록을 아직 못 받았거나 시/도면 null) */
  fun parent(of: RegionSummary): RegionSummary? {
    if (of.level != RegionSummary.Level.SIGUNGU) return null
    return byCode[of.code]?.parentCode?.let { byCode[it] }?.summary
  }

  // 찾기

  /** 이름으로 찾기. 띄어쓰기는 무시하고 "제주 제주" · "경남 통영" · "해운대"처럼 찾을 수 있어요. 시/도가 먼저, 이름이 검색어로 시작하는 것이 먼저 */
  fun search(query: String, limit: Int = 30): List<RegionListItem> {
    val needle = normalized(query)
    if (needle.isEmpty()) return emptyList()
    return _items.value.mapNotNull { item ->
      val name = normalized(item.name)
      val keys = mutableListOf(name)
      if (item.level == RegionSummary.Level.SIDO) {
        keys += normalized(shortName(item.name))
      } else {
        item.parentCode?.let { byCode[it] }?.let { parent ->
          keys += normalized(shortName(parent.name)) + name
          keys += normalized(parent.name) + name
        }
      }
      if (keys.none { needle in it }) return@mapNotNull null
      val prefix = keys.any { it.startsWith(needle) }
      item to ((if (item.level == RegionSummary.Level.SIDO) 0 else 2) + (if (prefix) 0 else 1))
    }
      .sortedWith(compareBy({ it.second }, { it.first.code }))
      .take(limit)
      .map { it.first }
  }

  companion object {
    /** 앱 전체에서 하나만 두는 목록 */
    val shared = RegionCatalog()

    private val shortNames = mapOf(
      "충청북도" to "충북", "충청남도" to "충남",
      "경상북도" to "경북", "경상남도" to "경남",
      "전라북도" to "전북", "전라남도" to "전남",
      "전북특별자치도" to "전북", "전남광주통합특별시" to "전남광주",
    )

    /** 시/도 줄임말: "제주특별자치도" → "제주", "경상남도" → "경남" */
    fun shortName(sido: String): String {
      shortNames[sido]?.let { return it }
      for (suffix in listOf("특별자치도", "특별자치시", "특별시", "광역시", "도")) {
        if (sido.endsWith(suffix)) return sido.dropLast(suffix.length)
      }
      return sido
    }

    private fun normalized(text: String) = text.filterNot { it.isWhitespace() }.lowercase()
  }
}
