package com.ysj.evergarden.ui.notification

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ysj.evergarden.R
import com.ysj.evergarden.designsystem.EG
import com.ysj.evergarden.designsystem.EGErrorStateView
import com.ysj.evergarden.designsystem.EGFont
import com.ysj.evergarden.designsystem.EGIcon
import com.ysj.evergarden.designsystem.EGLoadingView
import com.ysj.evergarden.designsystem.EGPattern
import com.ysj.evergarden.designsystem.EGToastHost
import com.ysj.evergarden.designsystem.egPixelBackground
import com.ysj.evergarden.designsystem.rememberEGToastState
import com.ysj.evergarden.network.Api
import com.ysj.evergarden.network.ApiError
import com.ysj.evergarden.notification.NotificationApi
import com.ysj.evergarden.notification.NotificationKind
import com.ysj.evergarden.notification.NotificationSetting
import com.ysj.evergarden.ui.LocalBackStack
import com.ysj.evergarden.ui.my.ScreenHeader
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * 알림 설정 상태 (NOTI-03, iOS `NotificationSettingsModel`)
 * - 종류별 켜기 · 끄기만 있어요. 경고(WARNING)는 서버가 editable=false로 주고 끌 수 없어요
 * - 누르면 먼저 화면에서 바꾸고 서버에 보내요. 실패하면 되돌리고 토스트
 * - 꺼 둔 동안 생긴 알림은 서버에 저장되지 않아요
 */
class NotificationSettingsViewModel : ViewModel() {
  sealed interface Phase {
    data object Loading : Phase
    data object Loaded : Phase
    data class Failed(val error: ApiError) : Phase
  }

  var phase by mutableStateOf<Phase>(Phase.Loading)
    private set
  var settings by mutableStateOf<List<NotificationSetting>>(emptyList())
    private set
  /** 서버에 보내는 중인 종류 (연달아 누르지 않게) */
  var saving by mutableStateOf<Set<NotificationKind>>(emptySet())
    private set
  var isRefreshing by mutableStateOf(false)
    private set

  private val _messages = Channel<String>(Channel.BUFFERED)
  val messages = _messages.receiveAsFlow()

  init {
    viewModelScope.launch { load() }
  }

  private suspend fun load() {
    if (settings.isEmpty()) phase = Phase.Loading
    try {
      settings = visible(Api.client.data(NotificationApi.settings()))
      phase = Phase.Loaded
    } catch (error: ApiError) {
      if (settings.isEmpty()) phase = Phase.Failed(error) else _messages.send(error.userMessage)
    }
  }

  fun retry() { viewModelScope.launch { load() } }

  fun refresh() {
    viewModelScope.launch {
      isRefreshing = true
      load()
      isRefreshing = false
    }
  }

  fun set(kind: NotificationKind, enabled: Boolean) {
    val current = settings.firstOrNull { it.kind == kind } ?: return
    if (!current.editable || current.enabled == enabled || kind in saving) return
    settings = settings.map { if (it.kind == kind) it.copy(enabled = enabled) else it }
    saving = saving + kind
    viewModelScope.launch {
      try {
        settings = visible(Api.client.data(NotificationApi.updateSettings(kind, enabled)))
      } catch (error: ApiError) {
        settings = settings.map { if (it.kind == kind) it.copy(enabled = !enabled) else it }
        _messages.send(error.userMessage)
      } finally {
        saving = saving - kind
      }
    }
  }

  /** 앱이 모르는 종류는 설명을 붙일 수 없어서 빼요 */
  private fun visible(list: List<NotificationSetting>) = list.filter { it.kind != NotificationKind.UNKNOWN }
}

private val BodyColor = Color(0xFF5E4636)
private val LockedText = Color(0xFFA0521A)
private val SwitchOn = Color(0xFF8CC47E)

/**
 * 알림 설정 — 디자인 캔버스 '알림 설정' (NOTI-03, iOS `NotificationSettingsView.swift`)
 * 마이 메뉴 '알림 설정'으로 들어와요. 종류별 켜기 · 끄기, 경고는 잠겨 있어요
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen() {
  val viewModel: NotificationSettingsViewModel = viewModel()
  val backStack = LocalBackStack.current
  val toast = rememberEGToastState()

  LaunchedEffect(viewModel) { viewModel.messages.collect { toast.show(it) } }

  Box(
    Modifier
      .fillMaxSize()
      .egPixelBackground(EGPattern.MY)
      .windowInsetsPadding(WindowInsets.statusBars),
  ) {
    Column(Modifier.fillMaxSize()) {
      ScreenHeader("알림 설정", onBack = { backStack.removeLastOrNull() })
      when (val phase = viewModel.phase) {
        NotificationSettingsViewModel.Phase.Loading -> EGLoadingView(Modifier.fillMaxSize())
        is NotificationSettingsViewModel.Phase.Failed ->
          EGErrorStateView(phase.error, Modifier.fillMaxSize(), retry = viewModel::retry, back = { backStack.removeLastOrNull() })
        NotificationSettingsViewModel.Phase.Loaded -> PullToRefreshBox(viewModel.isRefreshing, viewModel::refresh, Modifier.fillMaxSize()) {
          Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text(
              "받고 싶은 알림만 켜 두세요. 끈 알림은 저장되지 않아서, 나중에 다시 켜도 그동안의 알림은 볼 수 없어요.",
              style = EGFont.body(14.sp).copy(lineHeight = 21.sp),
              color = EG.textSecondary,
              modifier = Modifier.padding(horizontal = 22.dp).padding(bottom = 16.dp),
            )
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              viewModel.settings.forEach { setting ->
                SettingRow(setting, isSaving = setting.kind in viewModel.saving) { viewModel.set(setting.kind, it) }
              }
            }
            Row(
              Modifier
                .padding(horizontal = 16.dp)
                .padding(top = 18.dp)
                .fillMaxWidth()
                .background(EG.surfaceSunken, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              EGIcon(R.drawable.ic_info, tint = EG.textSecondary, size = 16.dp, modifier = Modifier.padding(top = 2.dp))
              Text(
                "지금은 앱 안 알림만 있어요. 휴대폰 푸시 알림이 생기면 시간대 설정도 함께 추가돼요.",
                style = EGFont.body(13.sp).copy(lineHeight = 19.sp),
                color = EG.textSecondary,
              )
            }
          }
        }
      }
    }
    EGToastHost(toast, bottomInset = 32.dp)
  }
}

@Composable
private fun SettingRow(setting: NotificationSetting, isSaving: Boolean, onChange: (Boolean) -> Unit) {
  val locked = !setting.editable
  val shape = RoundedCornerShape(18.dp)
  Row(
    Modifier
      .fillMaxWidth()
      .background(if (locked) EG.surfaceSunken else EG.surface, shape)
      .border(2.dp, if (locked) EG.lineSoft else EG.outline, shape)
      .padding(14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    KindIcon(setting.kind, plain = true)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(setting.kind.settingTitle, style = EGFont.body(15.sp, FontWeight.Bold), color = EG.textBody)
      Text(setting.kind.settingDescription, style = EGFont.body(13.sp).copy(lineHeight = 19.sp), color = BodyColor)
      if (locked) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          EGIcon(R.drawable.ic_lock, tint = LockedText, size = 12.dp)
          Text("계정 보호를 위해 끌 수 없어요", style = EGFont.body(12.sp, FontWeight.Bold), color = LockedText)
        }
      }
    }
    EGSwitch(setting.kind.settingTitle, setting.enabled, enabled = !locked && !isSaving, onChange = onChange)
  }
}

/** 디자인 '알림 설정' 스위치 — 56×32, 2px 갈색 테두리, 켜면 초록 · 끄면 연한 베이지 */
@Composable
private fun EGSwitch(title: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
  val knobX by animateDpAsState(if (checked) 28.dp else 4.dp, label = "knob")
  Box(
    Modifier
      .size(width = 56.dp, height = 44.dp)
      .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
      .semantics {
        contentDescription = title
        stateDescription = if (checked) "켬" else "끔"
      }
      .alpha(if (enabled) 1f else 0.6f),
    contentAlignment = Alignment.CenterStart,
  ) {
    Box(
      Modifier
        .size(width = 56.dp, height = 32.dp)
        .background(if (checked) SwitchOn else EG.lineSoft, CircleShape)
        .border(2.dp, EG.outline, CircleShape),
    ) {
      Box(
        Modifier
          .align(Alignment.CenterStart)
          .offset(x = knobX)
          .size(24.dp)
          .background(EG.surface, CircleShape)
          .border(2.dp, EG.outline, CircleShape),
      )
    }
  }
}
