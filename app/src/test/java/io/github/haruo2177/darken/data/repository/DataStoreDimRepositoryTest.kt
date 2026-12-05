package io.github.haruo2177.darken.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import io.github.haruo2177.darken.domain.model.DimState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** 一時フォルダの実ファイルに DataStore で読み書きして確かめる。 */
class DataStoreDimRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** 作ったスコープ。最後にすべて止める。 */
    private val scopes = mutableListOf<CoroutineScope>()

    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var repository: DataStoreDimRepository

    @After
    fun tearDown() = runBlocking {
        scopes.forEach { it.coroutineContext.job.cancelAndJoin() }
    }

    /** アプリの起動に当たる。同じファイルの DataStore を作り直すときは、先に [restart] で前のスコープを止める。 */
    private fun start() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        // 本番の create（File の renameTo で置き換える）は、Windows では既存ファイルへの 2 回目以降の書き込みに失敗する。
        // テストはパソコンで動かすので、既存ファイルも置き換えられる okio 版で同じ形式のファイルを読み書きする
        dataStore = PreferenceDataStoreFactory.createWithPath(
            scope = scope,
            produceFile = { File(tmp.root, "dim_settings.preferences_pb").absolutePath.toPath() },
        )
        repository = DataStoreDimRepository(dataStore, scope)
    }

    /** アプリの再起動に当たる。前のスコープを止めきってから、同じファイルで作り直す。 */
    private suspend fun restart() {
        scope.coroutineContext.job.cancelAndJoin()
        start()
    }

    private suspend fun awaitLoaded(): DimState =
        withTimeout(TIMEOUT_MS) { repository.dimState.first { it != null } }!!

    /**
     * [expected] が保存されるまで待つ。
     * data を購読し続けると、書き込みと重なったときに更新を受け取れないことがあったので、読み直しを繰り返す。
     */
    private suspend fun awaitSaved(expected: DimState) {
        withTimeout(TIMEOUT_MS) {
            while (true) {
                val saved = dataStore.data.first()
                if (saved[KEY_ENABLED] == expected.enabled && saved[KEY_LEVEL] == expected.level) break
                delay(10)
            }
        }
    }

    /** 保存済みのファイルを用意する（アプリを入れ直す前の状態に当たる）。 */
    private suspend fun writeFile(enabled: Boolean, level: Float) {
        start()
        dataStore.edit {
            it[KEY_ENABLED] = enabled
            it[KEY_LEVEL] = level
        }
        restart()
    }

    @Test
    fun `読み込み前は null で、読み込むとオフで既定の暗さ、サービスは未稼働`() = runBlocking {
        start()

        val loaded = awaitLoaded()

        assertFalse(loaded.enabled)
        assertEquals(DimState.DEFAULT_LEVEL, loaded.level)
        assertFalse(repository.serviceRunning.value)
    }

    @Test
    fun `サービスが未稼働ならオンにできない`() = runBlocking {
        start()
        awaitLoaded()

        repository.setEnabled(true)

        assertFalse(repository.dimState.value!!.enabled)
    }

    @Test
    fun `サービスが稼働中ならオンとオフを切り替えられる`() = runBlocking {
        start()
        awaitLoaded()
        repository.setServiceRunning(true)

        repository.setEnabled(true)
        assertTrue(repository.dimState.value!!.enabled)

        repository.setEnabled(false)
        assertFalse(repository.dimState.value!!.enabled)
    }

    @Test
    fun `サービスが稼働しただけではオンにならない`() = runBlocking {
        start()
        awaitLoaded()

        repository.setServiceRunning(true)

        assertTrue(repository.serviceRunning.value)
        assertFalse(repository.dimState.value!!.enabled)
    }

    @Test
    fun `サービスが止まっても望むオンは残り、再び稼働するとそのまま`() = runBlocking {
        start()
        awaitLoaded()
        repository.setServiceRunning(true)
        repository.setEnabled(true)

        repository.setServiceRunning(false)
        assertFalse(repository.serviceRunning.value)
        assertTrue(repository.dimState.value!!.enabled)

        repository.setServiceRunning(true)
        assertTrue(repository.dimState.value!!.enabled)
    }

    @Test
    fun `暗さは上下限に収めて 5% 刻みにする`() = runBlocking {
        start()
        awaitLoaded()

        repository.setLevel(0.95f)
        assertEquals(DimState.MAX_LEVEL, repository.dimState.value!!.level)

        repository.setLevel(0f)
        assertEquals(DimState.MIN_LEVEL, repository.dimState.value!!.level)

        repository.setLevel(0.73f)
        assertEquals(0.75f, repository.dimState.value!!.level)

        repository.setLevel(0.72f)
        assertEquals(0.7f, repository.dimState.value!!.level)
    }

    @Test
    fun `オフでも未稼働でも暗さは変えられ、オンにはならない`() = runBlocking {
        start()
        awaitLoaded()

        repository.setLevel(0.7f)

        assertEquals(0.7f, repository.dimState.value!!.level)
        assertFalse(repository.dimState.value!!.enabled)
    }

    @Test
    fun `オンとオフを切り替えても暗さは変わらない`() = runBlocking {
        start()
        awaitLoaded()
        repository.setServiceRunning(true)
        repository.setLevel(0.3f)

        repository.setEnabled(true)
        assertEquals(0.3f, repository.dimState.value!!.level)

        repository.setEnabled(false)
        assertEquals(0.3f, repository.dimState.value!!.level)
    }

    @Test
    fun `作り直すと保存したオンと暗さに戻り、サービスは未稼働から始まる`() = runBlocking {
        start()
        awaitLoaded()
        repository.setServiceRunning(true)
        repository.setEnabled(true)
        repository.setLevel(0.8f)
        awaitSaved(DimState(enabled = true, level = 0.8f))

        restart()

        assertEquals(DimState(enabled = true, level = 0.8f), awaitLoaded())
        assertFalse(repository.serviceRunning.value)
    }

    @Test
    fun `作り直すと保存したオフと暗さに戻る`() = runBlocking {
        start()
        awaitLoaded()
        repository.setServiceRunning(true)
        repository.setEnabled(true)
        repository.setLevel(0.3f)
        repository.setEnabled(false)
        awaitSaved(DimState(enabled = false, level = 0.3f))

        restart()

        assertEquals(DimState(enabled = false, level = 0.3f), awaitLoaded())
    }

    @Test
    fun `保存された暗さが上限を超えていたら上限にする`() = runBlocking {
        writeFile(enabled = true, level = 1.0f)

        assertEquals(DimState(enabled = true, level = DimState.MAX_LEVEL), awaitLoaded())
    }

    @Test
    fun `保存された暗さが下限未満なら下限にする`() = runBlocking {
        writeFile(enabled = false, level = 0.0f)

        assertEquals(DimState(enabled = false, level = DimState.MIN_LEVEL), awaitLoaded())
    }

    @Test
    fun `保存された暗さが 5% 刻みでなければ最も近い 5% 刻みにする`() = runBlocking {
        writeFile(enabled = true, level = 0.73f)

        assertEquals(DimState(enabled = true, level = 0.75f), awaitLoaded())
    }

    @Test
    fun `保存された暗さが NaN なら既定値にする`() = runBlocking {
        writeFile(enabled = false, level = Float.NaN)

        assertEquals(DimState(enabled = false, level = DimState.DEFAULT_LEVEL), awaitLoaded())
    }

    @Test
    fun `読み込み前の書き込みは無視する`() = runBlocking {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        repository = DataStoreDimRepository(NeverLoadingDataStore(), scope)

        repository.setServiceRunning(true)
        repository.setEnabled(true)
        repository.setLevel(0.7f)

        assertNull(repository.dimState.value)
        assertTrue(repository.serviceRunning.value)
    }

    /** いつまでも値を出さない DataStore。読み込みが終わらない状況を作る。 */
    private class NeverLoadingDataStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { awaitCancellation() }

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            error("読み込み前に書き込まれた")
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        val KEY_ENABLED = booleanPreferencesKey("dim_enabled")
        val KEY_LEVEL = floatPreferencesKey("dim_level")
    }
}
