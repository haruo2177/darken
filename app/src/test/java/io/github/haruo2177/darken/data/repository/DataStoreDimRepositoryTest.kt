package io.github.haruo2177.darken.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import io.github.haruo2177.darken.data.system.FakeAccessibilitySettings
import io.github.haruo2177.darken.data.system.FakeAccessibilitySettings.Companion.DARKEN
import io.github.haruo2177.darken.data.system.FakeAccessibilitySettings.Companion.OTHER
import io.github.haruo2177.darken.domain.model.DimState
import io.github.haruo2177.darken.domain.model.ToggleResult
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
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

/** 一時フォルダの実ファイルに DataStore で読み書きし、有効一覧は Fake で確かめる。 */
class DataStoreDimRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** 作ったスコープ。最後にすべて止める。 */
    private val scopes = mutableListOf<CoroutineScope>()

    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var settings: FakeAccessibilitySettings
    private lateinit var repository: DataStoreDimRepository

    @After
    fun tearDown() = runBlocking {
        scopes.forEach { it.coroutineContext.job.cancelAndJoin() }
    }

    /**
     * アプリの起動に当たる。同じファイルの DataStore を作り直すときは、先に [restart] で前のスコープを止める。
     * [settings] を渡さなければ、Darken のいない一覧・許可なしから始める。
     */
    private fun start(settings: FakeAccessibilitySettings = FakeAccessibilitySettings()) {
        this.settings = settings
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        // 本番の create（File の renameTo で置き換える）は、Windows では既存ファイルへの 2 回目以降の書き込みに失敗する。
        // テストはパソコンで動かすので、既存ファイルも置き換えられる okio 版で同じ形式のファイルを読み書きする
        dataStore = PreferenceDataStoreFactory.createWithPath(
            scope = scope,
            produceFile = { File(tmp.root, "dim_settings.preferences_pb").absolutePath.toPath() },
        )
        repository = DataStoreDimRepository(dataStore, settings, scope)
    }

    /** アプリの再起動に当たる。前のスコープを止めきってから、同じファイルで作り直す。 */
    private suspend fun restart() {
        scope.coroutineContext.job.cancelAndJoin()
        start(settings)
    }

    private suspend fun awaitLoaded(): DimState =
        withTimeout(TIMEOUT_MS) { repository.dimState.first { it != null } }!!

    /**
     * 暗さ [expected] が保存され、古いキーが消えるまで待つ。
     * data を購読し続けると、書き込みと重なったときに更新を受け取れないことがあったので、読み直しを繰り返す。
     */
    private suspend fun awaitSaved(expected: Float) {
        withTimeout(TIMEOUT_MS) {
            while (true) {
                val saved = dataStore.data.first()
                if (saved[KEY_LEVEL] == expected && saved[KEY_ENABLED_LEGACY] == null) break
                delay(10)
            }
        }
    }

    /** 保存済みのファイルを用意する（アプリを入れ直す前の状態に当たる）。[legacyEnabled] は #4 の版が書いたオン/オフ。 */
    private suspend fun writeFile(level: Float, legacyEnabled: Boolean? = null) {
        start()
        dataStore.edit {
            it[KEY_LEVEL] = level
            if (legacyEnabled != null) it[KEY_ENABLED_LEGACY] = legacyEnabled
        }
        restart()
    }

    @Test
    fun `読み込み前は null で、読み込むとオフで既定の暗さ、サービスは未稼働、準備の許可なし`() = runBlocking {
        start()

        val loaded = awaitLoaded()

        assertFalse(loaded.enabled)
        assertEquals(DimState.DEFAULT_LEVEL, loaded.level)
        assertFalse(repository.serviceRunning.value)
        assertFalse(repository.canTurnOnAutomatically.value)
    }

    @Test
    fun `起動時の一覧に Darken がいれば最初からオンで、許可も最初から読む`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = "$OTHER:$DARKEN", canWrite = true))

        // 一覧と許可は作った時点で同期的に読んでいる
        assertTrue(repository.canTurnOnAutomatically.value)
        assertTrue(awaitLoaded().enabled)
    }

    @Test
    fun `許可がないときの turnOn は NEEDS_PERMISSION を返し、書き込まない`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = OTHER))
        awaitLoaded()

        assertEquals(ToggleResult.NEEDS_PERMISSION, repository.turnOn())

        assertTrue(settings.writes.isEmpty())
        assertFalse(repository.dimState.value!!.enabled)
    }

    @Test
    fun `許可があるときの turnOn は Darken を末尾に足し、ほかのアプリは残り、直後からオン`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = OTHER, canWrite = true))
        awaitLoaded()

        assertEquals(ToggleResult.DONE, repository.turnOn())

        assertEquals(listOf("$OTHER:$DARKEN"), settings.writes)
        assertTrue(repository.dimState.value!!.enabled)
    }

    @Test
    fun `保持している値がオンでも、読み直して一覧にいなければ書き込む`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = "$OTHER:$DARKEN", canWrite = true))
        awaitLoaded()
        // disableSelf() の直後で、変化の合図がまだ届いていない状態
        settings.enabledServices = OTHER

        assertEquals(ToggleResult.DONE, repository.turnOn())

        assertEquals(listOf("$OTHER:$DARKEN"), settings.writes)
        assertTrue(repository.dimState.value!!.enabled)
    }

    @Test
    fun `turnOn は許可をその場で確かめ直す`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = OTHER, canWrite = true))
        awaitLoaded()
        settings.canWrite = false

        assertEquals(ToggleResult.NEEDS_PERMISSION, repository.turnOn())

        assertTrue(settings.writes.isEmpty())
        assertFalse(repository.canTurnOnAutomatically.value)
    }

    @Test
    fun `一覧にいて接続中の turnOn は書き込まない`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = "$OTHER:$DARKEN", canWrite = true))
        awaitLoaded()
        repository.setServiceRunning(true)

        assertEquals(ToggleResult.DONE, repository.turnOn())

        assertTrue(settings.writes.isEmpty())
        assertTrue(repository.dimState.value!!.enabled)
    }

    @Test
    fun `一覧にいるのに接続されていないときの turnOn は、除いてから足し直す`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = "$DARKEN:$OTHER", canWrite = true))
        awaitLoaded()

        assertEquals(ToggleResult.DONE, repository.turnOn())

        assertEquals(listOf(OTHER, "$OTHER:$DARKEN"), settings.writes)
        assertTrue(repository.dimState.value!!.enabled)
    }

    @Test
    fun `一覧にいるのに接続されておらず許可もないときの turnOn は NEEDS_PERMISSION`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = "$OTHER:$DARKEN"))
        awaitLoaded()

        assertEquals(ToggleResult.NEEDS_PERMISSION, repository.turnOn())

        assertTrue(settings.writes.isEmpty())
        assertTrue(repository.dimState.value!!.enabled)
    }

    @Test
    fun `接続中の turnOff はオフ要求を 1 回出し、一覧は書かない`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = "$OTHER:$DARKEN", canWrite = true))
        awaitLoaded()
        val received = mutableListOf<Unit>()
        // サービスと同じく、購読を始めてから接続済みを伝える
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            repository.disableRequests.collect { received += it }
        }
        repository.setServiceRunning(true)

        assertEquals(ToggleResult.DONE, repository.turnOff())

        withTimeout(TIMEOUT_MS) { while (received.isEmpty()) delay(10) }
        delay(50)
        assertEquals(1, received.size)
        assertTrue(settings.writes.isEmpty())
        collector.cancel()
    }

    @Test
    fun `接続中でもオフ要求の購読がなければ、接続していないときと同じに一覧から除く`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = "$OTHER:$DARKEN", canWrite = true))
        awaitLoaded()
        repository.setServiceRunning(true)

        assertEquals(ToggleResult.DONE, repository.turnOff())

        assertEquals(listOf(OTHER), settings.writes)
        assertFalse(repository.dimState.value!!.enabled)
    }

    @Test
    fun `接続していないときの turnOff は、許可があれば Darken だけを除く`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = "$OTHER:$DARKEN", canWrite = true))
        awaitLoaded()

        assertEquals(ToggleResult.DONE, repository.turnOff())

        assertEquals(listOf(OTHER), settings.writes)
        assertFalse(repository.dimState.value!!.enabled)
    }

    @Test
    fun `Darken だけのときの turnOff は空文字を書く`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = DARKEN, canWrite = true))
        awaitLoaded()

        assertEquals(ToggleResult.DONE, repository.turnOff())

        assertEquals(listOf(""), settings.writes)
    }

    @Test
    fun `接続していないときの turnOff は、許可がなければ NEEDS_PERMISSION`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = "$OTHER:$DARKEN"))
        awaitLoaded()

        assertEquals(ToggleResult.NEEDS_PERMISSION, repository.turnOff())

        assertTrue(settings.writes.isEmpty())
        assertTrue(repository.dimState.value!!.enabled)
    }

    @Test
    fun `一覧にいないときの turnOff は何も書かずに DONE`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = OTHER))
        awaitLoaded()

        assertEquals(ToggleResult.DONE, repository.turnOff())

        assertTrue(settings.writes.isEmpty())
        assertFalse(repository.dimState.value!!.enabled)
    }

    @Test
    fun `turnOn の書き込みで権限の例外が出たら NEEDS_PERMISSION で、準備の許可なしと表示する`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = OTHER, canWrite = true))
        awaitLoaded()
        settings.failWrite = true

        assertEquals(ToggleResult.NEEDS_PERMISSION, repository.turnOn())

        assertFalse(repository.canTurnOnAutomatically.value)
        assertFalse(repository.dimState.value!!.enabled)
    }

    @Test
    fun `turnOff の書き込みで権限の例外が出たら NEEDS_PERMISSION で、準備の許可なしと表示する`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = "$OTHER:$DARKEN", canWrite = true))
        awaitLoaded()
        settings.failWrite = true

        assertEquals(ToggleResult.NEEDS_PERMISSION, repository.turnOff())

        assertFalse(repository.canTurnOnAutomatically.value)
        assertTrue(repository.dimState.value!!.enabled)
    }

    @Test
    fun `外から一覧が変わったら、読み直して反映する（設定画面でのオンとオフ）`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = OTHER))
        awaitLoaded()

        settings.changeExternally("$OTHER:$DARKEN")
        withTimeout(TIMEOUT_MS) { repository.dimState.first { it!!.enabled } }

        settings.changeExternally(OTHER)
        withTimeout(TIMEOUT_MS) { repository.dimState.first { !it!!.enabled } }
        Unit
    }

    @Test
    fun `接続と切断は直後の値に反映され、そのとき一覧も読み直す`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = OTHER))
        awaitLoaded()
        settings.enabledServices = "$OTHER:$DARKEN"

        repository.setServiceRunning(true)
        assertTrue(repository.serviceRunning.value)
        assertTrue(repository.dimState.value!!.enabled)

        repository.setServiceRunning(false)
        assertFalse(repository.serviceRunning.value)
    }

    @Test
    fun `refresh で準備の許可と一覧を読み直す`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = OTHER))
        awaitLoaded()
        settings.canWrite = true
        settings.enabledServices = "$OTHER:$DARKEN"

        repository.refresh()

        assertTrue(repository.canTurnOnAutomatically.value)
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
    fun `オフでも暗さは変えられ、オンにはならない`() = runBlocking {
        start()
        awaitLoaded()

        repository.setLevel(0.7f)

        assertEquals(0.7f, repository.dimState.value!!.level)
        assertFalse(repository.dimState.value!!.enabled)
    }

    @Test
    fun `オンとオフを切り替えても暗さは変わらない`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = OTHER, canWrite = true))
        awaitLoaded()
        repository.setLevel(0.3f)

        repository.turnOn()
        assertEquals(0.3f, repository.dimState.value!!.level)

        repository.turnOff()
        assertEquals(0.3f, repository.dimState.value!!.level)
    }

    @Test
    fun `作り直すと保存した暗さに戻り、サービスは未稼働から始まる`() = runBlocking {
        start()
        awaitLoaded()
        repository.setServiceRunning(true)
        repository.setLevel(0.8f)
        awaitSaved(0.8f)

        restart()

        assertEquals(DimState(enabled = false, level = 0.8f), awaitLoaded())
        assertFalse(repository.serviceRunning.value)
    }

    @Test
    fun `古いファイルにオンが保存されていてもオンにはならず、暗さだけを読み、次に書くとキーが消える`() = runBlocking {
        writeFile(level = 0.3f, legacyEnabled = true)

        assertEquals(DimState(enabled = false, level = 0.3f), awaitLoaded())

        repository.setLevel(0.6f)
        awaitSaved(0.6f)
    }

    @Test
    fun `保存された暗さが上限を超えていたら上限にする`() = runBlocking {
        writeFile(level = 1.0f)

        assertEquals(DimState.MAX_LEVEL, awaitLoaded().level)
    }

    @Test
    fun `保存された暗さが下限未満なら下限にする`() = runBlocking {
        writeFile(level = 0.0f)

        assertEquals(DimState.MIN_LEVEL, awaitLoaded().level)
    }

    @Test
    fun `保存された暗さが 5% 刻みでなければ最も近い 5% 刻みにする`() = runBlocking {
        writeFile(level = 0.73f)

        assertEquals(0.75f, awaitLoaded().level)
    }

    @Test
    fun `保存された暗さが NaN なら既定値にする`() = runBlocking {
        writeFile(level = Float.NaN)

        assertEquals(DimState.DEFAULT_LEVEL, awaitLoaded().level)
    }

    @Test
    fun `読み込み前の暗さの書き込みは無視する`() = runBlocking {
        settings = FakeAccessibilitySettings()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        repository = DataStoreDimRepository(NeverLoadingDataStore(), settings, scope)

        repository.setServiceRunning(true)
        repository.setLevel(0.7f)

        assertNull(repository.dimState.value)
        assertTrue(repository.serviceRunning.value)
    }

    @Test
    fun `オン_オフ（enabled）は暗さの読み込みを待たず、作った時点から一覧のとおり`() = runBlocking {
        settings = FakeAccessibilitySettings(enabledServices = "$OTHER:$DARKEN")
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        repository = DataStoreDimRepository(NeverLoadingDataStore(), settings, scope)

        assertNull(repository.dimState.value)
        assertTrue(repository.enabled.value)

        settings.enabledServices = OTHER
        repository.refresh()
        assertFalse(repository.enabled.value)
    }

    @Test
    fun `読み込み後のオン_オフ（enabled）は、turnOn・turnOff・外からの変化のあとも dimState と一致する`() = runBlocking {
        start(FakeAccessibilitySettings(enabledServices = OTHER, canWrite = true))
        awaitLoaded()
        assertFalse(repository.enabled.value)

        repository.turnOn()
        assertTrue(repository.enabled.value)
        assertEquals(repository.dimState.value!!.enabled, repository.enabled.value)

        repository.turnOff()
        assertFalse(repository.enabled.value)
        assertEquals(repository.dimState.value!!.enabled, repository.enabled.value)

        settings.changeExternally("$OTHER:$DARKEN")
        withTimeout(TIMEOUT_MS) { repository.enabled.first { it } }
        assertEquals(repository.dimState.value!!.enabled, repository.enabled.value)
    }

    /** いつまでも値を出さない DataStore。読み込みが終わらない状況を作る。 */
    private class NeverLoadingDataStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { awaitCancellation() }

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            error("読み込み前に書き込まれた")
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        val KEY_ENABLED_LEGACY = booleanPreferencesKey("dim_enabled")
        val KEY_LEVEL = floatPreferencesKey("dim_level")
    }
}
