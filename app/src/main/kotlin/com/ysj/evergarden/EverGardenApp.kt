package com.ysj.evergarden

import android.app.Application
import com.ysj.evergarden.app.AppSession
import com.ysj.evergarden.auth.AuthService
import com.kakao.vectormap.KakaoMapSdk
import com.ysj.evergarden.network.Api
import kotlinx.coroutines.MainScope

class EverGardenApp : Application() {
  /** 앱이 살아 있는 동안 도는 일 (인증 사건 듣기) */
  private val appScope = MainScope()

  override fun onCreate() {
    super.onCreate()
    Api.init(this)
    AuthService.init(this)
    // 카카오맵 — 키가 없으면 지도 자리에 안내만 보여요 (카카오 개발자 콘솔에서 '카카오맵' 사용 설정 필요)
    if (BuildConfig.KAKAO_NATIVE_APP_KEY.isNotBlank()) KakaoMapSdk.init(this, BuildConfig.KAKAO_NATIVE_APP_KEY)
    AppSession.start(appScope)
  }
}
