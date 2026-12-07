package com.ysj.evergarden

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ysj.evergarden.designsystem.EverGardenTheme
import com.ysj.evergarden.app.RootScreen

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    // 바탕이 늘 밝은 크림색이라 상태바 · 내비게이션 바 아이콘은 기기 다크 모드와 상관없이 어둡게
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
    )
    super.onCreate(savedInstanceState)
    // 디버그 빌드: 서버 없이 화면 확인 (iOS -EGDebugScreen과 같은 이름)
    //   adb shell am start -n com.ysj.evergarden/.MainActivity --es egDebugScreen login
    //   login · onboarding · main · notice-restore · notice-expired · notice-blocked · notice-session
    val debugScreen = if (BuildConfig.DEBUG) intent.getStringExtra("egDebugScreen") else null
    setContent {
      EverGardenTheme { RootScreen(debugScreen) }
    }
  }
}
