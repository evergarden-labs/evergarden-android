package com.ysj.evergarden

import android.app.Application
import com.ysj.evergarden.app.AppSession
import com.ysj.evergarden.auth.AuthService
import com.ysj.evergarden.network.Api
import kotlinx.coroutines.MainScope

class EverGardenApp : Application() {
  /** 앱이 살아 있는 동안 도는 일 (인증 사건 듣기) */
  private val appScope = MainScope()

  override fun onCreate() {
    super.onCreate()
    Api.init(this)
    AuthService.init(this)
    AppSession.start(appScope)
  }
}
