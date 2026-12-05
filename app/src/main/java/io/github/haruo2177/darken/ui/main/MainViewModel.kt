package io.github.haruo2177.darken.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.haruo2177.darken.domain.model.DimState
import io.github.haruo2177.darken.domain.repository.DimRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class MainViewModel @Inject constructor(
    private val dimRepository: DimRepository,
) : ViewModel() {

    /** 未許可のままオンを押したあとの、許可の案内の進み具合。メモリ上にだけ持つ。 */
    private enum class GuideState {
        /** 案内を出していない。 */
        NONE,

        /** 案内を表示中で、まだ設定を開いていない。 */
        SHOWING,

        /** 案内から設定を開いた。次に画面へ戻ったとき、許可済みならオンにする。 */
        SETTINGS_OPENED,
    }

    private val guideState = MutableStateFlow(GuideState.NONE)

    val uiState: StateFlow<MainUiState> = combine(
        dimRepository.dimState,
        dimRepository.serviceRunning,
        guideState,
    ) { dimState, serviceRunning, guide ->
        buildUiState(dimState, serviceRunning, guide)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        // 読み込み済みなら最初から正しい状態を出し、画面を開いた直後のちらつきを防ぐ
        buildUiState(
            dimRepository.dimState.value,
            dimRepository.serviceRunning.value,
            guideState.value,
        ),
    )

    private fun buildUiState(
        dimState: DimState?,
        serviceRunning: Boolean,
        guide: GuideState,
    ): MainUiState = MainUiState(
        isLoading = dimState == null,
        dimEnabled = dimState?.enabled == true && serviceRunning,
        brightness = MainUiState.brightnessFromLevel(dimState?.level ?: DimState.DEFAULT_LEVEL),
        serviceRunning = serviceRunning,
        showPermissionGuide = guide != GuideState.NONE,
    )

    fun onToggle(enabled: Boolean) {
        if (!enabled) {
            dimRepository.setEnabled(false)
            guideState.value = GuideState.NONE
        } else if (dimRepository.serviceRunning.value) {
            dimRepository.setEnabled(true)
        } else {
            guideState.value = GuideState.SHOWING
        }
    }

    /** スライダーで明るさを変える。暗さに変えて保存する。オン/オフは変えない（オフのときに動かしても暗くならない）。 */
    fun onBrightnessChange(brightness: Float) {
        dimRepository.setLevel(MainUiState.levelFromBrightness(brightness))
    }

    /** 案内の「設定を開く」が押された。 */
    fun onGuideSettingsOpened() {
        if (guideState.value == GuideState.SHOWING) {
            guideState.value = GuideState.SETTINGS_OPENED
        }
    }

    fun onGuideDismissed() {
        guideState.value = GuideState.NONE
    }

    /**
     * 画面に戻ったとき。案内から設定を開いていた場合だけ、許可済みならオンにして案内を閉じる。
     * 案内を表示しているだけのとき（画面回転など）は何もしない。
     */
    fun onResume() {
        if (guideState.value != GuideState.SETTINGS_OPENED) return
        if (dimRepository.serviceRunning.value) {
            dimRepository.setEnabled(true)
        }
        guideState.value = GuideState.NONE
    }
}
