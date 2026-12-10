package com.ysj.evergarden.ui.archive

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import com.ysj.evergarden.R
import com.ysj.evergarden.archive.ArchiveText
import com.ysj.evergarden.archive.CollaborationStatus
import com.ysj.evergarden.archive.Media
import com.ysj.evergarden.archive.MediaType
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon

/** 픽셀 그림을 또렷하게(보간 없이) 키워 그려요. 크기는 modifier로 정해요 */
@Composable
fun PixelArt(@DrawableRes image: Int, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit) {
  Image(
    bitmap = ImageBitmap.imageResource(image),
    contentDescription = null,
    modifier = modifier,
    contentScale = contentScale,
    filterQuality = FilterQuality.None,
  )
}

/**
 * 픽셀 무늬를 반복해서 깔아요 (앨범 속지, 테마 배경). 그림 1px = 1dp
 * @param multiply 아래 색과 곱해서 은은하게 (상세 바탕)
 */
@Composable
fun Modifier.archiveTiled(@DrawableRes image: Int, alpha: Float = 1f, multiply: Boolean = false): Modifier {
  val context = LocalContext.current
  val density = LocalDensity.current.density
  val brush = remember(image, density) {
    val options = BitmapFactory.Options().apply { inScaled = false }
    val source = BitmapFactory.decodeResource(context.resources, image, options)
    val scaled = Bitmap.createScaledBitmap(source, (source.width * density).toInt(), (source.height * density).toInt(), false)
    ShaderBrush(ImageShader(scaled.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
  }
  return drawBehind { drawRect(brush, alpha = alpha, blendMode = if (multiply) BlendMode.Multiply else BlendMode.SrcOver) }
}

private val CollabFill = Color(0xFF8CC47E)
private val CollabLine = Color(0xFF2E1D12)
private val Cream = Color(0xFFFFF1DC)

/** 공동 편집 표시 — 진행 중: 초록 동그라미, 끝남: '종료 · 보기만' */
@Composable
fun CollabMark(status: CollaborationStatus, modifier: Modifier = Modifier) {
  when (status) {
    CollaborationStatus.OPEN -> Box(
      modifier.size(22.dp).background(CollabFill, CircleShape).border(2.dp, CollabLine, CircleShape),
      contentAlignment = Alignment.Center,
    ) { EGIcon(R.drawable.ic_people, tint = Color(0xFF22331C), size = 12.dp) }
    CollaborationStatus.CLOSED -> Text(
      "종료 · 보기만",
      style = EGFont.body(10.sp, FontWeight.Bold),
      color = EG.textTitle,
      modifier = modifier.background(Cream, RoundedCornerShape(6.dp)).border(1.5.dp, EG.lineDashed, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
    )
    CollaborationStatus.NONE -> Unit
  }
}

/** 사진 한 장 (서명 주소). 없거나 못 불러오면 사진 기호 */
@Composable
fun ArchiveThumb(url: String?, modifier: Modifier = Modifier, placeholder: Color = EG.surfaceMuted) {
  val fallback = @Composable {
    Box(Modifier.fillMaxSize().background(placeholder), contentAlignment = Alignment.Center) {
      EGIcon(R.drawable.ic_photo, tint = EG.lineDashed, size = 18.dp)
    }
  }
  Box(modifier) {
    if (url == null) fallback() else SubcomposeAsyncImage(
      model = url,
      contentDescription = null,
      contentScale = ContentScale.Crop,
      loading = { Box(Modifier.fillMaxSize().background(placeholder)) },
      error = { fallback() },
      modifier = Modifier.fillMaxSize(),
    )
  }
}

private val VideoFill = Color(0xFF3B2A1E)

/**
 * 주어진 칸을 꽉 채워 그리고 잘라요.
 * 영상은 서버가 썸네일을 만들지 않아서(ADR-052) 어두운 칸 + 재생 표시 + 길이로 보여 줘요
 */
@Composable
fun ArchiveMediaThumb(media: Media, modifier: Modifier = Modifier, playSize: Dp = 20.dp) {
  if (media.type == MediaType.VIDEO) {
    Box(modifier.background(VideoFill), contentAlignment = Alignment.Center) {
      Box(Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape).padding(10.dp)) {
        EGIcon(R.drawable.ic_play, tint = Cream, size = playSize)
      }
      ArchiveText.duration(media.durationMs)?.let {
        Text(
          it,
          style = EGFont.body(11.sp, FontWeight.Bold),
          color = Cream,
          maxLines = 1,
          overflow = TextOverflow.Clip,
          modifier = Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 5.dp),
        )
      }
    }
  } else {
    ArchiveThumb(media.previewUrl, modifier)
  }
}
