package com.ysj.evergarden.ui.planner

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.planner.PlaceSummary
import com.ysj.evergarden.planner.PlannerApi
import com.ysj.evergarden.planner.RegionSummary
import com.ysj.evergarden.planner.TripDetail
import com.ysj.evergarden.planner.TripPlaceCreateBody
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * 장소 검색 · 일정에 담기 (PLAN-06 검색 · PLAN-02 담기, iOS `PlaceSearchModel.swift`)
 * - 이름으로 찾기(지역 · 분류로 좁히기) 또는 '이 일정의 여행지' 카드로 그 지역 둘러보기
 * - 결과마다 '+ 추가' / '✓ 담음' — 아래에서 고른 날에 바로 담고, 다시 누르면 그날에서 빼요
 * - 같은 장소를 다른 날에 또 담을 수 있어서 '담음'은 고른 날 기준
 */
class PlaceSearchViewModel(
  val tripId: Long,
  day: Int,
  initialTrip: TripDetail?,
  private val prefs: SharedPreferences?,
) : ViewModel() {
  sealed interface Phase {
    /** 검색어 없음 — 최근 검색 · 이 일정의 여행지 */
    data object Idle : Phase
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
  }

  /** 바뀌면 처음부터 다시 검색해요 */
  data class Query(val keyword: String, val regionCode: String?, val contentTypeId: String?, val browsing: Boolean)

  var trip by mutableStateOf(initialTrip)
    private set

  // 검색 조건
  var keyword by mutableStateOf("")
  /** null이면 전체 지역 */
  var region by mutableStateOf<RegionSummary?>(null)
    private set
  /** null이면 전체 분류 */
  var category by mutableStateOf<String?>(null)
  /** 검색어 없이 지역 카드를 눌러 그 지역을 둘러보는 중 */
  var browsing by mutableStateOf(false)
    private set
  /** 담을 날 */
  var selectedDay by mutableIntStateOf(day)

  // 결과
  var phase by mutableStateOf<Phase>(Phase.Idle)
    private set
  var results by mutableStateOf<List<PlaceSummary>>(emptyList())
    private set
  var totalCount by mutableIntStateOf(0)
    private set
  var isLoadingMore by mutableStateOf(false)
    private set
  /** 지역 카드에 보여줄 장소 수 (못 받으면 없음) */
  val regionCounts = mutableStateMapOf<String, Int>()

  // 담기
  /** 날마다 담긴 장소: dayNumber → (placeId → tripPlaceId) */
  private var picked by mutableStateOf<Map<Int, Map<Long, Long>>>(emptyMap())
  /** 지금 담거나 빼는 중인 장소 */
  var pending by mutableStateOf<Set<Long>>(emptySet())
    private set
  /** 이 화면에서 새로 담은 것 (tripPlaceId) */
  var addedHere by mutableStateOf<Set<Long>>(emptySet())
    private set
  /** 담거나 뺀 적이 있으면 일정 상세 · 목록을 새로 불러야 해요 */
  var didChange = false
    private set

  var recent by mutableStateOf(loadRecent())
    private set

  private val _messages = Channel<String>(Channel.BUFFERED)
  /** 토스트로 보여줄 한 줄 (장소 상세가 위에 떠 있으면 그쪽이 받아요) */
  val messages = _messages.receiveAsFlow()

  private var page = 0
  private var hasNext = false

  init {
    active = this
    if (initialTrip != null) useTrip(initialTrip, first = true)
    else viewModelScope.launch {
      try {
        useTrip(Api.client.data(PlannerApi.trip(tripId)), first = true)
      } catch (e: ApiError) {
        _messages.send(e.userMessage)
      }
    }
  }

  private fun useTrip(detail: TripDetail, first: Boolean) {
    trip = detail
    if (first) {
      // 여행지가 한 곳이면 그 지역으로 좁혀서 시작
      region = detail.regions.singleOrNull()
      viewModelScope.launch { loadRegionCounts() }
    }
    picked = detail.days.associate { day -> day.dayNumber to day.places.associate { it.place.placeId to it.tripPlaceId } }
  }

  override fun onCleared() {
    if (active === this) active = null
    // 담거나 뺐으면 목록도 새로 받아요 (상세는 돌아가면 새로 받아요)
    if (didChange) PlannerEvents.changed()
  }

  val query: Query get() = Query(trimmedKeyword, region?.code, category, browsing)

  private val trimmedKeyword get() = keyword.trim().take(50)

  // 검색

  /** 조건이 바뀌면 처음부터 검색. 검색어도 둘러보기도 아니면 처음 화면 */
  suspend fun search() {
    val q = query
    if (q.keyword.isEmpty() && !(q.browsing && q.regionCode != null)) {
      phase = Phase.Idle
      results = emptyList()
      return
    }
    phase = Phase.Loading
    try {
      val first = Api.client.page(request(q, 1))
      if (q != query) return // 그사이 조건이 바뀜
      results = first.items
      totalCount = first.meta.totalElements
      page = 1
      hasNext = first.meta.hasNext
      phase = Phase.Loaded
    } catch (e: ApiError) {
      if (q == query) phase = Phase.Failed(e)
    }
  }

  fun retry() { viewModelScope.launch { search() } }

  fun loadMoreIfNeeded(current: PlaceSummary) {
    if (!hasNext || isLoadingMore || phase != Phase.Loaded || current.placeId != results.lastOrNull()?.placeId) return
    val q = query
    isLoadingMore = true
    viewModelScope.launch {
      try {
        val next = Api.client.page(request(q, page + 1))
        if (q != query) return@launch
        val known = results.map { it.placeId }.toSet()
        results = results + next.items.filterNot { it.placeId in known }
        page += 1
        hasNext = next.meta.hasNext
      } catch (e: ApiError) {
        _messages.send(e.userMessage)
      } finally {
        isLoadingMore = false
      }
    }
  }

  private fun request(q: Query, page: Int) =
    PlannerApi.searchPlaces(q.keyword.ifEmpty { null }, q.regionCode, q.contentTypeId, page)

  /** '이 일정의 여행지' 카드를 눌렀을 때 */
  fun browse(region: RegionSummary) {
    keyword = ""
    this.region = region
    browsing = true
  }

  /** 지역 메뉴에서 바꿀 때 (전체 지역이면 둘러보기 끝) */
  fun selectRegion(region: RegionSummary?) {
    this.region = region
    if (region == null) browsing = false
  }

  /** 지역 카드의 장소 수 */
  private suspend fun loadRegionCounts() {
    for (region in trip?.regions.orEmpty()) {
      if (region.code in regionCounts) continue
      runCatching { Api.client.page(PlannerApi.searchPlaces(null, region.code, size = 1)) }
        .onSuccess { regionCounts[region.code] = it.meta.totalElements }
    }
  }

  // 최근 검색

  fun rememberKeyword() {
    val word = trimmedKeyword.ifEmpty { return }
    recent = (listOf(word) + recent.filterNot { it == word }).take(RECENT_LIMIT)
    saveRecent()
  }

  fun forget(word: String) {
    recent = recent.filterNot { it == word }
    saveRecent()
  }

  private fun loadRecent(): List<String> =
    prefs?.getString(RECENT_KEY, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

  private fun saveRecent() {
    prefs?.edit()?.putString(RECENT_KEY, recent.joinToString("\n"))?.apply()
  }

  // 담기 · 빼기

  fun isPicked(placeId: Long): Boolean = picked[selectedDay]?.containsKey(placeId) == true

  /** 고른 날에 담겨 있으면 빼고, 아니면 담아요. 성공하면 true */
  suspend fun toggle(place: PlaceSummary): Boolean = if (isPicked(place.placeId)) remove(place) else add(place)

  suspend fun add(place: PlaceSummary): Boolean {
    val day = selectedDay
    if (place.placeId in pending) return false
    pending = pending + place.placeId
    return try {
      val added = Api.client.data(PlannerApi.addTripPlace(tripId, TripPlaceCreateBody(place.placeId, day)))
      setPicked(day, place.placeId, added.tripPlaceId)
      addedHere = addedHere + added.tripPlaceId
      didChange = true
      rememberKeyword()
      true
    } catch (e: ApiError) {
      _messages.send(e.userMessage)
      false
    } finally {
      pending = pending - place.placeId
    }
  }

  suspend fun remove(place: PlaceSummary): Boolean {
    val day = selectedDay
    val tripPlaceId = picked[day]?.get(place.placeId) ?: return false
    if (place.placeId in pending) return false
    pending = pending + place.placeId
    return try {
      Api.client.execute(PlannerApi.removeTripPlace(tripId, tripPlaceId))
      setPicked(day, place.placeId, null)
      addedHere = addedHere - tripPlaceId
      didChange = true
      true
    } catch (e: ApiError) {
      // 이미 빠져 있으면 빠진 것으로 맞춰요
      if (e.code == ApiErrorCode.TRIP_PLACE_NOT_FOUND) {
        setPicked(day, place.placeId, null)
        addedHere = addedHere - tripPlaceId
        didChange = true
        true
      } else {
        _messages.send(e.userMessage)
        false
      }
    } finally {
      pending = pending - place.placeId
    }
  }

  private fun setPicked(day: Int, placeId: Long, tripPlaceId: Long?) {
    val dayMap = picked[day].orEmpty().toMutableMap()
    if (tripPlaceId == null) dayMap.remove(placeId) else dayMap[placeId] = tripPlaceId
    picked = picked + (day to dayMap)
  }

  companion object {
    const val RECENT_KEY = "eg.placeSearch.recent"
    const val RECENT_LIMIT = 8

    /** 지금 열려 있는 검색 — 검색에서 연 장소 상세가 '일정에 추가'를 여기에 맡겨요 */
    var active: PlaceSearchViewModel? = null
      private set
  }
}
