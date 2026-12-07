package com.ysj.evergarden.network

import android.content.Context
import com.ysj.evergarden.BuildConfig
import com.ysj.evergarden.network.auth.AuthSession
import com.ysj.evergarden.network.auth.KeystoreTokenStore

/**
 * 앱 전체에서 쓰는 서버 연결 (iOS `APIClient.shared` · `AuthSession.shared`).
 * [com.ysj.evergarden.EverGardenApp]이 앱 시작 때 한 번 [init]해요.
 *
 * 서버 주소 ([BuildConfig.API_HOST]):
 * - debug: 로컬 백엔드 `http://10.0.2.2:8080` (에뮬레이터에서 맥의 localhost)
 *   운영으로 붙어 보려면 `./gradlew installDebug -PegApiHost=https://evergarden-api.space`
 * - release: 운영 `https://evergarden-api.space`
 */
object Api {
  lateinit var auth: AuthSession
    private set
  lateinit var client: ApiClient
    private set

  fun init(context: Context) {
    val log = if (BuildConfig.DEBUG) ApiClient.debugLog else null
    // 재발급 전용 클라이언트 — 토큰 자동 처리가 없어서 재발급이 재발급을 부르지 않아요
    val refreshClient = ApiClient(BuildConfig.API_HOST, authenticator = null, log = log)
    auth = AuthSession(KeystoreTokenStore(context), refreshClient)
    client = ApiClient(BuildConfig.API_HOST, authenticator = auth, log = log)
  }
}
