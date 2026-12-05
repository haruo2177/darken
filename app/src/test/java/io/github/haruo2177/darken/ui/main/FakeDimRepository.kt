package io.github.haruo2177.darken.ui.main

import io.github.haruo2177.darken.domain.model.DimState
import io.github.haruo2177.darken.domain.repository.DimRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * ViewModel のテスト用。渡された値をそのまま持つ。
 * 「未稼働ならオンにできない」の規則は持たせず、ViewModel が守っているかを確かめられるようにする。
 */
class FakeDimRepository : DimRepository {

    override val dimState = MutableStateFlow<DimState?>(null)
    override val serviceRunning = MutableStateFlow(false)

    /** 保存した値の読み込みが終わったことにする。 */
    fun finishLoading(state: DimState = DimState()) {
        dimState.value = state
    }

    override fun setEnabled(enabled: Boolean) {
        dimState.update { it?.copy(enabled = enabled) }
    }

    override fun setLevel(level: Float) {
        dimState.update { it?.copy(level = DimState.coerceLevel(level)) }
    }

    override fun setServiceRunning(running: Boolean) {
        serviceRunning.value = running
    }
}
