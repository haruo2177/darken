package io.github.haruo2177.darken.service

import io.github.haruo2177.darken.GuideRequest
import io.github.haruo2177.darken.domain.model.CONNECTING_DISPLAY_DELAY_MS
import io.github.haruo2177.darken.domain.model.ToggleResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DimTileStateTest {

    private val enabled = MutableStateFlow(false)
    private val serviceRunning = MutableStateFlow(false)

    /** ボタンの表示を購読し、最新の表示を返す関数を返す。 */
    private fun TestScope.collectTileState(): () -> DimTileState? {
        var latest: DimTileState? = null
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            dimTileStates(enabled, serviceRunning).collect { latest = it }
        }
        return { latest }
    }

    private fun TestScope.advance(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    @Test
    fun `オフならオフ表示で、準備中は出ない`() = runTest {
        val state = collectTileState()

        assertEquals(DimTileState(active = false, connecting = false), state())
        advance(CONNECTING_DISPLAY_DELAY_MS * 2)
        assertEquals(DimTileState(active = false, connecting = false), state())
    }

    @Test
    fun `オンで接続中ならオン表示で、準備中は出ない`() = runTest {
        enabled.value = true
        serviceRunning.value = true
        val state = collectTileState()

        assertEquals(DimTileState(active = true, connecting = false), state())
        advance(CONNECTING_DISPLAY_DELAY_MS * 2)
        assertEquals(DimTileState(active = true, connecting = false), state())
    }

    @Test
    fun `オンで接続前ならすぐオン表示になり、待ち時間を過ぎると準備中を添える`() = runTest {
        val state = collectTileState()

        enabled.value = true
        assertEquals(DimTileState(active = true, connecting = false), state())

        advance(CONNECTING_DISPLAY_DELAY_MS - 1)
        assertEquals(DimTileState(active = true, connecting = false), state())

        advance(1)
        assertEquals(DimTileState(active = true, connecting = true), state())
    }

    @Test
    fun `待っている間に接続されれば、準備中は出ない`() = runTest {
        val state = collectTileState()

        enabled.value = true
        advance(CONNECTING_DISPLAY_DELAY_MS / 2)
        serviceRunning.value = true
        advance(CONNECTING_DISPLAY_DELAY_MS * 2)

        assertEquals(DimTileState(active = true, connecting = false), state())
    }

    @Test
    fun `準備中が出ているときに接続されると、すぐ消える`() = runTest {
        val state = collectTileState()
        enabled.value = true
        advance(CONNECTING_DISPLAY_DELAY_MS)
        assertEquals(DimTileState(active = true, connecting = true), state())

        serviceRunning.value = true

        // 時間を進めなくても消える
        assertEquals(DimTileState(active = true, connecting = false), state())
    }

    @Test
    fun `準備中が出ているときにオフになると、すぐオフ表示になる`() = runTest {
        val state = collectTileState()
        enabled.value = true
        advance(CONNECTING_DISPLAY_DELAY_MS)
        assertEquals(DimTileState(active = true, connecting = true), state())

        enabled.value = false

        assertEquals(DimTileState(active = false, connecting = false), state())
    }

    @Test
    fun `購読した直後に、待たずに表示が決まる（暗さの読み込みも待たない）`() = runTest {
        // 暗さの読み込み前でも、オン/オフは作った時点から分かる
        enabled.value = true
        val state = collectTileState()

        assertEquals(DimTileState(active = true, connecting = false), state())
    }

    @Test
    fun `切り替えられたときは案内を出さない`() {
        assertNull(guideAfterTileClick(turningOn = true, result = ToggleResult.DONE))
        assertNull(guideAfterTileClick(turningOn = false, result = ToggleResult.DONE))
    }

    @Test
    fun `許可がなくて切り替えられなかったときは、押した向きの案内を出す`() {
        assertEquals(GuideRequest.TURN_ON, guideAfterTileClick(turningOn = true, result = ToggleResult.NEEDS_PERMISSION))
        assertEquals(GuideRequest.TURN_OFF, guideAfterTileClick(turningOn = false, result = ToggleResult.NEEDS_PERMISSION))
    }
}
