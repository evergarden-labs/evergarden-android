package com.ysj.evergarden.ui.archive

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.SubcomposeAsyncImage
import com.ysj.evergarden.R
import com.ysj.evergarden.archive.ArchiveItem
import com.ysj.evergarden.archive.Media
import com.ysj.evergarden.archive.MediaType
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.network.ApiDateCoding
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 크게 보기 한 장 — 아카이브 항목이나 (나중에) 타임캡슐 사진 */
data class ViewerPage(val id: Long, val media: Media, val caption: String? = null) {
  companion object {
    fun of(items: List<ArchiveItem>) = items.map { ViewerPage(it.itemId, it.media, it.caption) }
  }
}

private val takenFormat = DateTimeFormatter.ofPattern("yyyy년 M월 d일 a h:mm", Locale.KOREAN)

/**
 * 사진 · 영상 크게 보기 (iOS `ArchiveMediaViewer`) — 아카이브 순서대로 옆으로 넘겨요
 * 영상은 그 자리에서 재생해요 (VideoView). 다른 장으로 넘기면 멈춰요
 */
@Composable
fun ArchiveMediaViewer(pages: List<ViewerPage>, startId: Long, onDismiss: () -> Unit) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    val start = pages.indexOfFirst { it.id == startId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { pages.size }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
      HorizontalPager(pager, Modifier.fillMaxSize(), key = { pages[it].id }) { index ->
        ViewerPageView(pages[index], isCurrent = pager.currentPage == index)
      }
      Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          Modifier
            .size(44.dp)
            .background(Color.White.copy(alpha = 0.15f), CircleShape)
            .clickable(role = Role.Button, onClick = onDismiss)
            .semantics { contentDescription = "닫기" },
          contentAlignment = Alignment.Center,
        ) { EGIcon(R.drawable.ic_close, tint = Color.White, size = 17.dp) }
        Spacer(Modifier.weight(1f))
        if (pages.size > 1) {
          Text("${pager.currentPage + 1} / ${pages.size}", style = EGFont.body(13.sp, FontWeight.Bold), color = Color.White.copy(alpha = 0.85f))
        }
      }
    }
  }
}

@Composable
private fun ViewerPageView(page: ViewerPage, isCurrent: Boolean) {
  Column(
    Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Spacer(Modifier.height(60.dp))
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
      if (page.media.type == MediaType.VIDEO) {
        // 남은 칸 안에 영상 비율 그대로 맞춰요
        val ratio = (page.media.aspectRatio ?: (9.0 / 16)).toFloat()
        val width = minOf(maxWidth, maxHeight * ratio)
        VideoPlayer(page.media, isCurrent, Modifier.size(width, width / ratio))
      } else {
        SubcomposeAsyncImage(
          model = page.media.url,
          contentDescription = page.caption ?: "사진",
          contentScale = ContentScale.Fit,
          loading = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) } },
          error = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              EGIcon(R.drawable.ic_photo, tint = Color.White.copy(alpha = 0.5f), size = 40.dp)
            }
          },
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
    Column(
      Modifier.padding(start = 24.dp, end = 24.dp, bottom = 40.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      page.caption?.let { Text(it, style = EGFont.body(15.sp), color = Color.White, textAlign = TextAlign.Center) }
      page.media.takenAt?.let {
        Text(it.atZone(ApiDateCoding.zone).format(takenFormat), style = EGFont.body(12.sp), color = Color.White.copy(alpha = 0.6f))
      }
    }
  }
}

/**
 * 영상 — TextureView + MediaPlayer. 정해 둔 칸 안에서만 그려져요 (SurfaceView는 칸 밖까지 덮었어요)
 * 누르면 재생 · 멈춤, 끝나면 처음부터 다시. 지금 장이 아니면 멈춰요
 */
@Composable
private fun VideoPlayer(media: Media, isCurrent: Boolean, modifier: Modifier) {
  val player = remember { MediaPlayer() }
  var prepared by remember { mutableStateOf(false) }
  var playing by remember { mutableStateOf(false) }
  var failed by remember { mutableStateOf(false) }

  DisposableEffect(media.url) {
    player.setOnPreparedListener { prepared = true }
    player.setOnCompletionListener { playing = false }
    player.setOnErrorListener { _, _, _ -> failed = true; true }
    runCatching {
      player.setDataSource(media.url)
      player.prepareAsync()
    }.onFailure { failed = true }
    onDispose { player.release() }
  }
  LaunchedEffect(isCurrent, prepared) {
    if (!prepared) return@LaunchedEffect
    if (isCurrent) { player.start(); playing = true } else { player.pause(); playing = false }
  }

  Box(
    modifier
      .clickable(enabled = prepared, role = Role.Button, onClickLabel = if (playing) "멈추기" else "재생") {
        if (player.isPlaying) { player.pause(); playing = false } else { player.start(); playing = true }
      }
      .semantics { contentDescription = "영상" },
    contentAlignment = Alignment.Center,
  ) {
    AndroidView(
      factory = { context ->
        TextureView(context).apply {
          surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
              player.setSurface(Surface(texture))
            }
            override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit
            override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean = true
            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
          }
        }
      },
      modifier = Modifier.fillMaxSize(),
    )
    when {
      failed -> EGIcon(R.drawable.ic_alert, tint = Color.White.copy(alpha = 0.6f), size = 36.dp)
      !prepared -> CircularProgressIndicator(color = Color.White)
      !playing -> Box(Modifier.background(Color.Black.copy(alpha = 0.45f), CircleShape).padding(16.dp)) {
        EGIcon(R.drawable.ic_play, tint = Color.White, size = 28.dp)
      }
    }
  }
}
