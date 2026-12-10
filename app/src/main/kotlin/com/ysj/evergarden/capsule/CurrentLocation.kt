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
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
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
 * - 구글 플레이 서비스의 퓨즈드 위치를 먼저 쓰고, 없으면 기기 위치(GPS · 네트워크)로 받아요
 */
object CurrentLocation {
  enum class Failure { DENIED, UNAVAILABLE }

  class LocationException(val failure: Failure) : Exception(failure.name)

  /** 앱을 켤 때 확인은 2분 안에 잡힌 위치면 그대로 써요 */
  val BACKGROUND_MAX_AGE = TimeUnit.MINUTES.toNanos(2)

  /** 버튼으로 확인할 때는 거의 새 위치만 (다시 눌렀는데 예전 위치가 나오지 않게) */
  val BUTTON_MAX_AGE = TimeUnit.SECONDS.toNanos(10)
  private const val TIMEOUT_MS = 20_000L

  /** 이만큼 정확하면 더 기다리지 않아요 (서버 · 화면의 기준 100m) */
  private const val GOOD_ACCURACY_M = 100f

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

    // 1. 구글 플레이 서비스의 퓨즈드 위치 — GPS · 와이파이 · 기지국을 합쳐서, 실내에서도 빨리 잡혀요
    fusedLocation(context, maxAgeNanos)?.let { return it }
    // 2. 플레이 서비스가 없거나 못 잡았으면 기기 위치(GPS · 네트워크를 같이)로
    return deviceLocation(context, manager, maxAgeNanos) ?: throw LocationException(Failure.UNAVAILABLE)
  }

  @SuppressLint("MissingPermission")
  private suspend fun fusedLocation(context: Context, maxAgeNanos: Long): Location? {
    val available = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    if (!available) return null
    val request = CurrentLocationRequest.Builder()
      .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
      .setMaxUpdateAgeMillis(TimeUnit.NANOSECONDS.toMillis(maxAgeNanos))
      .setDurationMillis(TIMEOUT_MS)
      .build()
    val token = CancellationTokenSource()
    return try {
      suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { token.cancel() }
        LocationServices.getFusedLocationProviderClient(context)
          .getCurrentLocation(request, token.token)
          .addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
          .addOnFailureListener { if (continuation.isActive) continuation.resume(null) }
          .addOnCanceledListener { if (continuation.isActive) continuation.resume(null) }
      }
    } catch (_: Exception) {
      null
    }
  }

  /**
   * 기기 위치 — 전에는 GPS가 켜져 있으면 GPS 하나만 기다려서, 실내에서 15초 안에 못 잡고 실패했어요.
   * 이제 GPS와 네트워크를 같이 기다리다가, 정확도가 [GOOD_ACCURACY_M] 안인 위치가 오면 바로 쓰고,
   * 시간이 다 되면 받은 것 중 가장 정확한 걸 써요 (너무 넓으면 화면이 '정확하지 않아요'로 안내해요)
   */
  @SuppressLint("MissingPermission")
  private suspend fun deviceLocation(context: Context, manager: LocationManager, maxAgeNanos: Long): Location? {
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
      .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
    if (providers.isEmpty()) return null

    // 방금 잡힌 위치가 있으면 바로 — 여러 개면 가장 최근 것
    providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
      .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < maxAgeNanos }
      .maxByOrNull { it.elapsedRealtimeNanos }
      ?.let { return it }

    val received = mutableListOf<Location>()
    val good = CompletableDeferred<Location?>()
    val signals = providers.map { CancellationSignal() }
    var pending = providers.size
    providers.forEachIndexed { index, provider ->
      LocationManagerCompat.getCurrentLocation(
        manager, provider, signals[index], ContextCompat.getMainExecutor(context),
      ) { location ->
        // 메인 스레드에서만 불려요
        if (location != null) {
          received += location
          if (location.hasAccuracy() && location.accuracy <= GOOD_ACCURACY_M) good.complete(location)
        }
        pending -= 1
        if (pending == 0) good.complete(null)
      }
    }
    val first = withTimeoutOrNull(TIMEOUT_MS) { good.await() }
    signals.forEach { it.cancel() }
    return first ?: received.minByOrNull { if (it.hasAccuracy()) it.accuracy else Float.MAX_VALUE }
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
