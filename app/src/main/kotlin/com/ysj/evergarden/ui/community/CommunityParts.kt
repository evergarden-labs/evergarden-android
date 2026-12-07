package com.ysj.evergarden.ui.community

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.planner.RegionCatalog
import com.ysj.evergarden.planner.RegionSummary

/** 동그란 프로필 사진. 없거나 못 불러오면 요정 (iOS `MyProfileImage`) */
@Composable
fun ProfileImage(url: String?, size: Dp, modifier: Modifier = Modifier, lineWidth: Dp = 2.dp) {
  val fairy = @Composable {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Image(
        bitmap = ImageBitmap.imageResource(R.drawable.mascot_fairy),
        contentDescription = null,
        filterQuality = FilterQuality.None,
        modifier = Modifier.width(size * 78 / 88).offset(y = size * 10 / 88),
      )
    }
  }
  Box(
    modifier
      .size(size)
      .clip(CircleShape)
      .background(EG.greenTint)
      .border(lineWidth, EG.outline, CircleShape),
  ) {
    if (url == null) fairy() else SubcomposeAsyncImage(
      model = url,
      contentDescription = null,
      contentScale = ContentScale.Crop,
      loading = { fairy() },
      error = { fairy() },
      modifier = Modifier.fillMaxSize().clip(CircleShape),
    )
  }
}

/** 꽉 채워 자르는 원격 사진. 실패하면 사진 기호 (iOS `RemotePhoto`) */
@Composable
fun RemotePhoto(url: String, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(14.dp)) {
  val fallback = @Composable {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      EGIcon(R.drawable.ic_photo, tint = EG.textSecondary, size = 26.dp)
    }
  }
  Box(modifier.clip(shape).background(EG.surfaceMuted)) {
    SubcomposeAsyncImage(
      model = url,
      contentDescription = null,
      contentScale = ContentScale.Crop,
      loading = {},
      error = { fallback() },
      modifier = Modifier.fillMaxSize(),
    )
  }
}

/** 크림 판 안에 고른 쪽만 밝은 탭 (정렬 '인기 · 최신', 글쓰기 '코스 · 아카이브 · 둘 다') */
@Composable
fun <T> SegmentTabs(options: List<T>, selection: T, label: (T) -> String, style: TextStyle, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
  val outer = RoundedCornerShape(22.dp)
  Row(
    modifier
      .fillMaxWidth()
      .background(EG.surfaceMuted, outer)
      .border(2.dp, EG.outline, outer)
      .padding(3.dp),
  ) {
    options.forEach { option ->
      val picked = option == selection
      Box(
        Modifier
          .weight(1f)
          .height(38.dp)
          .clip(CircleShape)
          .background(if (picked) EG.surface else Color.Transparent)
          .clickable(role = Role.Tab) { onSelect(option) }
          .semantics { selected = picked },
        contentAlignment = Alignment.Center,
      ) {
        Text(label(option), style = style, color = EG.textTitle)
      }
    }
  }
}

/** 64(또는 44) 정사각 썸네일. 사진이 없으면 그림 기호 */
@Composable
fun ShareThumb(url: String?, icon: Int, tint: Color, line: Color, iconColor: Color = EG.green, size: Dp = 64.dp, radius: Dp = 12.dp) {
  val shape = RoundedCornerShape(radius)
  Box(
    Modifier.size(size).clip(shape).background(tint).border(2.dp, line, shape).clearAndSetSemantics {},
    contentAlignment = Alignment.Center,
  ) {
    if (url != null) RemotePhoto(url, Modifier.fillMaxSize(), shape)
    else EGIcon(icon, tint = iconColor, size = size * 0.38f)
  }
}

/** "부산 해운대구" · 여러 곳이면 "부산 해운대구 외 2곳" */
fun regionText(regions: List<RegionSummary>, catalog: RegionCatalog = RegionCatalog.shared): String? {
  val first = regions.firstOrNull() ?: return null
  val name = catalog.displayName(first)
  return if (regions.size > 1) "$name 외 ${regions.size - 1}곳" else name
}

/** 사진 · 이름이 있는 한 줄 */
@Composable
fun AuthorLine(
  imageUrl: String?,
  name: String,
  meta: String,
  imageSize: Dp,
  nameStyle: TextStyle,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$name, $meta" },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    ProfileImage(imageUrl, imageSize)
    Column(Modifier.weight(1f)) {
      Text(name, style = nameStyle, color = EG.textBody, maxLines = 1)
      Text(meta, style = com.ysj.evergarden.designsystem.EGType.captionSmall, color = EG.textSecondary, maxLines = 2, modifier = Modifier.padding(top = 1.dp))
    }
  }
}
