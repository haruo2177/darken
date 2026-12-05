package io.github.haruo2177.darken.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.haruo2177.darken.domain.model.DimState
import io.github.haruo2177.darken.domain.model.ToggleResult
import io.github.haruo2177.darken.domain.repository.DimRepository
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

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
     * 「準備中…」を出すか。オンで接続前の状態が [CONNECTING_DISPLAY_DELAY_MS] 以上続いたときだけ true にする。
     * オンにしてすぐ接続される通常の場合に、一瞬だけ表示がちらつくのを防ぐ。接続されたら（またはオフになったら）すぐ false にする。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val showConnecting: Flow<Boolean> = combine(
        dimRepository.dimState,
        dimRepository.serviceRunning,
    ) { dimState, serviceRunning ->
        dimState?.enabled == true && !serviceRunning
    }.distinctUntilChanged()
        .transformLatest { connecting ->
            if (connecting) delay(CONNECTING_DISPLAY_DELAY_MS)
            emit(connecting)
        }
        // 待っている間もほかの表示を止めないよう、最初は出さない状態から始める
        .onStart { emit(false) }
        .distinctUntilChanged()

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
        /** オンで接続前の状態がこの時間（ミリ秒）続いたら「準備中…」を出す。 */
        internal const val CONNECTING_DISPLAY_DELAY_MS = 1_000L
    }
}
