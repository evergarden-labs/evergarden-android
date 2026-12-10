import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

/**
 * 소셜 로그인 키 — 저장소에 올리지 않는 local.properties에서 읽어요 (iOS는 Config/Secrets.xcconfig).
 * 비어 있으면 그 제공자 로그인만 꺼지고 앱은 그대로 빌드돼요.
 *   KAKAO_NATIVE_APP_KEY=...
 *   NAVER_CLIENT_ID=...
 *   NAVER_CLIENT_SECRET=...
 * 구글은 키가 필요 없어요 — 패키지 이름 + 서명(SHA-1)으로 Google Cloud의 안드로이드 클라이언트와 짝지어져요.
 */
val localProperties = Properties().apply {
  rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun secret(name: String): String = (localProperties.getProperty(name) ?: "").trim()

/**
 * 출시 서명 (Play 업로드 키) — 저장소에 올리지 않는 keystore.properties에서 읽어요.
 *   storeFile=/절대/경로/evergarden-upload.jks
 *   storePassword=...
 *   keyAlias=upload
 *   keyPassword=...
 * 파일이 없으면 서명 없이 빌드돼요 (Play Console엔 못 올림). 만드는 방법은 docs/release.md
 */
val keystoreProperties = Properties().apply {
  rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val hasUploadKey = listOf("storeFile", "storePassword", "keyAlias", "keyPassword").all { !keystoreProperties.getProperty(it).isNullOrBlank() }

android {
  namespace = "com.ysj.evergarden"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.ysj.evergarden"
    minSdk = 26
    targetSdk = 36
    // Play Console에 올릴 때마다 versionCode를 1씩 올려야 해요. 한 번만 바꾸려면 -PegVersionCode=2
    versionCode = (project.findProperty("egVersionCode") as String?)?.toInt() ?: 1
    versionName = "1.0"

    val kakaoKey = secret("KAKAO_NATIVE_APP_KEY")
    buildConfigField("String", "KAKAO_NATIVE_APP_KEY", "\"$kakaoKey\"")
    buildConfigField("String", "NAVER_CLIENT_ID", "\"${secret("NAVER_CLIENT_ID")}\"")
    buildConfigField("String", "NAVER_CLIENT_SECRET", "\"${secret("NAVER_CLIENT_SECRET")}\"")
    // 카카오톡에서 로그인하고 돌아올 주소 kakao{네이티브 앱 키}://oauth — 키가 없으면 아무도 안 쓰는 값으로
    manifestPlaceholders["kakaoScheme"] = if (kakaoKey.isEmpty()) "kakao-not-configured" else "kakao$kakaoKey"
  }

  signingConfigs {
    if (hasUploadKey) {
      create("upload") {
        storeFile = file(keystoreProperties.getProperty("storeFile"))
        storePassword = keystoreProperties.getProperty("storePassword")
        keyAlias = keystoreProperties.getProperty("keyAlias")
        keyPassword = keystoreProperties.getProperty("keyPassword")
      }
    }
  }

  buildTypes {
    debug {
      // 로컬 백엔드. 에뮬레이터에서 10.0.2.2는 맥의 localhost예요.
      // 운영 서버로 붙어 보려면: ./gradlew installDebug -PegApiHost=https://evergarden-api.space
      val host = (project.findProperty("egApiHost") as String?) ?: "http://10.0.2.2:8080"
      buildConfigField("String", "API_HOST", "\"$host\"")
    }
    release {
      // 운영 서버. Caddy가 https를 붙인 도메인 (iOS APIConfig.production과 같음)
      buildConfigField("String", "API_HOST", "\"https://evergarden-api.space\"")
      if (hasUploadKey) signingConfig = signingConfigs.getByName("upload")
      // 코드 줄이기(R8) · 안 쓰는 리소스 빼기. 규칙은 proguard-rules.pro
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
    // R8을 켠 출시용 빌드를 에뮬레이터에서 미리 확인하는 용도. 출시용과 똑같이 줄이고 이름을 바꾸되,
    // 디버그 키로 서명하고 로컬 서버를 본다 — 디버그 앱 위에 덮어 설치해도 로그인이 그대로 남는다.
    //   ./gradlew installR8Check
    create("r8Check") {
      initWith(getByName("release"))
      val host = (project.findProperty("egApiHost") as String?) ?: "http://10.0.2.2:8080"
      buildConfigField("String", "API_HOST", "\"$host\"")
      signingConfig = signingConfigs.getByName("debug")
      matchingFallbacks += "release"
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = true
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // 서버 통신
  implementation(libs.okhttp)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.kotlinx.coroutines.android)
  testImplementation(libs.okhttp.mockwebserver)

  // 소셜 로그인
  implementation(libs.kakao.sdk.user)
  implementation(libs.naver.oauth)
  implementation(libs.play.services.auth)
  implementation(libs.play.services.location)

  // 지도 · 이미지
  implementation(libs.kakao.map)
  implementation(libs.coil.compose)
  implementation(libs.coil.network.okhttp)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)
}
