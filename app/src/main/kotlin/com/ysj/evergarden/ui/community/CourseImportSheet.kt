package com.ysj.evergarden.ui.community

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.community.CommunityApi
import com.ysj.evergarden.community.CourseImport
import com.ysj.evergarden.community.CourseImportBody
import com.ysj.evergarden.community.SharedCourseSummary
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGSheet
import com.ysj.evergarden.designsystem.EGType
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.planner.TripDetail
import com.ysj.evergarden.planner.TripFormatting
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.TripDetailKey
import com.ysj.evergarden.ui.planner.PlannerEvents
import com.ysj.evergarden.ui.planner.TripDateField
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * 공유 코스 가져오기 상태 (PLAN-12, iOS `ShareImportModel`)
 * 시작일만 고르면 원본 일수만큼 내 일정이 생겨요 (장소 · 순서 · 메모 복사, 원본은 그대로)
 */
class CourseImportState(private val postId: Long) {
  var isWorking by mutableStateOf(false)
    private set
  /** 시트 안에 보여 줄 실패 안내 */
  var problem by mutableStateOf<String?>(null)
    private set
  /** 원본이나 게시물이 그사이 지워졌어요 — 상세를 새로 받아 '삭제된 …' 카드로 바꿔요 */
  var sourceGone by mutableStateOf(false)
    private set

  suspend fun import(start: LocalDate): TripDetail? {
    if (isWorking) return null
    isWorking = true
    problem = null
    return try {
      Api.client.data(CommunityApi.importCourse(postId, CourseImportBody(start)))
    } catch (e: ApiError) {
      when (e.code) {
        ApiErrorCode.POST_NOT_FOUND -> {
          problem = "게시물이 지워져서 가져올 수 없어요."
          sourceGone = true
        }
        ApiErrorCode.TRIP_NOT_FOUND -> {
          problem = "작성자가 원본 일정을 지워서 가져올 수 없어요."
          sourceGone = true
        }
        else -> problem = e.fieldErrors["startDate"] ?: e.userMessage
      }
      null
    } finally {
      isWorking = false
    }
  }
}

/**
 * "언제 떠나세요?" — 시작일 → 기간 미리보기 → 가져오기 (iOS `CourseImportSheet`)
 * 가져오면 시트를 닫고 만든 일정 상세를 열어요. 플래너 목록도 새로 받아요
 */
@Composable
fun CourseImportSheet(postId: Long, course: SharedCourseSummary, onDismiss: () -> Unit, onSourceGone: () -> Unit) {
  val state = remember(postId) { CourseImportState(postId) }
  val scope = rememberCoroutineScope()
  val backStack = LocalBackStack.current
  var start by remember { mutableStateOf(TripFormatting.today()) }
  val end = CourseImport.endDate(start, course.startDate, course.endDate)

  LaunchedEffect(state.sourceGone) { if (state.sourceGone) onSourceGone() }

  EGSheet("언제 떠나세요?", onDismiss) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(
        "시작일만 정하면 ${TripFormatting.length(course.startDate, course.endDate)} 일정이 맞춰져요.",
        style = EGFont.body(13.sp),
        color = EG.textSecondary,
      )
      Text("여행 시작일", style = EGType.label, color = EG.textBody)
      TripDateField(start, { start = it }, Modifier.fillMaxWidth(), label = "여행 시작일")
      Text(
        "${TripFormatting.period(start, end)} · ${course.placeCount}곳이 내 일정으로 복사돼요",
        style = EGFont.body(13.sp),
        color = Color(0xFF2F5A27),
        modifier = Modifier
          .fillMaxWidth()
          .background(Color(0xFFE3F0DC), RoundedCornerShape(14.dp))
          .padding(horizontal = 12.dp, vertical = 10.dp),
      )
      Text("장소와 순서 · 메모가 복사되고, 원본은 바뀌지 않아요.", style = EGFont.body(12.sp), color = EG.textSecondary)

      state.problem?.let { ImportProblem(it) }

      EGButton(
        if (state.isWorking) "가져오는 중…" else "가져오기",
        {
          scope.launch {
            val trip = state.import(start) ?: return@launch
            PlannerEvents.rememberCreated(trip)
            PlannerEvents.changed()
            PlannerEvents.messageForDetail("코스를 내 일정으로 가져왔어요")
            onDismiss()
            backStack.add(TripDetailKey(trip.tripId))
          }
        },
        Modifier.fillMaxWidth().padding(top = 4.dp),
        role = EGButtonRole.PRIMARY,
        size = EGButtonSize.LARGE,
        enabled = !state.isWorking && !state.sourceGone,
      )
    }
  }
}

/** 시트 안 실패 안내 (분홍 상자) */
@Composable
internal fun ImportProblem(text: String) {
  Row(
    Modifier.fillMaxWidth().background(EG.errorTint, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    EGIcon(R.drawable.ic_alert, tint = EG.errorEmphasis, size = 16.dp)
    Text(text, style = EGFont.body(13.sp), color = EG.textBody)
  }
}
