package com.ysj.evergarden.ui.archive

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ysj.evergarden.R
import com.ysj.evergarden.archive.ArchiveApi
import com.ysj.evergarden.archive.ArchiveRealtime
import com.ysj.evergarden.archive.CollaborationStatus
import com.ysj.evergarden.archive.Collaborator
import com.ysj.evergarden.archive.CollaboratorRole
import com.ysj.evergarden.archive.CollaboratorStatus
import com.ysj.evergarden.capsule.TimeCapsuleApi
import com.ysj.evergarden.community.PublicProfile
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGBanner
import com.ysj.evergarden.designsystem.EGBannerKind
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGConfirmDialog
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGSearchField
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiDateCoding
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 함께 꾸미는 사람 상태 (ARCH-10 · 11 · 13, iOS `ArchiveMembersModel`)
 * - 초대는 만든 사람만, 공동 편집 중이거나 혼자일 때. 정확히 같은 닉네임만 찾아져요
 * - 처음 초대하면 공동 편집이 열려요(OPEN) — 초대한 뒤 상세를 다시 받아 참여자 · 상태를 맞춰요
 * - 종료(만든 사람) · 나가기(함께 편집하는 사람)는 실시간 연결도 끊어요
 */
class ArchiveMembersModel(val archive: ArchiveDetailViewModel, private val scope: CoroutineScope) {
  data class Problem(val title: String, val message: String)
  enum class InviteState { NONE, JOINED, INVITED }

  var query by mutableStateOf("")
    private set
  var results by mutableStateOf<List<PublicProfile>>(emptyList())
    private set
  /** 마지막으로 찾은 닉네임 (결과 없음 안내용). null이면 아직 안 찾음 */
  var searchedNickname by mutableStateOf<String?>(null)
    private set
  var isSearching by mutableStateOf(false)
    private set
  var invitingId by mutableStateOf<Long?>(null)
    private set
  var isWorking by mutableStateOf(false)
    private set
  var problem by mutableStateOf<Problem?>(null)

  private var searchJob: Job? = null

  val isOwner get() = archive.detail?.myRole == CollaboratorRole.OWNER
  val isClosed get() = archive.isReadOnly
  val canInvite get() = isOwner && !isClosed
  val trimmedQuery get() = query.trim()

  private val collaborators get() = archive.detail?.collaborators.orEmpty()

  /** 참여 중 — 만든 사람 먼저, 그다음 들어온 순서 */
  val joined: List<Collaborator>
    get() = collaborators.filter { it.status == CollaboratorStatus.JOINED }
      .sortedWith(compareBy<Collaborator> { it.role != CollaboratorRole.OWNER }.thenBy { it.joinedAt ?: Instant.MIN })

  /** 답을 기다리는 중 — 최근 초대 먼저 */
  val pending: List<Collaborator>
    get() = collaborators.filter { it.status == CollaboratorStatus.INVITED }.sortedByDescending { it.invitedAt ?: Instant.MIN }

  fun isMe(userId: Long) = userId == archive.myUserId

  /** 접속해 있는지는 실시간 연결이 살아 있을 때만 알 수 있어요 */
  val hasPresence get() = archive.realtime.state == ArchiveRealtime.State.LIVE

  fun isOnline(userId: Long) = archive.realtime.activeEditors.any { it.userId == userId }

  fun inviteState(userId: Long) = when (collaborators.firstOrNull { it.userId == userId }?.status) {
    CollaboratorStatus.JOINED -> InviteState.JOINED
    CollaboratorStatus.INVITED -> InviteState.INVITED
    else -> InviteState.NONE
  }

  /** 다른 사람이 수락 · 거절 · 나가기 한 건 실시간으로 오지 않아요 — 열 때마다 새로 받아요 */
  suspend fun refresh() = archive.load()

  // 찾기 · 초대

  fun updateQuery(value: String) {
    query = value
    runSearch(now = false)
  }

  /** 글자를 멈추고 잠깐 뒤에 찾아요 (정확히 같은 닉네임만 나와서 글자마다 찾을 필요 없음) */
  fun runSearch(now: Boolean) {
    searchJob?.cancel()
    searchJob = scope.launch {
      if (!now) delay(450)
      search()
    }
  }

  private suspend fun search() {
    val nickname = trimmedQuery
    if (nickname.isEmpty()) {
      results = emptyList()
      searchedNickname = null
      return
    }
    isSearching = true
    try {
      val found = Api.client.data(TimeCapsuleApi.searchUsers(nickname))
      if (nickname != trimmedQuery) return
      results = found
      searchedNickname = nickname
    } catch (e: ApiError) {
      problem = Problem("찾지 못했어요.", e.userMessage)
    } finally {
      isSearching = false
    }
  }

  fun invite(profile: PublicProfile) {
    if (invitingId != null) return
    invitingId = profile.userId
    problem = null
    scope.launch {
      try {
        Api.client.data(ArchiveApi.inviteCollaborator(archive.archiveId, profile.userId))
      } catch (e: ApiError) {
        problem = when (e.code) {
          // 목록만 다시 받으면 버튼이 맞게 바뀌어요
          ApiErrorCode.ALREADY_INVITED, ApiErrorCode.ALREADY_COLLABORATOR -> null
          ApiErrorCode.USER_NOT_FOUND -> Problem("이 사용자를 찾을 수 없어요.", "탈퇴했거나 닉네임이 바뀌었을 수 있어요.")
          ApiErrorCode.COLLABORATION_CLOSED -> Problem("공동 편집이 끝난 아카이브예요.", "더 초대할 수 없어요.")
          else -> Problem("초대하지 못했어요.", e.userMessage)
        }
      }
      // 처음 초대하면 공동 편집이 열려요 — 상세를 다시 받아 참여자 · 상태를 맞춰요
      archive.load()
      invitingId = null
    }
  }

  // 종료 · 나가기

  /** 공동 편집 끝내기 (만든 사람). 끝나면 모두 보기만 해요 */
  suspend fun closeCollaboration(): Boolean {
    isWorking = true
    try {
      archive.apply(Api.client.data(ArchiveApi.closeCollaboration(archive.archiveId)))
      archive.stopRealtime()
      return true
    } catch (e: ApiError) {
      problem = Problem("공동 편집을 끝내지 못했어요.", e.userMessage)
      archive.load()
      return false
    } finally {
      isWorking = false
    }
  }

  /** 이 아카이브에서 나가기 (함께 편집하는 사람). 내 목록에서 빠져요 */
  suspend fun leave(): Boolean {
    isWorking = true
    try {
      Api.client.execute(ArchiveApi.leaveCollaboration(archive.archiveId))
      archive.stopRealtime()
      return true
    } catch (e: ApiError) {
      problem = Problem("나가지 못했어요.", e.userMessage)
      return false
    } finally {
      isWorking = false
    }
  }
}

/** 함께 꾸미는 사람 동그라미 색 — 같은 사람은 어느 화면에서나 같은 색 */
object ArchiveMemberColors {
  private val palette = listOf(
    Color(0xFFF4A9A3), Color(0xFF8CC47E), Color(0xFFF9D58C),
    Color(0xFFDDE6F0), Color(0xFFE3F0DC), Color(0xFFE8C7E6),
  )

  fun color(userId: Long): Color = palette[Math.floorMod(userId, palette.size.toLong()).toInt()]
}

private val Online = Color(0xFF3FA34D)
private val Danger = Color(0xFFB3261E)
private val Waiting = Color(0xFFA0521A)
private val OwnerTag = Color(0xFFF9D58C)
private val EditorTag = Color(0xFFEFE6D8)
private val PendingCard = Color(0xFFFFFDF8)
private val ShortDate = DateTimeFormatter.ofPattern("MM.dd").withZone(ApiDateCoding.zone)

/**
 * 함께 꾸미는 사람 (iOS `ArchiveMembersView`, 디자인 '4 아카이브 › ArchiveMembers')
 * 초대하기(만든 사람) → 참여 중 → 답을 기다리는 중 → 규칙 안내 → 공동 편집 종료 / 나가기
 * - 디자인의 "3시간 전에 편집"은 서버가 주지 않아서, 접속 중이 아니면 들어온 날을 보여요
 */
@Composable
fun ArchiveMembersScreen(archive: ArchiveDetailViewModel, onClose: () -> Unit, onLeft: () -> Unit, onClosed: () -> Unit) {
  val scope = rememberCoroutineScope()
  val model = remember(archive) { ArchiveMembersModel(archive, scope) }
  var confirm by remember { mutableStateOf(false) }

  LaunchedEffect(model) { model.refresh() }
  // 시스템 뒤로 — 꾸미기보다 나중에 그려서 이게 먼저 받아요
  BackHandler(enabled = !model.isWorking) { onClose() }

  Column(
    Modifier
      .fillMaxSize()
      .egPixelBackground(EGPattern.ARCHIVE)
      .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
      .windowInsetsPadding(WindowInsets.statusBars)
      .imePadding(),
  ) {
    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      Box(
        Modifier
          .size(44.dp)
          .clickable(enabled = !model.isWorking, role = Role.Button, onClick = onClose)
          .semantics { contentDescription = "뒤로" },
        contentAlignment = Alignment.Center,
      ) { EGIcon(R.drawable.ic_back, tint = EG.textBody, size = 19.dp) }
      Column(Modifier.padding(start = 4.dp)) {
        Text("함께 꾸미는 사람", style = EGFont.display(24.sp), color = EG.textBody, modifier = Modifier.semantics { heading() })
        Text(
          "${archive.title} · ${archive.theme.label}",
          style = EGFont.body(12.sp),
          color = EG.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Column(
      Modifier
        .weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      if (model.canInvite) InviteSection(model)
      JoinedSection(model)
      if (model.pending.isNotEmpty()) PendingSection(model)
      model.problem?.let { EGBanner(EGBannerKind.ERROR, it.message, title = it.title) }
      Text(
        ruleText(model),
        style = EGFont.body(12.sp).copy(lineHeight = 18.sp),
        color = EG.textSecondary,
        modifier = Modifier
          .fillMaxWidth()
          .background(EG.surfaceSunken, RoundedCornerShape(14.dp))
          .padding(horizontal = 14.dp, vertical = 12.dp),
      )
      dangerLabel(model)?.let { label ->
        EGButton(
          { confirm = true },
          Modifier.fillMaxWidth(),
          role = EGButtonRole.SECONDARY,
          enabled = !model.isWorking,
        ) {
          if (model.isWorking) {
            CircularProgressIndicator(Modifier.size(20.dp), color = Danger, strokeWidth = 2.dp)
          } else {
            Text(label, style = EGButtonSize.MEDIUM.textStyle, color = Danger)
          }
        }
      }
    }
  }

  if (confirm) {
    EGConfirmDialog(
      title = if (model.isOwner) "공동 편집을 끝낼까요?" else "이 아카이브에서 나갈까요?",
      message = if (model.isOwner) "모두 보기만 할 수 있게 돼요. 참여자는 복제해서 자기 아카이브로 가져갈 수 있어요."
      else "내 아카이브 목록에서 빠지고 편집할 수 없어요.",
      confirmTitle = if (model.isOwner) "종료" else "나가기",
      onConfirm = {
        confirm = false
        scope.launch {
          if (model.isOwner) {
            if (model.closeCollaboration()) onClosed()
          } else {
            if (model.leave()) onLeft()
          }
        }
      },
      onDismiss = { confirm = false },
    )
  }
}

private fun ruleText(model: ArchiveMembersModel) = when {
  model.isClosed -> "공동 편집이 끝난 아카이브예요. 모두 보기만 할 수 있고, 참여자는 자기 아카이브로 복제해 갈 수 있어요."
  model.isOwner -> "같은 사진을 동시에 고치면 나중에 저장한 쪽이 남아요. 공동 편집을 종료하면 모두 보기만 할 수 있고, 참여자는 자기 아카이브로 복제해 갈 수 있어요."
  else -> "나가면 이 아카이브가 내 목록에서 빠지고 더 이상 편집할 수 없어요. 다시 참여하려면 소유자가 다시 초대해야 해요."
}

/** 종료 · 나가기는 함께 편집 중일 때만 */
private fun dangerLabel(model: ArchiveMembersModel): String? {
  if (model.archive.detail?.collaborationStatus != CollaborationStatus.OPEN) return null
  return if (model.isOwner) "공동 편집 종료" else "공동 편집 나가기"
}

// 초대하기

@Composable
private fun InviteSection(model: ArchiveMembersModel) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SectionTitle("초대하기")
    Box {
      EGSearchField(model.query, model::updateQuery, placeholder = "닉네임으로 찾기", onSubmit = { model.runSearch(now = true) })
      if (model.isSearching) {
        CircularProgressIndicator(
          Modifier.align(Alignment.CenterEnd).padding(end = 48.dp).size(16.dp),
          color = EG.textSecondary,
          strokeWidth = 2.dp,
        )
      }
    }
    Text("에버가든에 가입한 사람만 닉네임으로 찾을 수 있어요. 닉네임을 정확히 적어 주세요.", style = EGFont.body(12.sp), color = EG.textSecondary)
    val nickname = model.searchedNickname
    if (model.results.isNotEmpty()) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        model.results.forEach { ResultRow(model, it) }
      }
    } else if (nickname != null && nickname == model.trimmedQuery) {
      Text(
        "'$nickname' 닉네임을 찾지 못했어요.\n닉네임을 정확히 입력했는지 확인해 주세요.",
        style = EGFont.body(13.sp).copy(lineHeight = 19.sp),
        color = EG.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier
          .fillMaxWidth()
          .background(EG.surfaceSunken, RoundedCornerShape(16.dp))
          .padding(16.dp),
      )
    }
  }
}

@Composable
private fun ResultRow(model: ArchiveMembersModel, profile: PublicProfile) {
  val state = model.inviteState(profile.userId)
  val isMe = model.isMe(profile.userId)
  val note = when {
    isMe -> "나예요"
    state == ArchiveMembersModel.InviteState.JOINED -> "이미 함께 편집하고 있어요"
    state == ArchiveMembersModel.InviteState.INVITED -> "답을 기다리는 중이에요"
    else -> null
  }
  val shape = RoundedCornerShape(16.dp)
  Row(
    Modifier
      .fillMaxWidth()
      .background(EG.surface, shape)
      .border(2.dp, EG.lineSoft, shape)
      .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    MemberAvatar(profile.nickname, ArchiveMemberColors.color(profile.userId), 36.dp)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
      Text(profile.nickname, style = EGFont.body(14.sp, FontWeight.Bold), color = EG.green)
      note?.let { Text(it, style = EGFont.body(12.sp), color = EG.textPlaceholder) }
    }
    if (state == ArchiveMembersModel.InviteState.NONE && !isMe) {
      EGButton(
        { model.invite(profile) },
        Modifier.semantics { contentDescription = "${profile.nickname} 초대" },
        size = EGButtonSize.SMALL,
        enabled = model.invitingId == null,
      ) {
        if (model.invitingId == profile.userId) {
          CircularProgressIndicator(Modifier.size(18.dp), color = EG.textTitle, strokeWidth = 2.dp)
        } else {
          Text("초대", style = EGButtonSize.SMALL.textStyle, color = EG.textTitle)
        }
      }
    } else {
      Box(
        Modifier
          .height(38.dp)
          .background(EG.surfaceSunken, CircleShape)
          .border(2.dp, EG.lineSoft, CircleShape)
          .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          if (isMe || state == ArchiveMembersModel.InviteState.JOINED) "참여 중" else "초대함",
          style = EGFont.display(15.sp),
          color = EG.textPlaceholder,
        )
      }
    }
  }
}

// 참여 중 · 기다리는 중

@Composable
private fun JoinedSection(model: ArchiveMembersModel) {
  val joined = model.joined
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SectionTitle("참여 중", joined.size, EG.green)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      joined.forEach { MemberRow(model, it) }
    }
  }
}

@Composable
private fun MemberRow(model: ArchiveMembersModel, member: Collaborator) {
  val online = model.isOnline(member.userId)
  val shape = RoundedCornerShape(16.dp)
  Row(
    Modifier
      .fillMaxWidth()
      .background(EG.surface, shape)
      .border(2.dp, EG.lineSoft, shape)
      .padding(horizontal = 12.dp, vertical = 10.dp)
      .semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box {
      MemberAvatar(member.nickname, ArchiveMemberColors.color(member.userId), 40.dp)
      if (model.hasPresence) {
        Box(
          Modifier
            .align(Alignment.BottomEnd)
            .offset(3.dp, 3.dp)
            .size(12.dp)
            .background(if (online) Online else EG.buttonDisabledLine, CircleShape)
            .border(2.dp, EG.surface, CircleShape),
        )
      }
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(member.nickname, style = EGFont.body(15.sp, FontWeight.Bold), color = EG.textTitle)
        if (model.isMe(member.userId)) Text("(나)", style = EGFont.body(11.sp), color = EG.textSecondary)
      }
      Text(
        if (online) "지금 편집 중" else joinedText(member),
        style = EGFont.body(12.sp),
        color = if (online) EG.green else EG.textPlaceholder,
      )
    }
    Text(
      if (member.role == CollaboratorRole.OWNER) "소유자" else "편집자",
      style = EGFont.body(11.sp, FontWeight.Bold),
      color = EG.textTitle,
      modifier = Modifier
        .background(if (member.role == CollaboratorRole.OWNER) OwnerTag else EditorTag, CircleShape)
        .padding(horizontal = 9.dp, vertical = 2.dp),
    )
  }
}

@Composable
private fun PendingSection(model: ArchiveMembersModel) {
  val pending = model.pending
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SectionTitle("답을 기다리는 중", pending.size, Waiting)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      pending.forEach { member ->
        Row(
          Modifier
            .fillMaxWidth()
            .background(PendingCard, RoundedCornerShape(16.dp))
            .dashedBorder(EG.lineMuted, 16.dp, dash = 6f, gap = 4f)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            Modifier
              .size(40.dp)
              .background(EG.surfaceMuted, CircleShape)
              .dashedBorder(EG.lineDashed, 20.dp, dash = 4f, gap = 3f),
            contentAlignment = Alignment.Center,
          ) { Text(member.nickname.take(1), style = EGFont.body(14.sp, FontWeight.Bold), color = EG.textPlaceholder) }
          Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(member.nickname, style = EGFont.body(15.sp, FontWeight.Bold), color = EG.textSecondary)
            Text(
              "${shortDate(member.invitedAt) ?: "최근"}에 초대 · 수락하면 바로 함께 편집해요",
              style = EGFont.body(12.sp),
              color = Waiting,
            )
          }
        }
      }
    }
  }
}

// 작은 조각

@Composable
private fun SectionTitle(title: String, count: Int? = null, color: Color = Color.Transparent) {
  Row(Modifier.semantics(mergeDescendants = true) { heading() }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(title, style = EGFont.body(14.sp, FontWeight.Bold), color = EG.textBody)
    count?.let { Text("$it", style = EGFont.body(14.sp, FontWeight.Bold), color = color) }
  }
}

@Composable
internal fun MemberAvatar(nickname: String, color: Color, size: Dp, modifier: Modifier = Modifier) {
  Box(
    modifier
      .size(size)
      .background(color, CircleShape)
      .border(2.dp, EG.outline, CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Text(nickname.take(1), style = EGFont.body(if (size > 38.dp) 14.sp else 13.sp, FontWeight.Bold), color = EG.textTitle)
  }
}

private fun Modifier.dashedBorder(color: Color, radius: Dp, dash: Float, gap: Float) = drawBehind {
  val stroke = 2.dp.toPx()
  drawRoundRect(
    color = color,
    topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
    size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
    cornerRadius = CornerRadius(radius.toPx() - stroke / 2),
    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash.dp.toPx(), gap.dp.toPx()))),
  )
}

private fun joinedText(member: Collaborator): String {
  if (member.role == CollaboratorRole.OWNER) return "만든 사람"
  return shortDate(member.joinedAt)?.let { "${it}에 참여" } ?: "참여 중"
}

/** "11.30" */
private fun shortDate(instant: Instant?): String? = instant?.let { ShortDate.format(it) }
