package com.ysj.evergarden.ui.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.archive.ArchiveApi
import com.ysj.evergarden.archive.ArchiveDetailStyle
import com.ysj.evergarden.archive.ArchiveItem
import com.ysj.evergarden.archive.ArchivePage
import com.ysj.evergarden.archive.ArchivePaging
import com.ysj.evergarden.archive.ArchiveText
import com.ysj.evergarden.archive.SharedArchivePreview
import com.ysj.evergarden.community.SharedArchiveSummary
import com.ysj.evergarden.designsystem.EGButton
import com.ysj.evergarden.designsystem.EGButtonRole
import com.ysj.evergarden.designsystem.EGButtonSize
import com.ysj.evergarden.designsystem.EGEmptyStateView
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.network.ApiErrorCode
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.archive.ArchiveMediaViewer
import com.ysj.evergarden.ui.archive.ArchivePageButton
import com.ysj.evergarden.ui.archive.ArchivePageView
import com.ysj.evergarden.ui.archive.ViewerPage
import com.ysj.evergarden.ui.archive.archiveTiled
import kotlinx.coroutines.launch

/**
 * 게시물에 공유된 아카이브 미리보기 상태 (COMM-03, iOS `SharedArchiveModel`)
 * 원본이나 게시물이 지워졌으면(404) '삭제된 아카이브' 화면으로
 */
class SharedArchiveViewModel(val postId: Long) : ViewModel() {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
    data object Gone : Phase
  }

  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  var archive by mutableStateOf<SharedArchivePreview?>(null)
    private set
  var pages by mutableStateOf<List<ArchivePage>>(emptyList())
    private set

  val items: List<ArchiveItem> get() = pages.flatMap { it.items }
  val subtitle get() = archive?.let { ArchiveText.subtitle(it.startDate, it.endDate, it.items) }.orEmpty()

  init { load() }

  fun load() {
    viewModelScope.launch {
      if (archive == null) phase = Phase.Loading
      try {
        val preview = Api.client.data(ArchiveApi.sharedArchive(postId))
        archive = preview
        pages = ArchivePaging.pages(preview.theme, preview.items, preview.decorations)
        phase = Phase.Loaded
      } catch (e: ApiError) {
        if (e.code == ApiErrorCode.POST_NOT_FOUND || e.code == ApiErrorCode.ARCHIVE_NOT_FOUND) {
          phase = Phase.Gone
          CommunityEvents.markShareGone(postId)
        } else if (archive == null) {
          phase = Phase.Failed(e)
        }
      }
    }
  }
}

private val Cream = Color(0xFFFFF1DC)
private val Ink = Color(0xFF2E1D12)

/**
 * 공유된 아카이브 미리보기 (COMM-03) — 디자인 캔버스 'SharedArchive' (iOS `SharedArchiveView`)
 * 위: 테마 머리띠(뒤로 · '미리보기 · 테마' 배지 · 제목 · '○○의 아카이브 · 사진 n')
 * 가운데: 아카이브 보기와 같은 쪽, 넘겨 보기 · 누르면 크게
 * 아래: '사진 · 영상은 빼고 테마와 배치(틀)만 가져와요' + 이 틀로 내 아카이브 만들기
 */
@Composable
fun SharedArchiveScreen(postId: Long, summary: SharedArchiveSummary, authorName: String, canImport: Boolean) {
  val viewModel = viewModel(key = "shared-archive-$postId") { SharedArchiveViewModel(postId) }
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  var showImport by remember { mutableStateOf(false) }
  var viewing by remember { mutableStateOf<ArchiveItem?>(null) }
  val preview = viewModel.archive
  val theme = preview?.theme ?: summary.theme
  val designKey = preview?.designKey.orEmpty()
  val style = ArchiveDetailStyle.of(theme, designKey)

  Box(
    Modifier
      .fillMaxSize()
      .background(style.background)
      .then(style.backdrop?.let { Modifier.archiveTiled(it.image, alpha = 0.55f, multiply = true) } ?: Modifier),
  ) {
    Column(Modifier.fillMaxSize()) {
      // 머리띠
      Column(
        Modifier
          .fillMaxWidth()
          .background(style.headerColor)
          .drawBehind {
            drawRect(Color.Black.copy(alpha = 0.12f), Offset(0f, size.height - 14.dp.toPx()), Size(size.width, 10.dp.toPx()))
            drawRect(Ink, Offset(0f, size.height - 4.dp.toPx()), Size(size.width, 4.dp.toPx()))
          }
          .windowInsetsPadding(WindowInsets.statusBars)
          .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            Modifier
              .size(44.dp)
              .clickable(role = Role.Button) { backStack.removeLastOrNull() }
              .semantics { contentDescription = "게시물로 돌아가기" },
            contentAlignment = Alignment.Center,
          ) { EGIcon(R.drawable.ic_back, tint = Cream, size = 19.dp) }
          Spacer(Modifier.weight(1f))
          Row(
            Modifier
              .border(1.5.dp, Cream.copy(alpha = 0.7f), RoundedCornerShape(50))
              .padding(horizontal = 10.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            EGIcon(R.drawable.ic_eye, tint = Cream, size = 13.dp)
            Text(
              "미리보기 · ${style.badge}",
              style = EGFont.body(12.sp, FontWeight.Bold).copy(shadow = Shadow(Ink.copy(alpha = 0.45f), Offset(0f, 2f))),
              color = Cream,
            )
          }
          Spacer(Modifier.weight(1f))
          Spacer(Modifier.size(44.dp))
        }
        Text(
          preview?.title ?: summary.title,
          style = EGFont.display(30.sp).copy(shadow = Shadow(Ink, Offset(0f, 6f))),
          color = Cream,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.semantics { heading() },
        )
        Text(
          buildAnnotatedString {
            withStyle(SpanStyle(color = Cream)) { append(authorName) }
            append("의 아카이브")
            if (viewModel.subtitle.isNotEmpty()) append(" · ${viewModel.subtitle}")
          },
          style = EGFont.body(13.sp, FontWeight.Bold).copy(shadow = Shadow(Ink.copy(alpha = 0.55f), Offset(0f, 2f))),
          color = Color(0xFFFFF6E8),
        )
      }

      when (val phase = viewModel.phase) {
        SharedArchiveViewModel.Phase.Loading -> EGLoadingView(Modifier.fillMaxSize())
        is SharedArchiveViewModel.Phase.Failed -> EGErrorStateView(
          phase.error,
          Modifier.fillMaxSize(),
          retry = viewModel::load,
          back = { backStack.removeLastOrNull() },
        )
        SharedArchiveViewModel.Phase.Gone -> EGEmptyStateView(
          "삭제된 아카이브예요",
          "작성자가 원본 아카이브나 게시물을 지워서 볼 수 없어요.",
          Modifier.fillMaxSize(),
        ) {
          EGButton("게시물로 돌아가기", { backStack.removeLastOrNull() }, role = EGButtonRole.SECONDARY)
        }
        SharedArchiveViewModel.Phase.Loaded -> {
          val pages = viewModel.pages.ifEmpty { listOf(ArchivePage(0, emptyList(), emptyList())) }
          val pager = rememberPagerState { pages.size }
          Column(
            Modifier.fillMaxSize().navigationBarsPadding().padding(top = 18.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { pages[it].index }) { index ->
              Box(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 8.dp), contentAlignment = Alignment.TopCenter) {
                ArchivePageView(
                  pages[index],
                  pages.size,
                  theme,
                  designKey,
                  preview?.startDate,
                  onOpen = { viewing = it },
                  emptyHint = "아직 담긴 사진이 없어요",
                )
              }
            }
            if (pages.size > 1) {
              Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                ArchivePageButton("‹", "이전 쪽", pager.currentPage > 0) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }
                Text(
                  "${pager.currentPage + 1} / ${pages.size} 쪽 · 넘겨보기",
                  style = EGFont.body(13.sp, FontWeight.Bold).copy(shadow = Shadow(Ink.copy(alpha = 0.6f), Offset(0f, 2f))),
                  color = Cream,
                )
                ArchivePageButton("›", "다음 쪽", pager.currentPage < pages.size - 1) { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
              }
            }
            if (canImport) {
              Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  "사진 · 영상은 빼고 테마와 배치(틀)만 가져와요",
                  style = EGFont.body(12.sp, FontWeight.Bold).copy(shadow = Shadow(Ink.copy(alpha = 0.6f), Offset(0f, 2f))),
                  color = Cream,
                )
                EGButton("이 틀로 내 아카이브 만들기", { showImport = true }, Modifier.fillMaxWidth(), size = EGButtonSize.LARGE)
              }
            }
          }
        }
      }
    }
  }

  viewing?.let { item ->
    ArchiveMediaViewer(ViewerPage.of(viewModel.items), item.itemId) { viewing = null }
  }
  if (showImport) {
    ArchiveImportSheet(postId, summary, onDismiss = { showImport = false }, onSourceGone = viewModel::load)
  }
}
