package io.github.haruo2177.darken.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import io.github.haruo2177.darken.di.ApplicationScope
import io.github.haruo2177.darken.domain.model.DimState
import io.github.haruo2177.darken.domain.repository.DimRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 望むオン/オフと暗さを DataStore に保存する実装。
 * 変更はメモリ上の状態にすぐ反映し、保存は [scope] で最新の値だけを順に書く。
 * 「サービスが未稼働ならオンにできない」をここで保証する。書き込みの呼び出しはメインスレッドの想定。
 */
@Singleton
class DataStoreDimRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @ApplicationScope private val scope: CoroutineScope,
) : DimRepository {

    private val _dimState = MutableStateFlow<DimState?>(null)
    override val dimState: StateFlow<DimState?> = _dimState.asStateFlow()

    private val _serviceRunning = MutableStateFlow(false)
    override val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    init {
        scope.launch {
            val loaded = load()
            if (_dimState.compareAndSet(null, loaded)) {
                saveChanges(loaded)
            }
        }
    }

    override fun setEnabled(enabled: Boolean) {
        if (enabled && !_serviceRunning.value) return
        _dimState.update { it?.copy(enabled = enabled) }
    }

    override fun setLevel(level: Float) {
        _dimState.update { it?.copy(level = DimState.coerceLevel(level)) }
    }

    override fun setServiceRunning(running: Boolean) {
        _serviceRunning.value = running
    }

    /** 保存した値を読む。読めないときは既定値にする。暗さは上下限に収める。 */
    private suspend fun load(): DimState {
        val preferences = dataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .first()
        return DimState(
            enabled = preferences[KEY_ENABLED] ?: false,
            level = DimState.coerceLevel(preferences[KEY_LEVEL] ?: DimState.DEFAULT_LEVEL),
        )
    }

    /**
     * 状態が変わるたびに保存する。StateFlow は途中の値を飛ばすので、書き込み中に変わっても最新の値だけを書く。
     * 捕まえるのは書き込みの失敗（IOException）だけで、次の変更でまた書く。
     * それ以外の例外は不具合なので意図的に伝える。CancellationException も捕まえない（スコープの終了を妨げないため）。
     */
    private suspend fun saveChanges(loaded: DimState) {
        var saved = loaded
        _dimState.filterNotNull().collect { state ->
            if (state == saved) return@collect
            try {
                dataStore.edit { preferences ->
                    preferences[KEY_ENABLED] = state.enabled
                    preferences[KEY_LEVEL] = state.level
                }
                saved = state
            } catch (e: IOException) {
                // 保存できなくても、メモリ上の状態はそのまま使う
            }
        }
    }

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("dim_enabled")
        val KEY_LEVEL = floatPreferencesKey("dim_level")
    }
}
