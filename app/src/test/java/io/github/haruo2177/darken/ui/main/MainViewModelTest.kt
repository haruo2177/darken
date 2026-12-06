package io.github.haruo2177.darken.ui.main

import io.github.haruo2177.darken.GuideRequest
import io.github.haruo2177.darken.domain.model.DimState
import io.github.haruo2177.darken.domain.model.ToggleResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    private val repository = FakeDimRepository()
    private lateinit var viewModel: MainViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        // 読み込み中のテスト以外は、保存した値（オフ・既定の暗さ）を読み込み済みにしておく
        repository.finishLoading()
        viewModel = MainViewModel(repository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** uiState は WhileSubscribed なので、購読してから検証する。 */
    private fun TestScope.collectUiState() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
    }

    @Test
    fun `オンにして DONE ならオン表示になり、案内は出ない`() = runTest {
        collectUiState()

        viewModel.onToggle(true)

        assertEquals(1, repository.turnOnCount)
        assertTrue(viewModel.uiState.value.dimEnabled)
        assertFalse(viewModel.uiState.value.showPermissionGuide)
    }

    @Test
    fun `オンにして NEEDS_PERMISSION ならオン用の案内が出て、オフのまま`() = runTest {
        collectUiState()
        repository.turnOnResult = ToggleResult.NEEDS_PERMISSION

        viewModel.onToggle(true)

        assertTrue(viewModel.uiState.value.showPermissionGuide)
        assertFalse(viewModel.uiState.value.permissionGuideForOff)
        assertFalse(viewModel.uiState.value.dimEnabled)
    }

    @Test
    fun `オフにして NEEDS_PERMISSION ならオフ用の案内が出て、オンのまま`() = runTest {
        collectUiState()
        repository.setListed(true)
        repository.turnOffResult = ToggleResult.NEEDS_PERMISSION

        viewModel.onToggle(false)

        assertEquals(1, repository.turnOffCount)
        assertTrue(viewModel.uiState.value.showPermissionGuide)
        assertTrue(viewModel.uiState.value.permissionGuideForOff)
        assertTrue(viewModel.uiState.value.dimEnabled)
    }

    @Test
    fun `オンのあとオフにすると元に戻り、案内は閉じる`() = runTest {
        collectUiState()
        repository.turnOnResult = ToggleResult.NEEDS_PERMISSION
        viewModel.onToggle(true)

        viewModel.onToggle(false)

        assertFalse(viewModel.uiState.value.dimEnabled)
        assertFalse(viewModel.uiState.value.showPermissionGuide)
    }

    @Test
    fun `一覧にいれば接続前でもオン表示で、接続されるまでは準備中`() = runTest {
        collectUiState()

        repository.setListed(true)
        assertTrue(viewModel.uiState.value.dimEnabled)
        advanceTimeBy(MainViewModel.CONNECTING_DISPLAY_DELAY_MS)
        runCurrent()
        assertTrue(viewModel.uiState.value.connecting)

        repository.setServiceRunning(true)
        assertTrue(viewModel.uiState.value.dimEnabled)
        assertFalse(viewModel.uiState.value.connecting)
    }

    @Test
    fun `オンにしてすぐ接続されれば、準備中は出ない`() = runTest {
        collectUiState()

        viewModel.onToggle(true)
        assertTrue(viewModel.uiState.value.dimEnabled)
        assertFalse(viewModel.uiState.value.connecting)

        advanceTimeBy(MainViewModel.CONNECTING_DISPLAY_DELAY_MS - 1)
        runCurrent()
        assertFalse(viewModel.uiState.value.connecting)

        repository.setServiceRunning(true)
        advanceTimeBy(MainViewModel.CONNECTING_DISPLAY_DELAY_MS * 2)
        runCurrent()
        assertTrue(viewModel.uiState.value.dimEnabled)
        assertFalse(viewModel.uiState.value.connecting)
    }

    @Test
    fun `オンにして待ち時間を過ぎても接続されなければ、準備中が出る`() = runTest {
        collectUiState()

        viewModel.onToggle(true)
        advanceTimeBy(MainViewModel.CONNECTING_DISPLAY_DELAY_MS - 1)
        runCurrent()
        assertFalse(viewModel.uiState.value.connecting)

        advanceTimeBy(1)
        runCurrent()
        assertTrue(viewModel.uiState.value.dimEnabled)
        assertTrue(viewModel.uiState.value.connecting)
    }

    @Test
    fun `待っている間に明るさを変えても、待ち時間は数え直さない`() = runTest {
        collectUiState()

        viewModel.onToggle(true)
        advanceTimeBy(MainViewModel.CONNECTING_DISPLAY_DELAY_MS / 2)
        runCurrent()
        viewModel.onBrightnessChange(0.3f)
        repository.setLevel(0.6f)

        advanceTimeBy(MainViewModel.CONNECTING_DISPLAY_DELAY_MS - MainViewModel.CONNECTING_DISPLAY_DELAY_MS / 2)
        runCurrent()
        assertTrue(viewModel.uiState.value.dimEnabled)
        assertTrue(viewModel.uiState.value.connecting)
    }

    @Test
    fun `待っている間にオフにしてすぐオンに戻すと、待ち時間を最初から数え直す`() = runTest {
        collectUiState()

        viewModel.onToggle(true)
        advanceTimeBy(MainViewModel.CONNECTING_DISPLAY_DELAY_MS / 2)
        runCurrent()
        viewModel.onToggle(false)
        viewModel.onToggle(true)

        // 最初にオンにしてからの時間では、まだ出ない
        advanceTimeBy(MainViewModel.CONNECTING_DISPLAY_DELAY_MS - 1)
        runCurrent()
        assertFalse(viewModel.uiState.value.connecting)

        // オンに戻してから待ち時間が過ぎると出る
        advanceTimeBy(1)
        runCurrent()
        assertTrue(viewModel.uiState.value.dimEnabled)
        assertTrue(viewModel.uiState.value.connecting)
    }

    @Test
    fun `準備中が出ているときに接続されると、すぐ消える`() = runTest {
        collectUiState()
        viewModel.onToggle(true)
        advanceTimeBy(MainViewModel.CONNECTING_DISPLAY_DELAY_MS)
        runCurrent()
        assertTrue(viewModel.uiState.value.connecting)

        repository.setServiceRunning(true)

        // 時間を進めなくても消える
        assertFalse(viewModel.uiState.value.connecting)
        assertTrue(viewModel.uiState.value.dimEnabled)
    }

    @Test
    fun `準備中が出ているときにオフにすると、すぐ消える`() = runTest {
        collectUiState()
        viewModel.onToggle(true)
        advanceTimeBy(MainViewModel.CONNECTING_DISPLAY_DELAY_MS)
        runCurrent()
        assertTrue(viewModel.uiState.value.connecting)

        viewModel.onToggle(false)

        assertFalse(viewModel.uiState.value.connecting)
        assertFalse(viewModel.uiState.value.dimEnabled)
    }

    @Test
    fun `オフのときは接続していなくても準備中にならない`() = runTest {
        collectUiState()

        assertFalse(viewModel.uiState.value.dimEnabled)
        assertFalse(viewModel.uiState.value.connecting)
    }

    @Test
    fun `案内から設定を開き、設定画面でオンにして戻ると、オン表示で案内が閉じる`() = runTest {
        collectUiState()
        repository.turnOnResult = ToggleResult.NEEDS_PERMISSION
        viewModel.onToggle(true)
        viewModel.onGuideSettingsOpened()

        repository.setListed(true)
        repository.setServiceRunning(true)
        viewModel.onResume()

        assertTrue(viewModel.uiState.value.dimEnabled)
        assertFalse(viewModel.uiState.value.showPermissionGuide)
    }

    @Test
    fun `設定を開いて何もせずに戻ると案内が閉じ、オフのまま`() = runTest {
        collectUiState()
        repository.turnOnResult = ToggleResult.NEEDS_PERMISSION
        viewModel.onToggle(true)
        viewModel.onGuideSettingsOpened()

        viewModel.onResume()

        assertFalse(viewModel.uiState.value.showPermissionGuide)
        assertFalse(viewModel.uiState.value.dimEnabled)
    }

    @Test
    fun `案内を表示しているだけなら、onResume しても案内は残る`() = runTest {
        collectUiState()
        repository.turnOnResult = ToggleResult.NEEDS_PERMISSION
        viewModel.onToggle(true)

        viewModel.onResume()

        assertTrue(viewModel.uiState.value.showPermissionGuide)
    }

    @Test
    fun `案内をキャンセルすると閉じる`() = runTest {
        collectUiState()
        repository.turnOnResult = ToggleResult.NEEDS_PERMISSION
        viewModel.onToggle(true)

        viewModel.onGuideDismissed()

        assertFalse(viewModel.uiState.value.showPermissionGuide)
    }

    @Test
    fun `案内を出していないときの設定を開いた通知は無視する`() = runTest {
        collectUiState()

        viewModel.onGuideSettingsOpened()
        viewModel.onResume()

        assertFalse(viewModel.uiState.value.showPermissionGuide)
    }

    @Test
    fun `onResume のたびに準備の許可と一覧を読み直す`() = runTest {
        collectUiState()

        viewModel.onResume()
        viewModel.onResume()

        assertEquals(2, repository.refreshCount)
    }

    @Test
    fun `設定画面で直接オンやオフにすると表示に反映される`() = runTest {
        collectUiState()

        repository.setListed(true)
        assertTrue(viewModel.uiState.value.dimEnabled)

        repository.setListed(false)
        assertFalse(viewModel.uiState.value.dimEnabled)
    }

    @Test
    fun `準備の許可の有無を表示する`() = runTest {
        collectUiState()
        assertFalse(viewModel.uiState.value.canTurnOnAutomatically)

        repository.canTurnOnAutomatically.value = true

        assertTrue(viewModel.uiState.value.canTurnOnAutomatically)
    }

    @Test
    fun `読み込み中は isLoading で、読み込むと保存した値を表示する`() = runTest {
        repository.dimState.value = null
        viewModel = MainViewModel(repository)
        collectUiState()

        assertTrue(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.dimEnabled)

        repository.setServiceRunning(true)
        repository.finishLoading(DimState(enabled = true, level = 0.7f))

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.dimEnabled)
        // 暗さ 0.7 は明るさ 30% と表示する
        assertEquals(0.3f, viewModel.uiState.value.brightness)
        assertEquals(30, viewModel.uiState.value.brightnessPercent)
    }

    @Test
    fun `読み込み済みなら購読前から保存した値を表示する`() {
        repository.setServiceRunning(true)
        repository.canTurnOnAutomatically.value = true
        repository.finishLoading(DimState(enabled = true, level = 0.3f))

        viewModel = MainViewModel(repository)

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.dimEnabled)
        assertTrue(viewModel.uiState.value.canTurnOnAutomatically)
        assertEquals(0.7f, viewModel.uiState.value.brightness)
        assertEquals(70, viewModel.uiState.value.brightnessPercent)
    }

    @Test
    fun `明るさを変えると暗さに変えて保存し、表示に反映される`() = runTest {
        collectUiState()
        viewModel.onToggle(true)

        viewModel.onBrightnessChange(0.3f)

        assertEquals(0.7f, repository.dimState.value!!.level)
        assertEquals(0.3f, viewModel.uiState.value.brightness)
        assertEquals(30, viewModel.uiState.value.brightnessPercent)
        assertTrue(viewModel.uiState.value.dimEnabled)
    }

    @Test
    fun `明るさは 5% 刻みのどの値でも、同じ % の暗さの補数として保存し表示する`() = runTest {
        collectUiState()

        for (percent in 10..90 step 5) {
            viewModel.onBrightnessChange(percent / 100f)

            assertEquals((100 - percent) / 100f, repository.dimState.value!!.level)
            assertEquals(percent, viewModel.uiState.value.brightnessPercent)
            assertEquals(percent / 100f, viewModel.uiState.value.brightness)
        }
    }

    @Test
    fun `スライダーは 10〜90% の間で 5% ごとに止まる（両端の間に 15 か所）`() {
        assertEquals(15, MainUiState.BRIGHTNESS_SLIDER_STEPS)
    }

    @Test
    fun `5% 刻みでない明るさは、最も近い 5% 刻みとして保存し表示する`() = runTest {
        collectUiState()

        // スライダーが返す値には浮動小数の誤差が乗ることがある
        viewModel.onBrightnessChange(0.35000002f)
        assertEquals(0.65f, repository.dimState.value!!.level)
        assertEquals(0.35f, viewModel.uiState.value.brightness)
        assertEquals(35, viewModel.uiState.value.brightnessPercent)

        // 暗さ 0.73 → 0.75 なので、明るさ 27% は 25% になる
        viewModel.onBrightnessChange(0.27f)
        assertEquals(0.75f, repository.dimState.value!!.level)
        assertEquals(25, viewModel.uiState.value.brightnessPercent)
    }

    @Test
    fun `スライダーの左端は暗さの上限、右端は暗さの下限に対応する`() = runTest {
        collectUiState()
        assertEquals(0.1f, MainUiState.MIN_BRIGHTNESS)
        assertEquals(0.9f, MainUiState.MAX_BRIGHTNESS)

        viewModel.onBrightnessChange(MainUiState.MIN_BRIGHTNESS)
        assertEquals(DimState.MAX_LEVEL, repository.dimState.value!!.level)
        assertEquals(10, viewModel.uiState.value.brightnessPercent)

        viewModel.onBrightnessChange(MainUiState.MAX_BRIGHTNESS)
        assertEquals(DimState.MIN_LEVEL, repository.dimState.value!!.level)
        assertEquals(90, viewModel.uiState.value.brightnessPercent)
    }

    @Test
    fun `既定の暗さ 0_5 は明るさ 50% と表示する`() = runTest {
        collectUiState()

        assertEquals(50, viewModel.uiState.value.brightnessPercent)
        assertEquals(50, MainUiState().brightnessPercent)
    }

    @Test
    fun `オフのときに明るさを変えてもオンにならない`() = runTest {
        collectUiState()

        viewModel.onBrightnessChange(0.8f)

        assertEquals(0.2f, repository.dimState.value!!.level)
        assertEquals(80, viewModel.uiState.value.brightnessPercent)
        assertFalse(viewModel.uiState.value.dimEnabled)
        assertFalse(repository.dimState.value!!.enabled)
    }

    @Test
    fun `ボタンからオン用の案内を頼まれると、オフのときはオン用の案内を出し、切り替えはしない`() = runTest {
        collectUiState()

        viewModel.onGuideRequested(GuideRequest.TURN_ON)

        assertTrue(viewModel.uiState.value.showPermissionGuide)
        assertFalse(viewModel.uiState.value.permissionGuideForOff)
        assertFalse(viewModel.uiState.value.dimEnabled)
        assertEquals(0, repository.turnOnCount)
        assertEquals(0, repository.turnOffCount)
    }

    @Test
    fun `ボタンからオフ用の案内を頼まれると、一覧にいるときはオフ用の案内を出し、切り替えはしない`() = runTest {
        collectUiState()
        repository.setListed(true)

        viewModel.onGuideRequested(GuideRequest.TURN_OFF)

        assertTrue(viewModel.uiState.value.showPermissionGuide)
        assertTrue(viewModel.uiState.value.permissionGuideForOff)
        assertTrue(viewModel.uiState.value.dimEnabled)
        assertEquals(0, repository.turnOnCount)
        assertEquals(0, repository.turnOffCount)
    }

    @Test
    fun `ボタンからオフ用の案内を頼まれても、サービスがつながっていれば案内は出さない`() = runTest {
        collectUiState()
        repository.setListed(true)
        repository.setServiceRunning(true)

        viewModel.onGuideRequested(GuideRequest.TURN_OFF)

        assertFalse(viewModel.uiState.value.showPermissionGuide)
        assertTrue(viewModel.uiState.value.dimEnabled)
        assertEquals(0, repository.turnOffCount)
    }

    @Test
    fun `ボタンから頼まれた向きにすでになっていれば、案内は出さない`() = runTest {
        collectUiState()

        viewModel.onGuideRequested(GuideRequest.TURN_OFF)
        assertFalse(viewModel.uiState.value.showPermissionGuide)

        repository.setListed(true)
        viewModel.onGuideRequested(GuideRequest.TURN_ON)
        assertFalse(viewModel.uiState.value.showPermissionGuide)
    }

    @Test
    fun `ボタンから案内を頼まれたら、一覧と許可を読み直す`() = runTest {
        collectUiState()

        viewModel.onGuideRequested(GuideRequest.TURN_ON)

        assertEquals(1, repository.refreshCount)
    }

    @Test
    fun `ボタンからの案内は onResume では残り、設定を開いてから戻ると閉じる`() = runTest {
        collectUiState()
        viewModel.onGuideRequested(GuideRequest.TURN_ON)

        viewModel.onResume()
        assertTrue(viewModel.uiState.value.showPermissionGuide)

        viewModel.onGuideSettingsOpened()
        viewModel.onResume()
        assertFalse(viewModel.uiState.value.showPermissionGuide)
    }

    @Test
    fun `暗さの読み込み中でも、ボタンからの案内は出る`() = runTest {
        repository.dimState.value = null
        repository.enabled.value = false
        viewModel = MainViewModel(repository)
        collectUiState()
        assertFalse(viewModel.uiState.value.showPermissionGuide)

        viewModel.onGuideRequested(GuideRequest.TURN_ON)

        assertTrue(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.showPermissionGuide)
        assertFalse(viewModel.uiState.value.permissionGuideForOff)
    }
}
