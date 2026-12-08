package com.ysj.evergarden.archive

import com.ysj.evergarden.network.ApiRequest
import com.ysj.evergarden.network.HttpMethod
import com.ysj.evergarden.network.PageSize
import com.ysj.evergarden.network.Query
import com.ysj.evergarden.network.ServerDateSerializer
import com.ysj.evergarden.network.ServerDateTimeSerializer
import com.ysj.evergarden.planner.BlankAsNullSerializer
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

/*
 * 아카이브 · 미디어 모델 (iOS `ArchiveModels.swift`) — 필드 이름은 백엔드 DTO와 같아요
 * - 여행 기간(startDate/endDate)은 서버가 담긴 사진의 촬영 시각으로 계산해요. 입력받지 않아요 (ADR-030)
 * - 배치(layout)는 쪽(page) 안에서의 비율이에요(ADR-076). rotation은 시계 방향 각도(도)
 * - 디자인 · 스티커 그림은 키만 오가요. 그림 찾기는 ArchiveArt.kt (ADR-071, ADR-072)
 */

/** 책 · 폴라로이드 · 앨범 · 스크랩북 */
@Serializable
enum class ArchiveTheme(val label: String) {
  BOOK("책"), POLAROID("폴라로이드"), ALBUM("앨범"), SCRAPBOOK("스크랩북");

  /** 이 테마에 맞는 design_key 접두사 — 서버는 접두사만 검사해요 (ADR-071) */
  val designKeyPrefix: String
    get() = when (this) {
      BOOK, ALBUM -> ArchiveCover.KEY_PREFIX
      POLAROID -> PolaroidFrame.KEY_PREFIX
      SCRAPBOOK -> ScrapTape.KEY_PREFIX
    }

  /** 테마를 고르면 먼저 골라 두는 디자인 */
  val defaultDesignKey: String
    get() = when (this) {
      BOOK, ALBUM -> ArchiveCover.FOREST.key
      POLAROID -> PolaroidFrame.WHITE.key
      SCRAPBOOK -> ScrapTape.PINK.key
    }

  /** 테마를 바꿀 때 디자인 키도 같이 보내야 해요 (ADR-071). 접두사가 맞으면 그대로, 아니면 기본값 */
  fun designKey(keeping: String?): String =
    if (keeping != null && keeping.startsWith(designKeyPrefix)) keeping else defaultDesignKey
}

/** `NONE` 혼자 · `OPEN` 공동 편집 중 · `CLOSED` 종료(조회만) */
@Serializable
enum class CollaborationStatus { NONE, OPEN, CLOSED }

@Serializable
enum class CollaboratorRole { OWNER, EDITOR }

@Serializable
enum class CollaboratorStatus { INVITED, JOINED, LEFT }

@Serializable
enum class MediaType { IMAGE, VIDEO }

/** 올리기 전 PENDING → 끝 알리면 READY */
@Serializable
enum class MediaStatus { PENDING, READY }

/** 아카이브에 담긴 사진 · 영상 파일 */
@Serializable
data class Media(
  val mediaId: Long,
  val type: MediaType,
  val url: String,
  /** 사진은 줄인 이미지, **영상은 항상 null** (ADR-052) */
  @Serializable(with = BlankAsNullSerializer::class) val thumbnailUrl: String? = null,
  val width: Int? = null,
  val height: Int? = null,
  /** 영상만 */
  val durationMs: Int? = null,
  /** EXIF 촬영 시각 (없으면 null) */
  @Serializable(with = ServerDateTimeSerializer::class) val takenAt: Instant? = null,
  val status: MediaStatus? = null,
) {
  /** 목록 · 작은 칸에 쓸 주소 */
  val previewUrl get() = thumbnailUrl ?: url

  /** 가로 ÷ 세로. 모르면 null */
  val aspectRatio: Double?
    get() = if (width != null && height != null && width > 0 && height > 0) width.toDouble() / height else null
}

/**
 * 테마 캔버스 위 배치. rotation은 시계 방향(도)
 * - page: 놓인 쪽(0부터, 최대 99 · ADR-076). 서버는 늘 보내요
 * - x · width는 그 쪽 폭에 대한 비율, y · height는 그 쪽 높이에 대한 비율(0 ~ 1)
 * - rotation은 0이어도 늘 보내요 — 서버는 double이라 빠지면 400으로 거절해요
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ArchiveLayout(
  val x: Double,
  val y: Double,
  val width: Double,
  val height: Double,
  @EncodeDefault val rotation: Double = 0.0,
  val page: Int? = null,
)

/** 아카이브에 놓인 사진 · 영상 한 건. 같은 사진을 두 번 놓으면 itemId가 달라요 */
@Serializable
data class ArchiveItem(
  val itemId: Long,
  val media: Media,
  val sortOrder: Int,
  val layout: ArchiveLayout,
  /** 사진에 붙인 짧은 글 (300자). 지운 캡션은 빈 문자열로 와요 → null */
  @Serializable(with = BlankAsNullSerializer::class) val caption: String? = null,
  val isCover: Boolean = false,
) {
  val isVideo get() = media.type == MediaType.VIDEO
  /** 화면 읽기용 이름 */
  val spokenLabel get() = caption ?: if (isVideo) "영상" else "사진"
}

/** 붙인 스티커 · 깃발 한 개 (ADR-072). 항상 사진 위, 스티커끼리는 zOrder 순 */
@Serializable
data class ArchiveDecoration(
  val decorationId: Long,
  val stickerKey: String,
  val layout: ArchiveLayout,
  val zOrder: Int = 0,
  val createdByUserId: Long? = null,
) {
  /** 앱이 모르는 키면 null → 그리지 않고 건너뜀 */
  val sticker get() = ArchiveSticker.of(stickerKey)
}

/** 함께하는 사람 */
@Serializable
data class Collaborator(
  val userId: Long,
  val nickname: String,
  @Serializable(with = BlankAsNullSerializer::class) val profileImageUrl: String? = null,
  val role: CollaboratorRole,
  val status: CollaboratorStatus,
  @Serializable(with = ServerDateTimeSerializer::class) val invitedAt: Instant? = null,
  @Serializable(with = ServerDateTimeSerializer::class) val joinedAt: Instant? = null,
)

/** 실시간 편집 접속 정보 (ADR-051, 백엔드 docs/realtime-editing.md) */
@Serializable
data class CollaborationSession(
  val websocketUrl: String,
  /** `/topic/archives/{archiveId}` */
  val topic: String,
  val activeEditors: List<Collaborator> = emptyList(),
)

@Serializable
data class CollaboratorInviteBody(val userId: Long)

/** 목록 한 칸 (ARCH-03 · ARCH-04) */
@Serializable
data class ArchiveSummary(
  val archiveId: Long,
  val title: String,
  val theme: ArchiveTheme,
  val designKey: String = "",
  /** 대표 사진 (ARCH-08). 1시간 뒤 만료되는 서명 주소예요 */
  @Serializable(with = BlankAsNullSerializer::class) val coverImageUrl: String? = null,
  /** 촬영 시각 중 가장 이른 날 · 늦은 날. 촬영 정보 있는 사진이 없으면 null (ADR-030) */
  @Serializable(with = ServerDateSerializer::class) val startDate: LocalDate? = null,
  @Serializable(with = ServerDateSerializer::class) val endDate: LocalDate? = null,
  val itemCount: Int = 0,
  val collaborationStatus: CollaborationStatus = CollaborationStatus.NONE,
  val myRole: CollaboratorRole = CollaboratorRole.OWNER,
  val linkedTripId: Long? = null,
) {
  val isOwner get() = myRole == CollaboratorRole.OWNER
  /** 공동 편집이 끝나면 조회만 (ADR-017) */
  val isReadOnly get() = collaborationStatus == CollaborationStatus.CLOSED
}

/** 상세 (ARCH-05) */
@Serializable
data class ArchiveDetail(
  val archiveId: Long,
  val title: String,
  val theme: ArchiveTheme,
  val designKey: String = "",
  @Serializable(with = BlankAsNullSerializer::class) val coverImageUrl: String? = null,
  @Serializable(with = ServerDateSerializer::class) val startDate: LocalDate? = null,
  @Serializable(with = ServerDateSerializer::class) val endDate: LocalDate? = null,
  val itemCount: Int = 0,
  val collaborationStatus: CollaborationStatus = CollaborationStatus.NONE,
  val myRole: CollaboratorRole = CollaboratorRole.OWNER,
  val linkedTripId: Long? = null,
  /** sortOrder 오름차순 */
  val items: List<ArchiveItem> = emptyList(),
  val collaborators: List<Collaborator> = emptyList(),
  /** zOrder 오름차순 */
  val decorations: List<ArchiveDecoration> = emptyList(),
) {
  val summary
    get() = ArchiveSummary(
      archiveId, title, theme, designKey, coverImageUrl, startDate, endDate, itemCount,
      collaborationStatus, myRole, linkedTripId,
    )
  val isReadOnly get() = collaborationStatus == CollaborationStatus.CLOSED
}

/** 게시물에 공유된 아카이브를 남이 보는 모양 (COMM-03) — 역할 · 참여자는 없어요 */
@Serializable
data class SharedArchivePreview(
  val archiveId: Long,
  val title: String,
  val theme: ArchiveTheme,
  val designKey: String = "",
  @Serializable(with = ServerDateSerializer::class) val startDate: LocalDate? = null,
  @Serializable(with = ServerDateSerializer::class) val endDate: LocalDate? = null,
  val itemCount: Int = 0,
  val items: List<ArchiveItem> = emptyList(),
  val decorations: List<ArchiveDecoration> = emptyList(),
)

// 요청 본문

/** POST /archives (ARCH-01). designKey 접두사가 테마와 맞아야 해요 */
@Serializable
data class ArchiveCreateBody(
  /** 1 ~ 60자 */
  val title: String,
  val theme: ArchiveTheme,
  val designKey: String,
  /** 연결할 여행 (선택 — ADR-001) */
  val tripId: Long? = null,
)

/** PATCH /archives/{id}. 보낸 필드만 바뀌어요. theme을 보낼 땐 designKey도 함께 (ADR-071) */
@Serializable
data class ArchiveUpdateBody(val title: String? = null, val theme: ArchiveTheme? = null, val designKey: String? = null)

/** POST /archives/{id}/items — 1 ~ 20개. 앱은 테마 장수에 맞춘 쪽 · 자리를 보내요 ([ArchiveSlots.newLayouts]) */
@Serializable
data class ArchiveItemsAddBody(val items: List<Item>) {
  @Serializable
  data class Item(val mediaId: Long, val layout: ArchiveLayout? = null, val caption: String? = null)
}

/**
 * PATCH /archives/{id}/items/{itemId}. 보낸 필드만 바뀌어요.
 * 캡션 지우기는 **빈 문자열**로 보내요 — 서버는 null을 '안 보냄'으로 처리해요 (iOS와 같음)
 */
@Serializable
data class ArchiveItemUpdateBody(val sortOrder: Int? = null, val layout: ArchiveLayout? = null, val caption: String? = null)

/** PUT /archives/{id}/items/layout — 아카이브의 **모든** 항목을 보내야 해요 (부분 전송 거부) */
@Serializable
data class ArchiveLayoutBody(val items: List<Item>) {
  @Serializable
  data class Item(val itemId: Long, val sortOrder: Int, val layout: ArchiveLayout)

  companion object {
    fun of(items: List<ArchiveItem>) = ArchiveLayoutBody(items.map { Item(it.itemId, it.sortOrder, it.layout) })
  }
}

/** 스티커 붙이기. rotation −180 ~ 180 */
@Serializable
data class ArchiveDecorationCreateBody(val stickerKey: String, val layout: ArchiveLayout)

@Serializable
data class ArchiveDecorationUpdateBody(val layout: ArchiveLayout? = null, val zOrder: Int? = null)

@Serializable
data class ArchiveCoverBody(val itemId: Long)

@Serializable
data class ArchiveTripLinkBody(val tripId: Long)

// 미디어 (MEDIA-01)

/** 올릴 파일 한 개. 영상이면 width · height · durationMs 필수 (ADR-052) */
@Serializable
data class MediaUploadFile(
  val fileName: String,
  /** image/jpeg · image/png · image/heic · image/webp · video/mp4 · video/quicktime */
  val contentType: String,
  val sizeBytes: Long,
  val width: Int? = null,
  val height: Int? = null,
  val durationMs: Int? = null,
)

@Serializable
data class MediaUploadUrlsBody(val files: List<MediaUploadFile>)

/** 보낸 순서 그대로 와요. uploadUrl로 파일을 직접 PUT */
@Serializable
data class MediaUploadTicket(val mediaId: Long, val uploadUrl: String)

@Serializable
data class MediaCompleteBody(val mediaIds: List<Long>)

/** 400 MEDIA_UPLOAD_INCOMPLETE 의 details — 스토리지에 아직 안 올라온 항목 */
@Serializable
data class IncompleteMedia(val mediaIds: List<Long> = emptyList())

/** 미디어 제한 (서버 검증과 같음) */
object MediaLimit {
  const val IMAGE_BYTES = 10L * 1024 * 1024
  const val VIDEO_BYTES = 200L * 1024 * 1024
  /** 한 번에 주소를 받을 · 완료할 · 담을 수 있는 개수 */
  const val BATCH = 20
}

/** 서버 검증 범위 (ADR-076 · ADR-029) */
object ArchiveLayoutLimit {
  const val MAX_PAGE = 99
  const val CAPTION = 300
  /** 자유 배치에서 사진 폭(쪽 폭 대비) 최소 · 최대 */
  const val MIN_WIDTH = 0.15
  const val MAX_WIDTH = 0.9
  /** 한 아카이브에 붙일 수 있는 스티커 수 */
  const val MAX_STICKERS = 100
}

/** 공유 아카이브 틀 가져오기 (ARCH-16). 내 아카이브 이름 (1~60자) */
@Serializable
data class ArchiveImportBody(val title: String)

/** 아카이브 요청 모음 (iOS `ArchiveAPI.swift`) */
object ArchiveApi {
  /** 내 아카이브 + 함께 만드는 아카이브 (ARCH-03). myRole로 구분 */
  fun archives(cursor: String?, size: Int = PageSize.DEFAULT) =
    ApiRequest.cursor<ArchiveSummary>("/archives", Query.cursor(cursor, size))

  /**
   * 이름 · 기간 검색 (ARCH-04). keyword와 기간 중 하나는 있어야 해요.
   * 기간은 **겹치는** 아카이브를 찾아요. 400 INVALID_REQUEST · INVALID_DATE_RANGE
   */
  fun search(keyword: String?, from: LocalDate?, to: LocalDate?, cursor: String?, size: Int = PageSize.DEFAULT) =
    ApiRequest.cursor<ArchiveSummary>(
      "/archives/search",
      listOfNotNull(
        keyword?.let { "keyword" to it },
        from?.let { "from" to it.toString() },
        to?.let { "to" to it.toString() },
      ) + Query.cursor(cursor, size),
    )

  /** 만들기 (ARCH-01). 403 NOT_RESOURCE_OWNER · 404 TRIP_NOT_FOUND · 409 TRIP_ARCHIVE_ALREADY_LINKED */
  fun create(body: ArchiveCreateBody) = ApiRequest.of<ArchiveDetail>(HttpMethod.POST, "/archives", body = ApiRequest.body(body))

  /** 공동 편집 초대 수락. 403 NOT_COLLABORATOR · 409 COLLABORATION_CLOSED · ALREADY_COLLABORATOR */
  fun acceptCollaboration(archiveId: Long) =
    ApiRequest.of<Collaborator>(HttpMethod.POST, "/archives/$archiveId/collaborators/me/accept")

  /** 함께 꾸밀 사람 초대 (ARCH-10, 만든 사람만). 처음 초대하면 공동 편집이 열려요(OPEN).
   *  404 USER_NOT_FOUND · 409 ALREADY_INVITED · ALREADY_COLLABORATOR · COLLABORATION_CLOSED */
  fun inviteCollaborator(archiveId: Long, userId: Long) =
    ApiRequest.of<Collaborator>(HttpMethod.POST, "/archives/$archiveId/collaborators", body = ApiRequest.body(CollaboratorInviteBody(userId)))

  /** 공동 편집 끝내기 (ARCH-14, 만든 사람만). 끝나면 모두 보기만 해요 */
  fun closeCollaboration(archiveId: Long) =
    ApiRequest.of<ArchiveDetail>(HttpMethod.POST, "/archives/$archiveId/collaboration/close")

  /** 공동 편집에서 나가기 (ARCH-13, 함께 편집하는 사람만) */
  fun leaveCollaboration(archiveId: Long) = ApiRequest.execute(HttpMethod.DELETE, "/archives/$archiveId/collaborators/me")

  /** 실시간 편집 접속 정보 (ARCH-12). 403 NOT_COLLABORATOR · 409 COLLABORATION_CLOSED */
  fun collaborationSession(archiveId: Long) =
    ApiRequest.of<CollaborationSession>(HttpMethod.GET, "/archives/$archiveId/collaboration/session")

  /** 공동 편집 초대 거절 — 서버에서 초대가 지워져요. 409 ALREADY_COLLABORATOR (이미 수락했으면 나가기를 써야 해요) */
  fun declineCollaboration(archiveId: Long) = ApiRequest.execute(HttpMethod.POST, "/archives/$archiveId/collaborators/me/decline")

  /** 상세 (ARCH-05). 403 NOT_RESOURCE_OWNER(참여자 아님) · 404 ARCHIVE_NOT_FOUND */
  fun archive(id: Long) = ApiRequest.of<ArchiveDetail>(HttpMethod.GET, "/archives/$id")

  /** 이름 · 테마 · 디자인 바꾸기. 409 COLLABORATION_CLOSED */
  fun update(id: Long, body: ArchiveUpdateBody) =
    ApiRequest.of<ArchiveDetail>(HttpMethod.PATCH, "/archives/$id", body = ApiRequest.body(body))

  /** 삭제 — 만든 사람만 */
  fun delete(id: Long) = ApiRequest.execute(HttpMethod.DELETE, "/archives/$id")

  /** 배치 한꺼번에 저장. **모든** 항목을 보내야 해요 */
  fun saveLayout(id: Long, items: List<ArchiveItem>) =
    ApiRequest.of<ArchiveDetail>(HttpMethod.PUT, "/archives/$id/items/layout", body = ApiRequest.body(ArchiveLayoutBody.of(items)))

  /** 대표 사진 (ARCH-08). 영상은 안 돼요 (400) */
  fun setCover(id: Long, itemId: Long) =
    ApiRequest.of<ArchiveDetail>(HttpMethod.PUT, "/archives/$id/cover", body = ApiRequest.body(ArchiveCoverBody(itemId)))

  /** 여행 연결. 409 TRIP_ARCHIVE_ALREADY_LINKED */
  fun linkTrip(id: Long, tripId: Long) =
    ApiRequest.of<ArchiveDetail>(HttpMethod.PUT, "/archives/$id/trip", body = ApiRequest.body(ArchiveTripLinkBody(tripId)))

  fun unlinkTrip(id: Long) = ApiRequest.of<ArchiveDetail>(HttpMethod.DELETE, "/archives/$id/trip")

  /** 담기 (ARCH-06). 1 ~ 20개, READY인 미디어만. 404 MEDIA_NOT_FOUND */
  fun addItems(id: Long, items: List<ArchiveItemsAddBody.Item>) =
    ApiRequest.of<List<ArchiveItem>>(HttpMethod.POST, "/archives/$id/items", body = ApiRequest.body(ArchiveItemsAddBody(items)))

  /** 한 건 바꾸기 — 순서 · 배치 · 캡션 */
  fun updateItem(id: Long, itemId: Long, body: ArchiveItemUpdateBody) =
    ApiRequest.of<ArchiveItem>(HttpMethod.PATCH, "/archives/$id/items/$itemId", body = ApiRequest.body(body))

  /** 빼기 (미디어 파일은 남아요) */
  fun removeItem(id: Long, itemId: Long) = ApiRequest.execute(HttpMethod.DELETE, "/archives/$id/items/$itemId")

  /** 스티커 붙이기 (ARCH-19) */
  fun addDecoration(id: Long, stickerKey: String, layout: ArchiveLayout) =
    ApiRequest.of<ArchiveDecoration>(
      HttpMethod.POST, "/archives/$id/decorations", body = ApiRequest.body(ArchiveDecorationCreateBody(stickerKey, layout)),
    )

  /** 옮기기 · 돌리기 · 앞뒤 순서 (ARCH-20) */
  fun updateDecoration(id: Long, decorationId: Long, body: ArchiveDecorationUpdateBody) =
    ApiRequest.of<ArchiveDecoration>(HttpMethod.PATCH, "/archives/$id/decorations/$decorationId", body = ApiRequest.body(body))

  fun removeDecoration(id: Long, decorationId: Long) =
    ApiRequest.execute(HttpMethod.DELETE, "/archives/$id/decorations/$decorationId")

  /** 올릴 주소 받기 (MEDIA-01). 1 ~ 20개, 보낸 순서대로. 400 INVALID_MEDIA_FORMAT · MEDIA_TOO_LARGE */
  fun mediaUploadUrls(files: List<MediaUploadFile>) =
    ApiRequest.of<List<MediaUploadTicket>>(HttpMethod.POST, "/media/upload-urls", body = ApiRequest.body(MediaUploadUrlsBody(files)))

  /** 올리기 끝 알리기 → READY. 400 MEDIA_UPLOAD_INCOMPLETE (details: IncompleteMedia) */
  fun completeMedia(mediaIds: List<Long>) =
    ApiRequest.of<List<Media>>(HttpMethod.POST, "/media/complete", body = ApiRequest.body(MediaCompleteBody(mediaIds)))

  /** 공유된 아카이브 미리보기 (COMM-03). 404 POST_NOT_FOUND · ARCHIVE_NOT_FOUND(원본 지워짐) */
  fun sharedArchive(postId: Long) = ApiRequest.of<SharedArchivePreview>(HttpMethod.GET, "/posts/$postId/archive")

  /** 공유 아카이브의 틀(테마 · 배치 · 스티커)로 내 아카이브 만들기 (ARCH-16). 사진 · 영상은 빼요 */
  fun importArchive(postId: Long, title: String) =
    ApiRequest.of<ArchiveDetail>(HttpMethod.POST, "/posts/$postId/archive/import", body = ApiRequest.body(ArchiveImportBody(title)))
}
