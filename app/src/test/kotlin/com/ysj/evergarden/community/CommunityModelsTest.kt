package com.ysj.evergarden.community

import com.ysj.evergarden.archive.ArchiveTheme
import com.ysj.evergarden.network.ApiDateCoding
import com.ysj.evergarden.network.ApiJson
import com.ysj.evergarden.ui.community.ReportTarget
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityModelsTest {
  private fun kst(text: String) = LocalDateTime.parse(text).atZone(ApiDateCoding.zone).toInstant()

  @Test
  fun `상세 — 원본이 지워진 공유와 사진 고르기`() {
    val json = """
      {"postId":3,"author":{"userId":2,"nickname":"바다정원사","profileImageUrl":""},
       "content":"국밥에서 노을까지","thumbnailUrl":"https://a/cover.jpg","likeCount":4,"commentCount":2,
       "likedByMe":true,"regions":[{"code":"26","name":"부산광역시","level":"SIDO"}],
       "createdAt":"2026-12-01T10:00:00","shareType":"BOTH",
       "sharedCourse":null,
       "sharedArchive":{"archiveId":8,"title":"부산","theme":"POLAROID","coverImageUrl":"https://a/cover.jpg","itemCount":12},
       "deletedShare":["COURSE"],"updatedAt":"2026-12-02T10:00:00"}
    """.trimIndent()
    val post = ApiJson.decodeFromString<PostDetail>(json)
    assertNull(post.author.profileImageUrl)
    assertTrue(post.isCourseDeleted)
    assertFalse(post.isArchiveDeleted)
    // 아카이브 대표 사진과 게시물 대표가 같으면 한 장만
    assertEquals(listOf("https://a/cover.jpg"), post.photoUrls)
    assertEquals(4, post.summary.likeCount)
    assertEquals(ArchiveTheme.POLAROID, post.sharedArchive?.theme)
  }

  @Test
  fun `댓글 — 지운 자리 · 수정됨 · 안 보인 답글 수`() {
    val json = """
      {"commentId":10,"author":{"userId":5,"nickname":"솔"},"content":null,"status":"DELETED","replyCount":5,
       "replies":[{"replyId":11,"parentCommentId":10,"author":{"userId":2,"nickname":"바다"},"content":"네!",
                   "status":"ACTIVE","createdAt":"2026-12-01T10:00:00","updatedAt":"2026-12-01T10:05:00"}],
       "createdAt":"2026-12-01T09:00:00","updatedAt":"2026-12-01T09:00:00.4"}
    """.trimIndent()
    val comment = ApiJson.decodeFromString<PostComment>(json)
    assertTrue(comment.isDeleted)
    assertFalse(comment.isEdited)
    assertTrue(comment.replies.single().isEdited)
    assertEquals(4, comment.hiddenReplyCount)
  }

  @Test
  fun `상대 시간`() {
    val now = kst("2026-12-07T15:00:00")
    assertEquals("방금 전", RelativeTime.format(kst("2026-12-07T14:59:30"), now))
    assertEquals("12분 전", RelativeTime.format(kst("2026-12-07T14:48:00"), now))
    assertEquals("3시간 전", RelativeTime.format(kst("2026-12-07T11:30:00"), now))
    assertEquals("어제", RelativeTime.format(kst("2026-12-06T23:00:00"), now))
    assertEquals("12월 1일", RelativeTime.format(kst("2026-12-01T08:00:00"), now))
    assertEquals("2025년 3월 9일", RelativeTime.format(kst("2025-03-09T08:00:00"), now))
  }

  @Test
  fun `신고 대상 한 줄은 첫 줄 24자까지`() {
    val target = ReportTarget(ReportTarget.Kind.COMMENT, 1, "솔", "\n가나다라마바사아자차카타파하가나다라마바사아자차카\n둘째 줄")
    assertEquals("솔님의 댓글 · \"가나다라마바사아자차카타파하가나다라마바사아자차…\"", target.subject)
    assertEquals("솔님의 게시물 · 짧은 글", ReportTarget(ReportTarget.Kind.POST, 1, "솔", "짧은 글").subject)
  }

  @Test
  fun `올리기 본문 — 코스를 공유하면 지역을 보내지 않아요`() {
    val body = ApiJson.encodeToString(PostCreateBody.serializer(), PostCreateBody("좋았어요", tripId = 9))
    assertEquals("""{"content":"좋았어요","tripId":9}""", body)
    val report = ApiJson.encodeToString(ReportBody.serializer(), ReportBody(ReportReason.FALSE_INFO))
    assertEquals("""{"reason":"FALSE_INFO"}""", report)
  }

  @Test
  fun `코스 가져오기 — 시작일에서 원본 일수만큼, 본문은 날짜만`() {
    val start = LocalDate.parse("2026-12-30")
    // 2박 3일 → 해를 넘겨도 3일
    assertEquals(LocalDate.parse("2027-01-01"), CourseImport.endDate(start, LocalDate.parse("2026-03-01"), LocalDate.parse("2026-03-03")))
    // 당일치기
    assertEquals(start, CourseImport.endDate(start, LocalDate.parse("2026-03-01"), LocalDate.parse("2026-03-01")))
    val body = ApiJson.encodeToString(CourseImportBody.serializer(), CourseImportBody(start))
    assertEquals("""{"startDate":"2026-12-30"}""", body)
  }

  @Test
  fun `작성자 프로필 — 빈 사진은 없음으로`() {
    val profile = ApiJson.decodeFromString<PublicProfile>("""{"userId":2,"nickname":"바다","profileImageUrl":"","postCount":3}""")
    assertNull(profile.profileImageUrl)
    assertEquals(3, profile.postCount)
  }
}
