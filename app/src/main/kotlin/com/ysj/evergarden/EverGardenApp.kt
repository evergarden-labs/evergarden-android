package com.ysj.evergarden

import android.app.Application
import com.ysj.evergarden.network.Api

class EverGardenApp : Application() {
  override fun onCreate() {
    super.onCreate()
    Api.init(this)
  }
}
