package io.github.haruo2177.darken.data.repository

import io.github.haruo2177.darken.domain.model.DimState
import io.github.haruo2177.darken.domain.repository.DimRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 状態をメモリ上にだけ持つ実装（永続化は #4）。
 * 「サービスが未稼働なら enabled は必ず false」をここで保証する。呼び出しはメインスレッドの想定。
 */
@Singleton
class InMemoryDimRepository @Inject constructor() : DimRepository {

    private val _dimState = MutableStateFlow(DimState())
    override val dimState: StateFlow<DimState> = _dimState.asStateFlow()

    private val _serviceRunning = MutableStateFlow(false)
    override val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    override fun setEnabled(enabled: Boolean) {
        if (enabled && !_serviceRunning.value) return
        _dimState.update { it.copy(enabled = enabled) }
    }

    override fun setServiceRunning(running: Boolean) {
        _serviceRunning.value = running
        if (!running) {
            _dimState.update { it.copy(enabled = false) }
        }
    }
}
