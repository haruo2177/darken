package io.github.haruo2177.darken.ui.main

import io.github.haruo2177.darken.domain.model.DimState
import io.github.haruo2177.darken.domain.model.ToggleResult
import io.github.haruo2177.darken.domain.repository.DimRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * ViewModel のテスト用。渡された値をそのまま持つ。
 * turnOn / turnOff が返す結果はテストから決め、呼ばれた回数を記録する。DONE ならオン/オフを切り替える。
 */
class FakeDimRepository : DimRepository {

    override val dimState = MutableStateFlow<DimState?>(null)
    override val enabled = MutableStateFlow(false)
    override val serviceRunning = MutableStateFlow(false)
    override val canTurnOnAutomatically = MutableStateFlow(false)
    override val disableRequests = MutableSharedFlow<Unit>()

    var turnOnResult = ToggleResult.DONE
    var turnOffResult = ToggleResult.DONE
    var turnOnCount = 0
        private set
    var turnOffCount = 0
        private set
    var refreshCount = 0
        private set

    /** 保存した値の読み込みが終わったことにする。 */
    fun finishLoading(state: DimState = DimState()) {
        dimState.value = state
        enabled.value = state.enabled
    }

    /** 外（設定画面など）で有効一覧が変わったことにする。[enabled] は読み込み前でも変わる。 */
    fun setListed(listed: Boolean) {
        enabled.value = listed
        dimState.update { it?.copy(enabled = listed) }
    }

    override fun turnOn(): ToggleResult {
        turnOnCount++
        if (turnOnResult == ToggleResult.DONE) setListed(true)
        return turnOnResult
    }

    override fun turnOff(): ToggleResult {
        turnOffCount++
        if (turnOffResult == ToggleResult.DONE) setListed(false)
        return turnOffResult
    }

    override fun setLevel(level: Float) {
        dimState.update { it?.copy(level = DimState.coerceLevel(level)) }
    }

    override fun setServiceRunning(running: Boolean) {
        serviceRunning.value = running
    }

    override fun refresh() {
        refreshCount++
    }
}
