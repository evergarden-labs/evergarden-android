package com.ysj.evergarden.ui.archive

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.ysj.evergarden.archive.ArchiveApi
import com.ysj.evergarden.archive.ArchiveDecoration
import com.ysj.evergarden.archive.ArchiveDecorationUpdateBody
import com.ysj.evergarden.archive.ArchiveItem
import com.ysj.evergarden.archive.ArchiveItemUpdateBody
import com.ysj.evergarden.archive.ArchiveLayout
import com.ysj.evergarden.archive.ArchiveLayoutLimit
import com.ysj.evergarden.archive.ArchivePage
import com.ysj.evergarden.archive.ArchivePaging
import com.ysj.evergarden.archive.ArchiveSlots
import com.ysj.evergarden.archive.ArchiveSticker
import com.ysj.evergarden.archive.ArchiveStickerSize
import com.ysj.evergarden.archive.ArchiveTheme
import com.ysj.evergarden.archive.MediaType
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 아카이브 꾸미기 (ARCH-06 · ARCH-07 · ARCH-08, iOS `ArchiveEditModel`) — 보기 화면과 같은 [ArchiveDetailViewModel]을 함께 써요
 * - 폴라로이드 · 스크랩북: 끌어서 옮기기 · 모서리로 크기 · 손잡이로 회전 → 손을 떼면 그 한 건만 저장(PATCH)
 * - 책 · 앨범: 정해진 칸이라 순서만 바꿔요 → 읽는 순서대로 다시 채워 통째로 저장(PUT)
 * - 캡션 · 대표 사진 · 빼기 · 다른 쪽으로 옮기기 · 자동 배치(촬영 순서대로 다시 놓기, 미리 보고 적용)
 * - 스티커(ARCH-19 · ARCH-20): 서랍에서 골라 지금 쪽 가운데에 붙이고, 끌어서 옮기기 · 크기 · 회전 · 맨 앞 · 떼기
 *
 * 서버 기본 배치(layout 없이 담긴 사진)는 앱이 디자인 자리에 '그려만' 두고 있어서(ArchivePaging),
 * 처음 하나를 고칠 때 보이는 그대로 모든 항목의 쪽 · 자리를 한 번 저장해요([ensurePlaced]).
 * 그래야 한 장을 옮겼을 때 나머지 사진들이 다른 쪽으로 밀리지 않아요.
 *
 * 저장은 ViewModel 범위에서 돌려서, 꾸미기를 닫아도 끝까지 저장돼요
 */
class ArchiveEditModel(val archive: ArchiveDetailViewModel) {
  enum class SaveState { IDLE, SAVING, SAVED, FAILED }

  /** 고른 사진 */
  var selectedId by mutableStateOf<Long?>(null)
    private set
  var saveState by mutableStateOf(SaveState.IDLE)
    private set
  /** 자동 배치 미리보기 — 적용하기 전엔 저장하지 않아요 */
  var preview by mutableStateOf<List<ArchiveItem>?>(null)
    private set
  /** 끄는 중인 배치. 손을 떼면 저장하고 지워요 */
  val live = mutableStateMapOf<Long, ArchiveLayout>()
  /** 고른 스티커 — 사진과 스티커는 한 번에 하나만 골라요 */
  var selectedStickerId by mutableStateOf<Long?>(null)
    private set
  /** 끄는 중인 스티커 배치 */
  val liveSticker = mutableStateMapOf<Long, ArchiveLayout>()
  /** 스티커 서랍 */
  var showsStickerDrawer by mutableStateOf(false)
    private set

  private val scope get() = archive.viewModelScope

  // 화면에 쓰는 값

  val theme: ArchiveTheme get() = archive.theme
  /** 자유 배치 테마 — 옮기기 · 크기 · 회전 */
  val isFreeLayout get() = theme == ArchiveTheme.POLAROID || theme == ArchiveTheme.SCRAPBOOK
  val isPreviewing get() = preview != null

  val pages: List<ArchivePage>
    get() {
      val preview = preview ?: return archive.pages
      return ArchivePaging.pages(theme, preview, archive.detail?.decorations.orEmpty())
    }

  val page: ArchivePage
    get() {
      val pages = pages
      return pages[archive.currentPage.coerceIn(0, pages.size - 1)]
    }

  val selected: ArchiveItem?
    get() {
      val id = selectedId ?: return null
      if (isPreviewing) return null
      return archive.items.firstOrNull { it.itemId == id }
    }

  val selectedSticker: ArchiveDecoration?
    get() {
      val id = selectedStickerId ?: return null
      if (isPreviewing) return null
      return archive.detail?.decorations?.firstOrNull { it.decorationId == id }
    }

  val canAddSticker get() = (archive.detail?.decorations?.size ?: 0) < ArchiveLayoutLimit.MAX_STICKERS

  /** 그릴 자리 — 끄는 중이면 그 값, 서버 기본 배치면 디자인 자리 */
  fun layout(item: ArchiveItem, indexInPage: Int): ArchiveLayout =
    live[item.itemId] ?: ArchiveSlots.placed(item, indexInPage, theme)

  fun pageIndex(item: ArchiveItem) = ArchivePaging.pageIndex(item.itemId, archive.pages) ?: archive.currentPage

  /** 읽는 순서(쪽 → 쪽 안 순서)로 몇 번째인지, 전체 몇 장인지 */
  fun readingPosition(item: ArchiveItem): Pair<Int, Int> {
    val list = placedInReadingOrder()
    return maxOf(0, list.indexOfFirst { it.itemId == item.itemId }) to list.size
  }

  fun stickerLayout(decoration: ArchiveDecoration) = liveSticker[decoration.decorationId] ?: decoration.layout

  // 고르기

  fun select(item: ArchiveItem?) {
    if (isPreviewing) return
    selectedId = item?.itemId
    if (item != null) {
      selectedStickerId = null
      showsStickerDrawer = false
    }
  }

  /** 빈 곳을 누르면 — 사진 · 스티커 고른 것 모두 풀기 */
  fun clearSelection() {
    selectedId = null
    selectedStickerId = null
  }

  fun selectSticker(decoration: ArchiveDecoration?) {
    if (isPreviewing) return
    selectedStickerId = decoration?.decorationId
    if (decoration != null) {
      selectedId = null
      showsStickerDrawer = false
    }
  }

  fun toggleStickerDrawer() {
    if (isPreviewing) return
    showsStickerDrawer = !showsStickerDrawer
    if (showsStickerDrawer) {
      selectedId = null
      selectedStickerId = null
    }
  }

  // 자유 배치 (폴라로이드 · 스크랩북)

  /** 손을 뗐을 때 — 그 한 건만 저장 */
  fun commitLayout(item: ArchiveItem, layout: ArchiveLayout, page: Int? = null, after: () -> Unit = {}) {
    live[item.itemId] = layout
    val target = page ?: pageIndex(item)
    perform {
      ensurePlaced()
      val saved = Api.client.data(
        ArchiveApi.updateItem(archive.archiveId, item.itemId, ArchiveItemUpdateBody(layout = layout.copy(page = target))),
      )
      archive.replaceItem(saved)
      live.remove(item.itemId)
      after()
    }.invokeOnCompletion { live.remove(item.itemId) }
  }

  /** 다른 쪽으로 — 자리는 그대로, 쪽만 바꿔요. 마지막 쪽 다음이면 새 쪽 */
  fun moveToPage(item: ArchiveItem, delta: Int) {
    val current = pageIndex(item)
    val target = current + delta
    if (target < 0 || target > minOf(archive.pages.size, ArchiveLayoutLimit.MAX_PAGE)) return
    val index = maxOf(0, archive.pages[current].items.indexOfFirst { it.itemId == item.itemId })
    commitLayout(item, layout(item, index), target) { archive.currentPage = target.coerceAtMost(archive.pages.size - 1) }
  }

  /** 맨 앞 — 같은 쪽에서 나중 순서가 위에 그려져요 */
  fun bringToFront(item: ArchiveItem) {
    val list = placedInReadingOrder().sortedBy { it.sortOrder }.toMutableList()
    val index = list.indexOfFirst { it.itemId == item.itemId }
    if (index < 0) return
    list.add(list.removeAt(index))
    perform { saveAll(list.mapIndexed { i, it -> it.copy(sortOrder = i + 1) }) }
  }

  // 정해진 칸 (책 · 앨범)

  /** 앞 · 뒤 칸과 자리 바꾸기 (쪽을 넘어가도 돼요) */
  fun moveInOrder(item: ArchiveItem, delta: Int) {
    val list = placedInReadingOrder().toMutableList()
    val index = list.indexOfFirst { it.itemId == item.itemId }
    val target = index + delta
    if (index < 0 || target !in list.indices) return
    list[index] = list[target].also { list[target] = list[index] }
    val packed = ArchiveSlots.repacked(list, theme)
    perform {
      saveAll(packed)
      ArchivePaging.pageIndex(item.itemId, archive.pages)?.let { archive.currentPage = it }
    }
  }

  // 캡션 · 대표 · 빼기

  fun saveCaption(item: ArchiveItem, text: String) {
    val trimmed = text.trim().take(ArchiveLayoutLimit.CAPTION)
    if (trimmed == item.caption.orEmpty()) return
    // 지우기는 빈 문자열로 보내요
    perform { archive.replaceItem(Api.client.data(ArchiveApi.updateItem(archive.archiveId, item.itemId, ArchiveItemUpdateBody(caption = trimmed)))) }
  }

  /** 대표 사진 — 영상은 대표가 될 수 없어요 */
  fun makeCover(item: ArchiveItem) {
    if (item.media.type != MediaType.IMAGE || item.isCover) return
    perform { archive.apply(Api.client.data(ArchiveApi.setCover(archive.archiveId, item.itemId))) }
  }

  /** 아카이브에서 빼기 — 사진 파일은 남아요. 책 · 앨범은 빈 칸 없이 당겨 채워요 */
  fun remove(item: ArchiveItem) {
    if (selectedId == item.itemId) selectedId = null
    val rest = placedInReadingOrder().filterNot { it.itemId == item.itemId }
    perform {
      if (isFreeLayout) ensurePlaced()
      Api.client.execute(ArchiveApi.removeItem(archive.archiveId, item.itemId))
      if (!isFreeLayout && rest.isNotEmpty()) {
        // 서버가 남은 순서를 1부터 다시 채우므로 같은 규칙으로 맞춰 보내요
        saveAll(ArchiveSlots.repacked(rest, theme))
      } else {
        archive.load()
      }
    }
  }

  // 스티커

  /** 지금 쪽 가운데에 붙이고 바로 골라 둬요 */
  fun addSticker(sticker: ArchiveSticker) {
    if (!canAddSticker) {
      archive.message("스티커는 한 아카이브에 ${ArchiveLayoutLimit.MAX_STICKERS}개까지 붙일 수 있어요.")
      return
    }
    showsStickerDrawer = false
    val layout = ArchiveStickerSize.initialLayout(sticker, minOf(archive.currentPage, ArchiveLayoutLimit.MAX_PAGE))
    perform {
      val added = Api.client.data(ArchiveApi.addDecoration(archive.archiveId, sticker.key, layout))
      archive.upsertDecoration(added)
      selectSticker(added)
    }
  }

  /** 손을 뗐을 때 — 그 한 개만 저장 */
  fun commitSticker(decoration: ArchiveDecoration, layout: ArchiveLayout) {
    liveSticker[decoration.decorationId] = layout
    val next = layout.copy(page = decoration.layout.page ?: archive.currentPage)
    perform {
      archive.upsertDecoration(
        Api.client.data(ArchiveApi.updateDecoration(archive.archiveId, decoration.decorationId, ArchiveDecorationUpdateBody(layout = next))),
      )
      liveSticker.remove(decoration.decorationId)
    }.invokeOnCompletion { liveSticker.remove(decoration.decorationId) }
  }

  /** 다른 스티커보다 위로 */
  fun stickerToFront(decoration: ArchiveDecoration) {
    val all = archive.detail?.decorations.orEmpty()
    val top = all.maxOfOrNull { it.zOrder } ?: 0
    if (decoration.zOrder >= top && all.count { it.zOrder == top } <= 1) return
    perform {
      archive.upsertDecoration(
        Api.client.data(ArchiveApi.updateDecoration(archive.archiveId, decoration.decorationId, ArchiveDecorationUpdateBody(zOrder = top + 1))),
      )
    }
  }

  fun removeSticker(decoration: ArchiveDecoration) {
    if (selectedStickerId == decoration.decorationId) selectedStickerId = null
    perform {
      Api.client.execute(ArchiveApi.removeDecoration(archive.archiveId, decoration.decorationId))
      archive.removeDecoration(decoration.decorationId)
    }
  }

  // 자동 배치

  /** 촬영 순서대로 테마 장수 · 디자인 자리에 다시 놓은 모습을 미리 보여 줘요 (촬영 시각이 없으면 뒤로) */
  fun startAutoArrange() {
    val list = placedInReadingOrder()
      .withIndex()
      .sortedWith(compareBy<IndexedValue<ArchiveItem>> { it.value.media.takenAt == null }.thenBy { it.value.media.takenAt }.thenBy { it.index })
      .map { it.value }
    selectedId = null
    selectedStickerId = null
    showsStickerDrawer = false
    preview = ArchiveSlots.repacked(list, theme)
    archive.currentPage = 0
  }

  fun cancelAutoArrange() {
    preview = null
    archive.currentPage = archive.currentPage.coerceAtMost(archive.pages.size - 1)
  }

  fun applyAutoArrange() {
    val preview = preview ?: return
    perform {
      saveAll(preview)
      this.preview = null
    }
  }

  // 저장

  /** 보이는 그대로(쪽 · 자리) 모든 항목 — 읽는 순서 */
  private fun placedInReadingOrder(): List<ArchiveItem> = archive.pages.flatMap { page ->
    page.items.mapIndexed { index, item ->
      val layout = if (ArchiveSlots.isServerDefault(item.layout)) ArchiveSlots.slot(theme, index) else item.layout
      item.copy(layout = layout.copy(page = page.index))
    }
  }

  /** 서버 기본 배치가 남아 있으면 보이는 그대로 한 번 저장 */
  private suspend fun ensurePlaced() {
    if (archive.items.none { ArchiveSlots.isServerDefault(it.layout) }) return
    saveAll(placedInReadingOrder())
  }

  private suspend fun saveAll(items: List<ArchiveItem>) {
    if (items.isEmpty()) return
    archive.apply(Api.client.data(ArchiveApi.saveLayout(archive.archiveId, items)))
  }

  /** 저장 상태 표시 + 실패하면 알리고 서버 상태로 되돌림. 끝나면 책장도 새로 받게 알려요 */
  private fun perform(work: suspend () -> Unit) = scope.launch {
    saveState = SaveState.SAVING
    try {
      work()
      saveState = SaveState.SAVED
      ArchiveEvents.changed()
    } catch (e: CancellationException) {
      saveState = SaveState.IDLE
      throw e
    } catch (e: ApiError) {
      saveState = SaveState.FAILED
      archive.message(e.userMessage)
      archive.load()
    }
  }
}
