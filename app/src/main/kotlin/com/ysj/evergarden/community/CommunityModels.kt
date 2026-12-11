package com.ysj.evergarden.community

import com.ysj.evergarden.archive.ArchiveTheme
import com.ysj.evergarden.archive.Media
import com.ysj.evergarden.network.ApiDateCoding
import com.ysj.evergarden.network.ApiRequest
import com.ysj.evergarden.network.HttpMethod
import com.ysj.evergarden.network.PageSize
import com.ysj.evergarden.network.Query
import com.ysj.evergarden.network.ServerDateSerializer
import com.ysj.evergarden.network.ServerDateTimeSerializer
import com.ysj.evergarden.planner.BlankAsNullSerializer
import com.ysj.evergarden.planner.RegionSummary
import com.ysj.evergarden.planner.TripDetail
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * 커뮤니티 모델 · 요청 (iOS `CommunityModels.swift`, evergardenapi.yaml '커뮤니티' 태그)
 * 필드 이름은 백엔드 DTO(community/dto)와 같아요.
 */

/** 글쓴이 (게시물 · 댓글 공통) */
@Serializable
data class PostAuthor(
  val userId: Long,
  val nickname: String,
  @Serializable(with = BlankAsNullSerializer::class) val profileImageUrl: String? = null,
)

/** 피드 한 칸 (COMM-01 · COMM-02) */
@Serializable
data class PostSummary(
  val postId: Long,
  val author: PostAuthor,
  /** 피드에서는 앞부분만 잘려 올 수 있어요 */
  val content: String,
  /** 공유한 아카이브의 대표 사진, 없으면 코스 첫 장소의 사진 */
  @Serializable(with = BlankAsNullSerializer::class) val thumbnailUrl: String? = null,
  val likeCount: Int = 0,
  /** 대댓글 포함 */
  val commentCount: Int = 0,
  val likedByMe: Boolean = false,
  /** 올릴 때 굳힌 지역 (ADR-003) */
  val regions: List<RegionSummary> = emptyList(),
  @Serializable(with = ServerDateTimeSerializer::class) val createdAt: Instant,
)

/** 피드 정렬. 인기는 최근 30일 안의 글만 좋아요 순 (ADR-019 · ADR-044) */
enum class PostSort(val raw: String, val label: String) {
  POPULAR("POPULAR", "인기 · 최근 30일"),
  LATEST("LATEST", "최신"),
}

/** 올릴 때 무엇을 공유했는지. 원본이 지워진 뒤에도 남아요 (ADR-002) */
@Serializable
enum class ShareType {
  COURSE, ARCHIVE, BOTH;

  val includesCourse get() = this != ARCHIVE
  val includesArchive get() = this != COURSE
}

/** 원본이 지워진 공유 (COMM-17) */
@Serializable
enum class DeletedShare { COURSE, ARCHIVE }

/** 상세에 담긴 공유 코스 — TripSummary 중 화면에 쓰는 것만 */
@Serializable
data class SharedCourseSummary(
  val tripId: Long,
  val title: String,
  @Serializable(with = ServerDateSerializer::class) val startDate: LocalDate,
  @Serializable(with = ServerDateSerializer::class) val endDate: LocalDate,
  val regions: List<RegionSummary> = emptyList(),
  val placeCount: Int = 0,
  @Serializable(with = BlankAsNullSerializer::class) val thumbnailUrl: String? = null,
)

/** 상세에 담긴 공유 아카이브 — ArchiveSummary 중 화면에 쓰는 것만 */
@Serializable
data class SharedArchiveSummary(
  val archiveId: Long,
  val title: String,
  val theme: ArchiveTheme,
  @Serializable(with = BlankAsNullSerializer::class) val coverImageUrl: String? = null,
  val itemCount: Int = 0,
)

/** 게시물 상세 (COMM-03 · COMM-17). 댓글은 따로 받아요 */
@Serializable
data class PostDetail(
  val postId: Long,
  val author: PostAuthor,
  val content: String,
  @Serializable(with = BlankAsNullSerializer::class) val thumbnailUrl: String? = null,
  val likeCount: Int = 0,
  /** 대댓글 포함. 댓글을 달거나 답글을 지우면 화면에서 바로 고쳐요 */
  val commentCount: Int = 0,
  val likedByMe: Boolean = false,
  val regions: List<RegionSummary> = emptyList(),
  @Serializable(with = ServerDateTimeSerializer::class) val createdAt: Instant,
  val shareType: ShareType,
  /** 지워졌으면 null */
  val sharedCourse: SharedCourseSummary? = null,
  val sharedArchive: SharedArchiveSummary? = null,
  val deletedShare: List<DeletedShare>? = null,
  /** 글에 직접 붙인 사진 (ADR-080). 붙인 순서대로, 촬영 위치는 빠져서 와요 */
  val media: List<Media> = emptyList(),
) {
  val isCourseDeleted get() = shareType.includesCourse && (sharedCourse == null || deletedShare?.contains(DeletedShare.COURSE) == true)
  val isArchiveDeleted get() = shareType.includesArchive && (sharedArchive == null || deletedShare?.contains(DeletedShare.ARCHIVE) == true)

  /** 피드 카드에 되돌려 쓸 모양 (본문은 상세의 전체 글) */
  val summary get() = PostSummary(postId, author, content, thumbnailUrl, likeCount, commentCount, likedByMe, regions, createdAt)

  /** 아카이브 대표 사진과 코스 사진이 다르면 두 장, 아니면 대표 한 장 */
  val photoUrls: List<String>
    get() = listOfNotNull(sharedArchive?.coverImageUrl, sharedCourse?.thumbnailUrl, thumbnailUrl).distinct().take(2)
}

/** 좋아요 · 취소 결과 (COMM-07 · COMM-19) */
@Serializable
data class LikeResult(val postId: Long, val likeCount: Int, val likedByMe: Boolean)

/** 게시물 올리기 (COMM-04). tripId · archiveId 중 하나는 있어야 하고, 코스가 없으면 regionCodes 필수 */
@Serializable
data class PostCreateBody(
  val content: String,
  val tripId: Long? = null,
  val archiveId: Long? = null,
  /** 코스를 공유하면 서버가 일정에서 뽑아요 — 그땐 null */
  val regionCodes: List<String>? = null,
  /** 붙인 사진 (최대 10장, 사진만). 없으면 null */
  val mediaIds: List<Long>? = null,
)

@Serializable
data class ContentBody(val content: String)

/** 댓글 · 대댓글 상태 */
@Serializable
enum class CommentStatus { ACTIVE, DELETED }

/** 본문을 고친 적 있는지 (답글이 달려도 댓글의 updatedAt은 안 바뀌어요) */
private fun edited(createdAt: Instant, updatedAt: Instant?) =
  updatedAt != null && Duration.between(createdAt, updatedAt).seconds >= 1

/** 대댓글 (COMM-14). 지운 대댓글은 목록에서 아예 빠져요 */
@Serializable
data class PostReply(
  val replyId: Long,
  val parentCommentId: Long,
  val author: PostAuthor,
  /** 지웠으면 null */
  val content: String? = null,
  val status: CommentStatus = CommentStatus.ACTIVE,
  @Serializable(with = ServerDateTimeSerializer::class) val createdAt: Instant,
  @Serializable(with = ServerDateTimeSerializer::class) val updatedAt: Instant? = null,
) {
  val isEdited get() = edited(createdAt, updatedAt)
}

/** 댓글 (COMM-11). 지운 댓글도 자리는 남고 content가 null이에요 (ADR-007) */
@Serializable
data class PostComment(
  val commentId: Long,
  val author: PostAuthor,
  val content: String? = null,
  val status: CommentStatus = CommentStatus.ACTIVE,
  /** 살아 있는 대댓글 수 */
  val replyCount: Int = 0,
  /** 앞의 몇 개(3개)만 미리 와요. 나머지는 '답글 더 보기'로 */
  val replies: List<PostReply> = emptyList(),
  @Serializable(with = ServerDateTimeSerializer::class) val createdAt: Instant,
  @Serializable(with = ServerDateTimeSerializer::class) val updatedAt: Instant? = null,
) {
  val isDeleted get() = status == CommentStatus.DELETED || content == null
  val isEdited get() = edited(createdAt, updatedAt)
  /** 아직 안 보인 답글 수 */
  val hiddenReplyCount get() = maxOf(0, replyCount - replies.size)
}

/** 신고 사유 (ADR-046). 기타는 설명이 꼭 있어야 해요 */
@Serializable
enum class ReportReason(val label: String) {
  OBSCENE("음란하거나 선정적이에요"),
  ABUSE("욕설·비방이 있어요"),
  SPAM("스팸·광고예요"),
  @SerialName("FALSE_INFO") FALSE_INFO("거짓 정보예요"),
  ETC("기타"),
}

@Serializable
data class ReportBody(
  val reason: ReportReason,
  /** 기타면 필수, 200자까지 */
  val detail: String? = null,
)

/** 접수 결과 — 바로 조치되지 않고 운영자가 검토해요 */
@Serializable
data class ReportResult(val reportId: Long, val status: String)

/** 글쓰기에서 고를 내 아카이브 — ArchiveSummary 중 쓰는 것만 (iOS `ArchiveSummary`) */
@Serializable
data class MyArchiveSummary(
  val archiveId: Long,
  val title: String,
  val theme: ArchiveTheme,
  @Serializable(with = BlankAsNullSerializer::class) val coverImageUrl: String? = null,
  val itemCount: Int = 0,
  /** OWNER · EDITOR — 내가 만든(OWNER) 것만 공유할 수 있어요 */
  val myRole: String? = null,
  val linkedTripId: Long? = null,
) {
  val isMine get() = myRole == "OWNER"
}

/** 커뮤니티 요청 모음 */
object CommunityApi {
  private fun sortQuery(sort: PostSort, cursor: String?, size: Int) =
    listOf("sort" to sort.raw) + Query.cursor(cursor, size)

  /** 전체 피드 (COMM-01) */
  fun posts(sort: PostSort, cursor: String?, size: Int = PageSize.DEFAULT) =
    ApiRequest.cursor<PostSummary>("/posts", sortQuery(sort, cursor, size))

  /** 지역별 피드 (COMM-02). 코스에 들어 있었거나 직접 고른 지역이면 다 나와요. 404 REGION_NOT_FOUND */
  fun regionPosts(regionCode: String, sort: PostSort, cursor: String?, size: Int = PageSize.DEFAULT) =
    ApiRequest.cursor<PostSummary>("/regions/$regionCode/posts", sortQuery(sort, cursor, size))

  /** 상세 (COMM-03). 공유 원본만 지워졌으면 200 + deletedShare. 404 POST_NOT_FOUND */
  fun post(id: Long) = ApiRequest.of<PostDetail>(HttpMethod.GET, "/posts/$id")

  /** 올리기 (COMM-04). 400 INVALID_SHARE_TARGET · REGION_REQUIRED, 403 NOT_RESOURCE_OWNER, 404 TRIP/ARCHIVE/REGION_NOT_FOUND */
  fun createPost(body: PostCreateBody) = ApiRequest.of<PostDetail>(HttpMethod.POST, "/posts", body = ApiRequest.body(body))

  /** 본문만 고쳐요. 공유 대상 · 지역은 못 바꿔요 (ADR-045). 403 NOT_RESOURCE_OWNER */
  fun updatePost(id: Long, content: String) =
    ApiRequest.of<PostDetail>(HttpMethod.PATCH, "/posts/$id", body = ApiRequest.body(ContentBody(content)))

  /** 삭제 (COMM-06). 공유했던 코스 · 아카이브는 남아요 */
  fun deletePost(id: Long) = ApiRequest.execute(HttpMethod.DELETE, "/posts/$id")

  /** 좋아요 (COMM-07). 409 ALREADY_LIKED */
  fun likePost(id: Long) = ApiRequest.of<LikeResult>(HttpMethod.POST, "/posts/$id/like")

  /** 좋아요 취소 (COMM-19). 409 NOT_LIKED */
  fun unlikePost(id: Long) = ApiRequest.of<LikeResult>(HttpMethod.DELETE, "/posts/$id/like")

  // 댓글

  /** 댓글 목록 — 작성 순. 지운 댓글도 자리를 지켜요 */
  fun comments(postId: Long, cursor: String?, size: Int = PageSize.DEFAULT) =
    ApiRequest.cursor<PostComment>("/posts/$postId/comments", Query.cursor(cursor, size))

  /** 댓글 달기 (COMM-11) */
  fun createComment(postId: Long, content: String) =
    ApiRequest.of<PostComment>(HttpMethod.POST, "/posts/$postId/comments", body = ApiRequest.body(ContentBody(content)))

  /** 댓글 고치기 (COMM-12) */
  fun updateComment(id: Long, content: String) =
    ApiRequest.of<PostComment>(HttpMethod.PATCH, "/comments/$id", body = ApiRequest.body(ContentBody(content)))

  /** 댓글 지우기 (COMM-13). 자리는 남고 '삭제된 댓글'로 보여요 */
  fun deleteComment(id: Long) = ApiRequest.execute(HttpMethod.DELETE, "/comments/$id")

  /** 대댓글 목록 — 작성 순 */
  fun replies(commentId: Long, cursor: String?, size: Int = PageSize.DEFAULT) =
    ApiRequest.cursor<PostReply>("/comments/$commentId/replies", Query.cursor(cursor, size))

  /** 답글 달기 (COMM-14). 깊이는 1단계까지 */
  fun createReply(commentId: Long, content: String) =
    ApiRequest.of<PostReply>(HttpMethod.POST, "/comments/$commentId/replies", body = ApiRequest.body(ContentBody(content)))

  /** 답글 고치기 (COMM-15) */
  fun updateReply(id: Long, content: String) =
    ApiRequest.of<PostReply>(HttpMethod.PATCH, "/replies/$id", body = ApiRequest.body(ContentBody(content)))

  /** 답글 지우기 (COMM-16). 목록에서 빠져요 */
  fun deleteReply(id: Long) = ApiRequest.execute(HttpMethod.DELETE, "/replies/$id")

  // 신고 (COMM-10 · COMM-18). 409 ALREADY_REPORTED

  fun reportPost(id: Long, body: ReportBody) =
    ApiRequest.of<ReportResult>(HttpMethod.POST, "/posts/$id/reports", body = ApiRequest.body(body))

  fun reportComment(id: Long, body: ReportBody) =
    ApiRequest.of<ReportResult>(HttpMethod.POST, "/comments/$id/reports", body = ApiRequest.body(body))

  fun reportReply(id: Long, body: ReportBody) =
    ApiRequest.of<ReportResult>(HttpMethod.POST, "/replies/$id/reports", body = ApiRequest.body(body))

  // 공유한 코스 미리보기 · 가져오기 (COMM-03 · PLAN-12)

  /** 공유된 코스 미리보기 — 일정 주인이 아니어도 게시물을 거치면 볼 수 있어요. 404 POST_NOT_FOUND · TRIP_NOT_FOUND(원본 지워짐) */
  fun sharedCourse(postId: Long) = ApiRequest.of<TripDetail>(HttpMethod.GET, "/posts/$postId/course")

  /** 공유 코스를 내 일정으로 복사 — 장소 · 순서 · 메모까지, 일차는 시작일부터 다시 매겨요. 404 POST_NOT_FOUND · TRIP_NOT_FOUND */
  fun importCourse(postId: Long, body: CourseImportBody) =
    ApiRequest.of<TripDetail>(HttpMethod.POST, "/posts/$postId/course/import", body = ApiRequest.body(body))

  // 작성자 프로필 (COMM-20)

  /** 닉네임 · 사진 · 공개 게시물 수. 탈퇴 · 차단 회원은 404 USER_NOT_FOUND */
  fun userProfile(id: Long) = ApiRequest.of<PublicProfile>(HttpMethod.GET, "/users/$id")

  /** 그 사람이 올린 게시물, 최신순 */
  fun userPosts(id: Long, page: Int, size: Int = PageSize.DEFAULT) =
    ApiRequest.page<PostSummary>("/users/$id/posts", Query.page(page, size))

  /** 내가 올린 게시물, 최신순 (COMM-09. 지운 글은 빠져요) */
  fun myPosts(page: Int, size: Int = PageSize.DEFAULT) =
    ApiRequest.page<PostSummary>("/users/me/posts", Query.page(page, size))

  /** 내가 좋아요한 게시물, 최근에 누른 순 (COMM-08. 지워진 글은 빠져요) */
  fun myLikedPosts(page: Int, size: Int = PageSize.DEFAULT) =
    ApiRequest.page<PostSummary>("/users/me/likes", Query.page(page, size))

  /** 내 아카이브 + 함께 만드는 아카이브 (ARCH-03). myRole로 구분 */
  fun myArchives(cursor: String?, size: Int = PageSize.DEFAULT) =
    ApiRequest.cursor<MyArchiveSummary>("/archives", Query.cursor(cursor, size))
}

/** 공유 코스 가져오기 (PLAN-12). 시작일은 꼭, 제목을 비우면 원본 제목을 써요 */
@Serializable
data class CourseImportBody(
  @Serializable(with = ServerDateSerializer::class) val startDate: LocalDate,
  val title: String? = null,
)

/** 시작일에서 원본 일수만큼 — 시트에 '12.19 – 12.20'처럼 미리 보여 줘요 */
object CourseImport {
  fun endDate(start: LocalDate, courseStart: LocalDate, courseEnd: LocalDate): LocalDate =
    start.plusDays(maxOf(0L, java.time.temporal.ChronoUnit.DAYS.between(courseStart, courseEnd)))
}

/** 남이 보는 프로필 (COMM-20) */
@Serializable
data class PublicProfile(
  val userId: Long,
  val nickname: String,
  @Serializable(with = BlankAsNullSerializer::class) val profileImageUrl: String? = null,
  val postCount: Int = 0,
)

/** '방금 전' · '5분 전' · '3시간 전' · '어제' · '12월 3일' · '2025년 12월 3일' (iOS `Date.egRelative`) */
object RelativeTime {
  private val sameYear = DateTimeFormatter.ofPattern("M월 d일")
  private val otherYear = DateTimeFormatter.ofPattern("yyyy년 M월 d일")

  fun format(time: Instant, now: Instant = Instant.now()): String {
    val seconds = Duration.between(time, now).seconds
    if (seconds < 60) return "방금 전"
    if (seconds < 3600) return "${seconds / 60}분 전"
    val day = time.atZone(ApiDateCoding.zone).toLocalDate()
    val today = now.atZone(ApiDateCoding.zone).toLocalDate()
    if (day == today) return "${seconds / 3600}시간 전"
    if (day == today.minusDays(1)) return "어제"
    return day.format(if (day.year == today.year) sameYear else otherYear)
  }
}
