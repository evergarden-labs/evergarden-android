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
 */
@Serializable
data class ArchiveLayout(
  val x: Double,
  val y: Double,
  val width: Double,
  val height: Double,
  val rotation: Double = 0.0,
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
)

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

  /** 상세 (ARCH-05). 403 NOT_RESOURCE_OWNER(참여자 아님) · 404 ARCHIVE_NOT_FOUND */
  fun archive(id: Long) = ApiRequest.of<ArchiveDetail>(HttpMethod.GET, "/archives/$id")

  /** 공유된 아카이브 미리보기 (COMM-03). 404 POST_NOT_FOUND · ARCHIVE_NOT_FOUND(원본 지워짐) */
  fun sharedArchive(postId: Long) = ApiRequest.of<SharedArchivePreview>(HttpMethod.GET, "/posts/$postId/archive")

  /** 공유 아카이브의 틀(테마 · 배치 · 스티커)로 내 아카이브 만들기 (ARCH-16). 사진 · 영상은 빼요 */
  fun importArchive(postId: Long, title: String) =
    ApiRequest.of<ArchiveDetail>(HttpMethod.POST, "/posts/$postId/archive/import", body = ApiRequest.body(ArchiveImportBody(title)))
}
