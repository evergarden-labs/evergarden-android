package com.ysj.evergarden.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.ysj.evergarden.planner.TripSummary
import com.ysj.evergarden.archive.ArchiveSummary
import com.ysj.evergarden.auth.MyProfile
import com.ysj.evergarden.capsule.CapsuleReply
import com.ysj.evergarden.community.PostSummary
import com.ysj.evergarden.community.SharedArchiveSummary
import com.ysj.evergarden.community.SharedCourseSummary
import com.ysj.evergarden.garden.UserGardenObject
import com.ysj.evergarden.planner.PlaceSummary
import com.ysj.evergarden.planner.RegionSummary
import com.ysj.evergarden.ui.archive.ArchiveCreateScreen
import com.ysj.evergarden.ui.archive.ArchiveDetailScreen
import com.ysj.evergarden.ui.capsule.TimeCapsuleCreateScreen
import com.ysj.evergarden.ui.capsule.TimeCapsuleDetailScreen
import com.ysj.evergarden.ui.community.AuthorProfileScreen
import com.ysj.evergarden.ui.garden.GardenCollectionScreen
import com.ysj.evergarden.ui.garden.GardenObjectDetailScreen
import com.ysj.evergarden.ui.garden.RegionDetailScreen
import com.ysj.evergarden.ui.garden.TravelMapScreen
import com.ysj.evergarden.ui.community.SharedArchiveScreen
import com.ysj.evergarden.ui.community.PostComposeScreen
import com.ysj.evergarden.ui.community.PostDetailScreen
import com.ysj.evergarden.ui.community.PostEditScreen
import com.ysj.evergarden.ui.community.SharedCourseScreen
import com.ysj.evergarden.ui.my.LikedPostsScreen
import com.ysj.evergarden.ui.my.MyPostsScreen
import com.ysj.evergarden.ui.my.ProfileEditScreen
import com.ysj.evergarden.ui.my.WithdrawScreen
import com.ysj.evergarden.ui.notification.NotificationListScreen
import com.ysj.evergarden.ui.notification.NotificationSettingsScreen
import com.ysj.evergarden.ui.planner.AutoArrangeScreen
import com.ysj.evergarden.ui.planner.NearbyPlacesScreen
import com.ysj.evergarden.ui.planner.PlaceDetailScreen
import com.ysj.evergarden.ui.planner.PlaceSearchScreen
import com.ysj.evergarden.ui.planner.TripCreateScreen
import com.ysj.evergarden.ui.planner.TripDetailScreen
import com.ysj.evergarden.ui.tabs.MainTabsScreen
import kotlinx.serialization.Serializable

/** 화면 주소 — 하단 탭 화면 */
@Serializable
data object MainTabs : NavKey

/** 일정 상세 (PLAN-03) */
@Serializable
data class TripDetailKey(val tripId: Long) : NavKey

/** 새 일정 만들기 (PLAN-01) */
@Serializable
data object TripCreateKey : NavKey

/** 장소 검색 · 일정에 담기 (PLAN-06 · PLAN-02) */
@Serializable
data class PlaceSearchKey(val tripId: Long, val dayNumber: Int) : NavKey

/** 장소 상세 (PLAN-07). [fromSearch]면 아래에 '일정에 추가' (장소 검색이 고른 날에 담아요) */
@Serializable
data class PlaceDetailKey(val summary: PlaceSummary, val fromSearch: Boolean = false, val allowsAddToTrip: Boolean = false) : NavKey

/** 주변 5km 추천 (PLAN-08) */
@Serializable
data class NearbyPlacesKey(val tripId: Long, val dayNumber: Int) : NavKey

/** AI 순서 정리 미리보기 (보던 날부터) */
@Serializable
data class AutoArrangeKey(val tripId: Long, val dayNumber: Int) : NavKey

/** 게시물 상세 (COMM-03). 피드 요약을 먼저 보여 주고 상세를 받아요. 프로필에서 열면 [opensAuthor] = false */
@Serializable
data class PostDetailKey(val summary: PostSummary, val opensAuthor: Boolean = true) : NavKey

/** 게시물 쓰기 (COMM-04). 일정 상세의 '코스 공유'로 열면 [course]를 미리 골라 둬요 */
@Serializable
data class PostComposeKey(val course: TripSummary? = null) : NavKey

/** 게시물 본문 고치기 (COMM-05) */
@Serializable
data class PostEditKey(val postId: Long, val original: String) : NavKey

/** 게시물에 공유된 코스 미리보기 (COMM-03). 내 글이면 가져오기를 숨겨요 */
@Serializable
data class SharedCourseKey(val postId: Long, val course: SharedCourseSummary, val authorName: String, val canImport: Boolean) : NavKey

/** 작성자 프로필 (COMM-20) */
@Serializable
data class AuthorProfileKey(val userId: Long) : NavKey

/** 화면 어디서나 다음 화면을 쌓거나 뒤로 갈 때 써요 */
@Serializable
data class SharedArchiveKey(val postId: Long, val archive: SharedArchiveSummary, val authorName: String, val canImport: Boolean) : NavKey

/** 아카이브 보기 — 목록에서 받은 요약으로 머리띠를 먼저 그려요 */
@Serializable
data class ArchiveDetailKey(val summary: ArchiveSummary) : NavKey

@Serializable
data object ArchiveCreateKey : NavKey

/** 프로필 수정 (MY-02) */
@Serializable
data class ProfileEditKey(val profile: MyProfile) : NavKey

/** 내 게시물 (COMM-09) */
@Serializable
data object MyPostsKey : NavKey

/** 좋아요한 게시물 (COMM-08) */
@Serializable
data object LikedPostsKey : NavKey

/** 회원 탈퇴 (AUTH-04) */
@Serializable
data class WithdrawKey(val profile: MyProfile) : NavKey

/** 알림 (NOTI-01) */
@Serializable
data object NotificationListKey : NavKey

/** 알림 설정 (NOTI-03) */
@Serializable
data object NotificationSettingsKey : NavKey

/** 타임캡슐 상세 (TC-03 · TC-05 · TC-06 · TC-07) */
@Serializable
data class TimeCapsuleDetailKey(val capsuleId: Long) : NavKey

/** 타임캡슐 만들기 (TC-01). 열어본 캡슐에서 답장으로 왔으면 그 캡슐 제목과 받을 사람 */
@Serializable
data class TimeCapsuleCreateKey(val replyTo: CapsuleReply?) : NavKey

/** 장소를 일정에 담다가 새 여행 만들기 — 만들면 담던 화면으로 돌아가요 */
@Serializable
data object TripCreateForPlaceKey : NavKey

/** 여행 지도 · 지역 인증 (MAP-01 · 02) */
@Serializable
data object TravelMapKey : NavKey

/** 정원 도감 (GARDEN-01) */
@Serializable
data object GardenCollectionKey : NavKey

/** 식물 상세 (GARDEN-01) */
@Serializable
data class GardenObjectDetailKey(val plant: UserGardenObject) : NavKey

/** 지역 상세 (MAP-03). 지도에서 넘겨받은 마지막 인증일(epoch 밀리초)은 상세 응답에 없어서 같이 넘겨요 */
@Serializable
data class RegionDetailKey(val region: RegionSummary, val lastVisitedAtMillis: Long? = null) : NavKey

val LocalBackStack = staticCompositionLocalOf<NavBackStack<NavKey>> { error("MainNavigation 밖에서는 쓸 수 없어요") }

/**
 * 앱의 화면 쌓기. 하단 탭은 [MainTabs] 한 화면 안에서 바뀌고, 상세 화면은 그 위로 쌓여요 (탭 바가 가려져요).
 * 로그인 · 온보딩 분기는 그 앞의 [com.ysj.evergarden.app.RootScreen]이 해요.
 */
@Composable
fun MainNavigation() {
  val backStack = rememberNavBackStack(MainTabs)

  CompositionLocalProvider(LocalBackStack provides backStack) {
    NavDisplay(
      backStack = backStack,
      onBack = { backStack.removeLastOrNull() },
      // 화면마다 상태 저장 · 뷰모델을 따로 두고, 화면이 빠지면 같이 정리해요
      entryDecorators = listOf(
        rememberSaveableStateHolderNavEntryDecorator(),
        rememberViewModelStoreNavEntryDecorator(),
      ),
      entryProvider = entryProvider {
        entry<MainTabs> { MainTabsScreen() }
        entry<TripDetailKey> { key -> TripDetailScreen(key.tripId) }
        entry<TripCreateKey> { TripCreateScreen() }
        entry<TripCreateForPlaceKey> { TripCreateScreen(forPlace = true) }
        entry<TravelMapKey> { TravelMapScreen() }
        entry<GardenCollectionKey> { GardenCollectionScreen() }
        entry<GardenObjectDetailKey> { key -> GardenObjectDetailScreen(key.plant) }
        entry<RegionDetailKey> { key -> RegionDetailScreen(key.region, key.lastVisitedAtMillis) }
        entry<PlaceSearchKey> { key -> PlaceSearchScreen(key.tripId, key.dayNumber) }
        entry<PlaceDetailKey> { key -> PlaceDetailScreen(key.summary, key.fromSearch, key.allowsAddToTrip) }
        entry<NearbyPlacesKey> { key -> NearbyPlacesScreen(key.tripId, key.dayNumber) }
        entry<AutoArrangeKey> { key -> AutoArrangeScreen(key.tripId, key.dayNumber) }
        entry<PostDetailKey> { key -> PostDetailScreen(key.summary, key.opensAuthor) }
        entry<PostComposeKey> { key -> PostComposeScreen(key.course) }
        entry<PostEditKey> { key -> PostEditScreen(key.postId, key.original) }
        entry<SharedCourseKey> { key -> SharedCourseScreen(key.postId, key.course, key.authorName, key.canImport) }
        entry<AuthorProfileKey> { key -> AuthorProfileScreen(key.userId) }
        entry<SharedArchiveKey> { key -> SharedArchiveScreen(key.postId, key.archive, key.authorName, key.canImport) }
        entry<ArchiveDetailKey> { key -> ArchiveDetailScreen(key.summary) }
        entry<ArchiveCreateKey> { ArchiveCreateScreen() }
        entry<ProfileEditKey> { key -> ProfileEditScreen(key.profile) }
        entry<MyPostsKey> { MyPostsScreen() }
        entry<LikedPostsKey> { LikedPostsScreen() }
        entry<WithdrawKey> { key -> WithdrawScreen(key.profile) }
        entry<NotificationListKey> { NotificationListScreen() }
        entry<NotificationSettingsKey> { NotificationSettingsScreen() }
        entry<TimeCapsuleDetailKey> { key -> TimeCapsuleDetailScreen(key.capsuleId) }
        entry<TimeCapsuleCreateKey> { key -> TimeCapsuleCreateScreen(key.replyTo) }
      },
    )
  }
}
