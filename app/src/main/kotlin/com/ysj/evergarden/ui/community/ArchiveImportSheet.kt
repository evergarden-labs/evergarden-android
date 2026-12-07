package com.ysj.evergarden.ui.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.archive.ArchiveApi
import com.ysj.evergarden.archive.ArchiveDetail
import com.ysj.evergarden.community.SharedArchiveSummary
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGFieldMessage
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGSheet
import com.ysj.evergarden.designsystem.EGTextField
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.ui.ArchiveDetailKey
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.archive.ArchiveEvents
import kotlinx.coroutines.launch

/**
 * 공유 아카이브 틀 가져오기 상태 (ARCH-16, iOS `ShareImportModel.importArchive`)
 * 테마 · 배치 · 스티커만 복사돼요. 사진 · 영상 · 캡션은 빠져요
 */
class ArchiveImportState(private val postId: Long) {
  var isWorking by mutableStateOf(false)
    private set
  var problem by mutableStateOf<String?>(null)
    private set
  /** 원본이나 게시물이 그사이 지워졌어요 */
  var sourceGone by mutableStateOf(false)
    private set

  suspend fun import(title: String): ArchiveDetail? {
    val name = title.trim()
    if (isWorking || name.isEmpty() || name.length > MAX_TITLE) return null
    isWorking = true
    problem = null
    return try {
      Api.client.data(ArchiveApi.importArchive(postId, name)).also { ArchiveEvents.changed() }
    } catch (e: ApiError) {
      when (e.code) {
        ApiErrorCode.POST_NOT_FOUND -> {
          problem = "게시물이 지워져서 가져올 수 없어요."
          sourceGone = true
        }
        ApiErrorCode.ARCHIVE_NOT_FOUND -> {
          problem = "작성자가 원본 아카이브를 지워서 틀을 가져올 수 없어요."
          sourceGone = true
        }
        else -> problem = e.fieldErrors["title"] ?: e.userMessage
      }
      null
    } finally {
      isWorking = false
    }
  }

  companion object {
    const val MAX_TITLE = 60
  }
}

/**
 * "이 틀로 만들어요" — 가져오는 것 · 빠지는 것 → 내 아카이브 이름 → 만들기 (iOS `ArchiveImportSheet`)
 * 만들면 시트를 닫고 만든 아카이브를 열어요. 아카이브 목록도 새로 받아요
 */
@Composable
fun ArchiveImportSheet(postId: Long, archive: SharedArchiveSummary, onDismiss: () -> Unit, onSourceGone: () -> Unit) {
  val state = remember(postId) { ArchiveImportState(postId) }
  val scope = rememberCoroutineScope()
  val backStack = LocalBackStack.current
  // 처음엔 원본 이름으로 채워 둬요 (그대로 만들어도 돼요)
  var title by remember { mutableStateOf(archive.title.take(ArchiveImportState.MAX_TITLE)) }
  val trimmed = title.trim()
  val titleProblem = when {
    trimmed.isEmpty() -> "이름을 써 주세요"
    trimmed.length > ArchiveImportState.MAX_TITLE -> "${ArchiveImportState.MAX_TITLE}자까지 쓸 수 있어요"
    else -> null
  }

  LaunchedEffect(state.sourceGone) { if (state.sourceGone) onSourceGone() }

  EGSheet("이 틀로 만들어요", onDismiss) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Column(
        Modifier
          .fillMaxWidth()
          .background(EG.surface, RoundedCornerShape(14.dp))
          .border(1.5.dp, EG.lineMuted, RoundedCornerShape(14.dp))
          .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        CheckRow("테마: ${archive.theme.label}", included = true)
        CheckRow("사진 자리와 배치 · 스티커", included = true)
        CheckRow("사진 · 영상 · 캡션", included = false)
      }
      EGTextField(
        "내 아카이브 이름",
        title,
        { title = it },
        placeholder = "예) 나의 부산 여행",
        message = if (trimmed.isEmpty()) null else titleProblem?.let { EGFieldMessage.Error(it) },
        maxLength = ArchiveImportState.MAX_TITLE,
      )
      Text("빈 자리에 내 사진을 채워 넣으면 돼요.", style = EGFont.body(12.sp), color = EG.textSecondary)

      state.problem?.let { ImportProblem(it) }

      EGButton(
        if (state.isWorking) "만드는 중…" else "만들기",
        {
          scope.launch {
            val created = state.import(title) ?: return@launch
            ArchiveEvents.rememberCreated(created)
            ArchiveEvents.messageForDetail("틀을 가져와 아카이브를 만들었어요")
            onDismiss()
            backStack.add(ArchiveDetailKey(created.summary))
          }
        },
        Modifier.fillMaxWidth().padding(top = 4.dp),
        role = EGButtonRole.PRIMARY,
        size = EGButtonSize.LARGE,
        enabled = !state.isWorking && !state.sourceGone && titleProblem == null,
      )
    }
  }
}

@Composable
private fun CheckRow(text: String, included: Boolean) {
  Row(
    Modifier.semantics(mergeDescendants = true) { contentDescription = if (included) "가져옴: $text" else "빠짐: $text" },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    EGIcon(
      if (included) R.drawable.ic_check else R.drawable.ic_close,
      tint = if (included) EG.green else EG.textSecondary,
      size = 12.dp,
      modifier = Modifier.padding(horizontal = 2.dp),
    )
    Text(
      text,
      style = EGFont.body(13.sp),
      color = if (included) EG.textBody else EG.textSecondary,
      modifier = Modifier.clearAndSetSemantics {},
    )
  }
}
