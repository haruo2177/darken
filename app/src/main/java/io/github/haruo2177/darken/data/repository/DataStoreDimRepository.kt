package io.github.haruo2177.darken.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import io.github.haruo2177.darken.data.system.AccessibilitySettings
import io.github.haruo2177.darken.data.system.EnabledServices
import io.github.haruo2177.darken.di.ApplicationScope
import io.github.haruo2177.darken.domain.model.DimState
import io.github.haruo2177.darken.domain.model.ToggleResult
import io.github.haruo2177.darken.domain.repository.DimRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * オン/オフはユーザー補助の有効一覧（[AccessibilitySettings]）そのもので決め、暗さだけを DataStore に保存する実装。
 * 状態は呼び出しの中で同期的に更新する（直後に value を読めば反映されている）。保存は [scope] で最新の暗さだけを順に書く。
 * 一覧を使う判断は、保持している値ではなく、その場で読み直した値で行う。書き換えるのは一覧の Darken の項目だけ。
 */
@Singleton
class DataStoreDimRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val settings: AccessibilitySettings,
    @ApplicationScope private val scope: CoroutineScope,
) : DimRepository {

    /** 公開する 4 つの値のもと。[lock] の中でだけ読み書きする。 */
    private data class Internal(
        /** 暗さ。読み込み前は null。 */
        val level: Float?,
        /** 有効一覧に Darken がいるか。 */
        val listed: Boolean,
        /** サービスが接続中か。 */
        val running: Boolean,
        /** 準備の許可があるか。 */
        val canWrite: Boolean,
    )

    private val lock = Any()
    private var internal = Internal(level = null, listed = false, running = false, canWrite = false)

    private val _dimState = MutableStateFlow<DimState?>(null)
    override val dimState: StateFlow<DimState?> = _dimState.asStateFlow()

    // init の refresh() より前に宣言する（宣言の順に初期化されるため）
    private val _enabled = MutableStateFlow(false)
    override val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _serviceRunning = MutableStateFlow(false)
    override val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    private val _canTurnOn = MutableStateFlow(false)
    override val canTurnOnAutomatically: StateFlow<Boolean> = _canTurnOn.asStateFlow()

    private val _disableRequests =
        MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val disableRequests: Flow<Unit> = _disableRequests.asSharedFlow()

    init {
        // サービスから起動しても画面から起動しても最初の表示が正しくなるよう、一覧と許可はここで同期的に読む
        refresh()
        scope.launch {
            // 合図の順番には頼らず、合図のたびに読み直す（設定画面での直接操作や disableSelf() もここで反映される）
            settings.enabledServicesChanges.collect {
                mutate { it.copy(listed = isListed()) }
            }
        }
        scope.launch {
            val loaded = load()
            mutate { if (it.level == null) it.copy(level = loaded) else it }
            saveChanges(loaded)
        }
    }

    override fun turnOn(): ToggleResult = synchronized(lock) {
        val list = settings.readEnabledServices()
        val id = settings.darkenServiceId
        val canWrite = settings.canWriteSecureSettings()
        when {
            !EnabledServices.contains(list, id) -> {
                if (!canWrite || !settings.writeEnabledServices(EnabledServices.add(list, id))) {
                    mutate { it.copy(listed = false, canWrite = false) }
                    return ToggleResult.NEEDS_PERMISSION
                }
                mutate { it.copy(listed = true, canWrite = true) }
            }

            internal.running -> mutate { it.copy(listed = true, canWrite = canWrite) }

            else -> {
                // 一覧にいるのに接続されていない。同じ値を書き直してもつなぎ直されないので、除いてから足し直す（#10 で実機確認）
                if (!canWrite) {
                    mutate { it.copy(listed = true, canWrite = false) }
                    return ToggleResult.NEEDS_PERMISSION
                }
                val removed = EnabledServices.remove(list, id)
                if (!settings.writeEnabledServices(removed)) {
                    mutate { it.copy(listed = true, canWrite = false) }
                    return ToggleResult.NEEDS_PERMISSION
                }
                if (!settings.writeEnabledServices(EnabledServices.add(removed, id))) {
                    mutate { it.copy(listed = false, canWrite = false) }
                    return ToggleResult.NEEDS_PERMISSION
                }
                mutate { it.copy(listed = true, canWrite = true) }
            }
        }
        ToggleResult.DONE
    }

    override fun turnOff(): ToggleResult {
        // 購読していなければ受け取る相手がいないので、接続していないときと同じに扱う
        val serviceConnected = synchronized(lock) { internal.running } &&
            _disableRequests.subscriptionCount.value > 0
        if (!serviceConnected) return turnOffWithoutService()
        // 購読側の処理（膜を消して disableSelf()）が lock の中で走らないよう、出来事は lock の外で出す
        _disableRequests.tryEmit(Unit)
        return ToggleResult.DONE
    }

    /** サービスが接続していないときのオフ。許可があれば一覧から Darken だけを除く。 */
    private fun turnOffWithoutService(): ToggleResult = synchronized(lock) {
        val list = settings.readEnabledServices()
        val id = settings.darkenServiceId
        val canWrite = settings.canWriteSecureSettings()
        if (!EnabledServices.contains(list, id)) {
            mutate { it.copy(listed = false, canWrite = canWrite) }
            return ToggleResult.DONE
        }
        if (!canWrite || !settings.writeEnabledServices(EnabledServices.remove(list, id))) {
            mutate { it.copy(listed = true, canWrite = false) }
            return ToggleResult.NEEDS_PERMISSION
        }
        mutate { it.copy(listed = false, canWrite = true) }
        ToggleResult.DONE
    }

    override fun setLevel(level: Float) {
        mutate { if (it.level == null) it else it.copy(level = DimState.coerceLevel(level)) }
    }

    override fun setServiceRunning(running: Boolean) {
        mutate { it.copy(running = running, listed = isListed()) }
    }

    override fun refresh() {
        mutate { it.copy(listed = isListed(), canWrite = settings.canWriteSecureSettings()) }
    }

    private fun isListed(): Boolean =
        EnabledServices.contains(settings.readEnabledServices(), settings.darkenServiceId)

    /** 内部の状態を変え、公開する値をその場で計算し直す。状態の更新はすべてここを通す。 */
    private inline fun mutate(transform: (Internal) -> Internal) {
        synchronized(lock) {
            val next = transform(internal)
            internal = next
            _dimState.value = next.level?.let { DimState(enabled = next.listed, level = it) }
            _enabled.value = next.listed
            _serviceRunning.value = next.running
            _canTurnOn.value = next.canWrite
        }
    }

    /** 保存した暗さを読む。読めないときは既定値にする。上下限に収めて 5% 刻みに丸める。 */
    private suspend fun load(): Float {
        val preferences = dataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .first()
        return DimState.coerceLevel(preferences[KEY_LEVEL] ?: DimState.DEFAULT_LEVEL)
    }

    /**
     * 暗さが変わるたびに保存する。StateFlow は途中の値を飛ばすので、書き込み中に変わっても最新の値だけを書く。
     * 古いキー [KEY_ENABLED_LEGACY] は、ここで書くときに消す。
     * 捕まえるのは書き込みの失敗（IOException）だけで、次の変更でまた書く。
     * それ以外の例外は不具合なので意図的に伝える。CancellationException も捕まえない（スコープの終了を妨げないため）。
     */
    private suspend fun saveChanges(loaded: Float) {
        var saved = loaded
        _dimState.filterNotNull().map { it.level }.distinctUntilChanged().collect { level ->
            if (level == saved) return@collect
            try {
                dataStore.edit { preferences ->
                    preferences[KEY_LEVEL] = level
                    preferences.remove(KEY_ENABLED_LEGACY)
                }
                saved = level
            } catch (e: IOException) {
                // 保存できなくても、メモリ上の状態はそのまま使う
            }
        }
    }

    private companion object {
        /** #4 の名残。#10 で廃止（オン/オフは有効一覧で決める）。読まず、暗さを書くときに消す。 */
        val KEY_ENABLED_LEGACY = booleanPreferencesKey("dim_enabled")
        val KEY_LEVEL = floatPreferencesKey("dim_level")
    }
}
