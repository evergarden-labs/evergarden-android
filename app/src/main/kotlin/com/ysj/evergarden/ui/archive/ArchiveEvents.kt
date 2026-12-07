package com.ysj.evergarden.ui.archive

import com.ysj.evergarden.archive.ArchiveDetail
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 아카이브 화면끼리 주고받는 소식 (iOS `egArchivesChanged` 알림)
 * 다른 화면에서 아카이브가 생기면(만들기 · 커뮤니티에서 틀 가져오기) 목록이 새로 받아요.
 */
object ArchiveEvents {
  private val _changed = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
  val changed: SharedFlow<Unit> = _changed.asSharedFlow()

  fun changed() { _changed.tryEmit(Unit) }

  /** 방금 만든 아카이브 — 보기 화면이 다시 받는 동안 바로 그려요 */
  private var justCreated: ArchiveDetail? = null

  fun rememberCreated(detail: ArchiveDetail) { justCreated = detail }

  fun takeCreated(archiveId: Long): ArchiveDetail? =
    justCreated?.takeIf { it.archiveId == archiveId }?.also { justCreated = null }

  /** 보기 화면에 띄울 한 줄 ('아카이브를 만들었어요') */
  private var detailMessage: String? = null

  fun messageForDetail(text: String) { detailMessage = text }

  fun takeDetailMessage(): String? = detailMessage.also { detailMessage = null }
}
