package com.ysj.evergarden

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ysj.evergarden.designsystem.EverGardenTheme
import com.ysj.evergarden.ui.MainNavigation

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    // 바탕이 늘 밝은 크림색이라 상태바 · 내비게이션 바 아이콘은 기기 다크 모드와 상관없이 어둡게
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
    )
    super.onCreate(savedInstanceState)
    setContent {
      EverGardenTheme { MainNavigation() }
    }
  }
}
