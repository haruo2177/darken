package io.github.haruo2177.darken.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.haruo2177.darken.GuideRequest
import io.github.haruo2177.darken.domain.model.CONNECTING_DISPLAY_DELAY_MS as SHARED_CONNECTING_DISPLAY_DELAY_MS
import io.github.haruo2177.darken.domain.model.DimState
import io.github.haruo2177.darken.domain.model.ToggleResult
import io.github.haruo2177.darken.domain.model.connectingDisplay
import io.github.haruo2177.darken.domain.repository.DimRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class MainViewModel @Inject constructor(
    private val dimRepository: DimRepository,
) : ViewModel() {

    /** 許可がなくて切り替えられなかったあとの、案内の進み具合。メモリ上にだけ持つ。 */
    private enum class GuideState {
        /** 案内を出していない。 */
        NONE,

        /** 案内を表示中で、まだ設定を開いていない。 */
        SHOWING,

        /** 案内から設定を開いた。次に画面へ戻ったとき、案内を閉じる。 */
        SETTINGS_OPENED,
    }

    /** 案内の進み具合と、オフ用の案内か（false ならオン用）。 */
    private data class Guide(val state: GuideState, val forOff: Boolean = false)

    private val guide = MutableStateFlow(Guide(GuideState.NONE))

    /**
     * 「準備中…」を出すか。オンで接続前の状態が [CONNECTING_DISPLAY_DELAY_MS] 以上続いたときだけ true にする（[connectingDisplay]）。
     * 画面のオン表示に合わせ、読み込み前（null）はオフとして扱う。
     */
    private val showConnecting: Flow<Boolean> = connectingDisplay(
        enabled = dimRepository.dimState.map { it?.enabled == true },
        serviceRunning = dimRepository.serviceRunning,
    )

    val uiState: StateFlow<MainUiState> = combine(
        dimRepository.dimState,
        dimRepository.canTurnOnAutomatically,
        guide,
        showConnecting,
    ) { dimState, canTurnOn, currentGuide, connecting ->
        buildUiState(dimState, connecting, canTurnOn, currentGuide)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        // 読み込み済みなら最初から正しい状態を出し、画面を開いた直後のちらつきを防ぐ
        // 準備中は待ってから出すので、最初は出さない
        buildUiState(
            dimRepository.dimState.value,
            connecting = false,
            dimRepository.canTurnOnAutomatically.value,
            guide.value,
        ),
    )

    private fun buildUiState(
        dimState: DimState?,
        connecting: Boolean,
        canTurnOn: Boolean,
        guide: Guide,
    ): MainUiState {
        val enabled = dimState?.enabled == true
        return MainUiState(
            isLoading = dimState == null,
            dimEnabled = enabled,
            connecting = enabled && connecting,
            brightness = MainUiState.brightnessFromLevel(dimState?.level ?: DimState.DEFAULT_LEVEL),
            canTurnOnAutomatically = canTurnOn,
            showPermissionGuide = guide.state != GuideState.NONE,
            permissionGuideForOff = guide.forOff,
        )
    }

    /** スイッチの操作。許可がなくて切り替えられなかったときだけ、設定画面への案内を出す。 */
    fun onToggle(enabled: Boolean) {
        val result = if (enabled) dimRepository.turnOn() else dimRepository.turnOff()
        guide.value = when (result) {
            ToggleResult.DONE -> Guide(GuideState.NONE)
            ToggleResult.NEEDS_PERMISSION -> Guide(GuideState.SHOWING, forOff = !enabled)
        }
    }

    /** スライダーで明るさを変える。暗さに変えて保存する。オン/オフは変えない（オフのときに動かしても暗くならない）。 */
    fun onBrightnessChange(brightness: Float) {
        dimRepository.setLevel(MainUiState.levelFromBrightness(brightness))
    }

    /**
     * 通知バーのボタンから、案内を出すよう頼まれた（許可がなくて切り替えられなかった）。案内を出すだけで、オン/オフは変えない。
     * 一覧を読み直し、すでに頼まれた向きになっていれば（画面を開くまでに設定画面で切り替えたなど）案内は出さない。
     * オフ用は、サービスがすでにつながっていれば出さない（許可がなくてもスイッチだけでオフにできるため）。
     * 暗さの読み込み前でも、オン/オフ（[DimRepository.enabled]）は分かるので判断できる。
     */
    fun onGuideRequested(request: GuideRequest) {
        dimRepository.refresh()
        val forOff = request == GuideRequest.TURN_OFF
        val alreadyDone = dimRepository.enabled.value != forOff
        val canTurnOffBySwitch = forOff && dimRepository.serviceRunning.value
        if (!alreadyDone && !canTurnOffBySwitch) {
            guide.value = Guide(GuideState.SHOWING, forOff = forOff)
        }
    }

    /** 案内の「設定を開く」が押された。 */
    fun onGuideSettingsOpened() {
        val current = guide.value
        if (current.state == GuideState.SHOWING) {
            guide.value = current.copy(state = GuideState.SETTINGS_OPENED)
        }
    }

    fun onGuideDismissed() {
        guide.value = Guide(GuideState.NONE)
    }

    /**
     * 画面に戻ったとき。準備の許可と有効一覧を読み直す（設定画面での操作は一覧の変化として表示に出る）。
     * 案内から設定を開いていた場合は、案内を閉じる。案内を表示しているだけのとき（画面回転など）は案内を残す。
     */
    fun onResume() {
        dimRepository.refresh()
        if (guide.value.state == GuideState.SETTINGS_OPENED) {
            guide.value = Guide(GuideState.NONE)
        }
    }

    companion object {
        /** オンで接続前の状態がこの時間（ミリ秒）続いたら「準備中…」を出す。通知バーのボタンと共通（domain の値）。 */
        internal const val CONNECTING_DISPLAY_DELAY_MS = SHARED_CONNECTING_DISPLAY_DELAY_MS
    }
}
