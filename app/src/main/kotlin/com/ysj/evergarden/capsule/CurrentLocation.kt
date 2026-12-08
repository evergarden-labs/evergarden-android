package com.ysj.evergarden.capsule

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import android.os.CancellationSignal
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 지금 위치를 한 번 받아요 (iOS `CurrentLocation.swift`, MAP-01 · TC-04)
 * - '앱 사용 중'에만, 한 번만 받아요. 백그라운드 위치는 쓰지 않아요
 * - 권한이 없으면 [Failure.DENIED] — 설정으로 안내해요
 * - 정확도는 서버가 다시 봐요. 앱은 받은 그대로 보내요
 */
object CurrentLocation {
  enum class Failure { DENIED, UNAVAILABLE }

  class LocationException(val failure: Failure) : Exception(failure.name)

  /** 앱을 켤 때 확인은 2분 안에 잡힌 위치면 그대로 써요 */
  val BACKGROUND_MAX_AGE = TimeUnit.MINUTES.toNanos(2)

  /** 버튼으로 확인할 때는 거의 새 위치만 (다시 눌렀는데 예전 위치가 나오지 않게) */
  val BUTTON_MAX_AGE = TimeUnit.SECONDS.toNanos(10)
  private const val TIMEOUT_MS = 15_000L

  fun hasPermission(context: Context): Boolean =
    listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
      ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

  /** 권한이 이미 있어야 해요. 없으면 DENIED */
  @SuppressLint("MissingPermission")
  suspend fun fetch(context: Context, maxAgeNanos: Long = BACKGROUND_MAX_AGE): Location {
    if (!hasPermission(context)) throw LocationException(Failure.DENIED)
    val manager = context.getSystemService(LocationManager::class.java) ?: throw LocationException(Failure.UNAVAILABLE)
    if (!LocationManagerCompat.isLocationEnabled(manager)) throw LocationException(Failure.DENIED)
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
      .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
    if (providers.isEmpty()) throw LocationException(Failure.UNAVAILABLE)

    // 방금 잡힌 위치가 있으면 바로 — 여러 개면 가장 최근 것
    providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
      .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < maxAgeNanos }
      .maxByOrNull { it.elapsedRealtimeNanos }
      ?.let { return it }

    val found = withTimeoutOrNull(TIMEOUT_MS) {
      suspendCancellableCoroutine<Location?> { continuation ->
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { signal.cancel() }
        // GPS가 켜져 있으면 GPS, 아니면 네트워크
        LocationManagerCompat.getCurrentLocation(
          manager, providers.first(), signal, ContextCompat.getMainExecutor(context),
        ) { location -> if (continuation.isActive) continuation.resume(location) }
      }
    }
    return found ?: throw LocationException(Failure.UNAVAILABLE)
  }

  /** 설정 앱의 이 앱 화면 (위치 권한을 다시 켜게) */
  fun openSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
  }
}

/** 권한을 (필요하면 물어보고) 받은 뒤 위치 하나 — 화면에서 버튼을 눌렀을 때만 써요 (켜자마자 묻지 않아요) */
class LocationRequester internal constructor(
  private val context: Context,
  private val ask: (CompletableDeferred<Boolean>) -> Unit,
) {
  suspend fun fetch(): Location {
    if (!CurrentLocation.hasPermission(context)) {
      val answer = CompletableDeferred<Boolean>()
      ask(answer)
      if (!answer.await()) throw CurrentLocation.LocationException(CurrentLocation.Failure.DENIED)
    }
    return CurrentLocation.fetch(context, CurrentLocation.BUTTON_MAX_AGE)
  }
}

@Composable
fun rememberLocationRequester(): LocationRequester {
  val context = LocalContext.current
  val pending = remember { arrayOfNulls<CompletableDeferred<Boolean>>(1) }
  val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
    pending[0]?.complete(result.values.any { it })
    pending[0] = null
  }
  return remember(context, launcher) {
    LocationRequester(context) { answer ->
      pending[0]?.complete(false)
      pending[0] = answer
      launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
  }
}
