package io.github.haruo2177.darken.ui.main

import io.github.haruo2177.darken.domain.model.DimState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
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
    fun `稼働中にオンにすると暗くなり、案内は出ない`() = runTest {
        collectUiState()
        repository.setServiceRunning(true)

        viewModel.onToggle(true)

        assertTrue(viewModel.uiState.value.dimEnabled)
        assertTrue(viewModel.uiState.value.serviceRunning)
        assertFalse(viewModel.uiState.value.showPermissionGuide)
    }

    @Test
    fun `未稼働でオンにすると案内が出て、暗くならない`() = runTest {
        collectUiState()

        viewModel.onToggle(true)

        assertTrue(viewModel.uiState.value.showPermissionGuide)
        assertFalse(viewModel.uiState.value.dimEnabled)
        // 望むオンも保存しない
        assertFalse(repository.dimState.value!!.enabled)
    }

    @Test
    fun `案内から設定を開き、許可して戻ると自動で暗くなる`() = runTest {
        collectUiState()
        viewModel.onToggle(true)
        viewModel.onGuideSettingsOpened()

        repository.setServiceRunning(true)
        viewModel.onResume()

        assertTrue(viewModel.uiState.value.dimEnabled)
        assertFalse(viewModel.uiState.value.showPermissionGuide)
    }

    @Test
    fun `案内から設定を開いて許可しても、画面に戻るまでは暗くならない`() = runTest {
        collectUiState()
        viewModel.onToggle(true)
        viewModel.onGuideSettingsOpened()

        repository.setServiceRunning(true)

        assertFalse(viewModel.uiState.value.dimEnabled)
        assertTrue(viewModel.uiState.value.serviceRunning)
    }

    @Test
    fun `案内を表示しているだけなら、onResume しても案内は残り暗くならない`() = runTest {
        collectUiState()
        viewModel.onToggle(true)

        viewModel.onResume()

        assertTrue(viewModel.uiState.value.showPermissionGuide)
        assertFalse(viewModel.uiState.value.dimEnabled)
    }

    @Test
    fun `案内を表示しているだけなら、許可済みになって onResume しても暗くならない`() = runTest {
        collectUiState()
        viewModel.onToggle(true)

        repository.setServiceRunning(true)
        viewModel.onResume()

        assertTrue(viewModel.uiState.value.showPermissionGuide)
        assertFalse(viewModel.uiState.value.dimEnabled)
    }

    @Test
    fun `設定を開いて許可せずに戻ると案内が閉じ、あとで許可されても暗くならない`() = runTest {
        collectUiState()
        viewModel.onToggle(true)
        viewModel.onGuideSettingsOpened()

        viewModel.onResume()

        assertFalse(viewModel.uiState.value.showPermissionGuide)
        assertFalse(viewModel.uiState.value.dimEnabled)

        repository.setServiceRunning(true)
        viewModel.onResume()

        assertFalse(viewModel.uiState.value.dimEnabled)
    }

    @Test
    fun `案内をキャンセルすると、あとで許可されても暗くならない`() = runTest {
        collectUiState()
        viewModel.onToggle(true)

        viewModel.onGuideDismissed()
        assertFalse(viewModel.uiState.value.showPermissionGuide)

        repository.setServiceRunning(true)
        viewModel.onResume()

        assertFalse(viewModel.uiState.value.dimEnabled)
    }

    @Test
    fun `案内を出していないときの設定を開いた通知は無視する`() = runTest {
        collectUiState()

        viewModel.onGuideSettingsOpened()
        repository.setServiceRunning(true)
        viewModel.onResume()

        assertFalse(viewModel.uiState.value.dimEnabled)
        assertFalse(viewModel.uiState.value.showPermissionGuide)
    }

    @Test
    fun `オン中にサービスが止まるとオフ表示になり、再び稼働するとオンに戻る`() = runTest {
        collectUiState()
        repository.setServiceRunning(true)
        viewModel.onToggle(true)

        repository.setServiceRunning(false)

        assertFalse(viewModel.uiState.value.dimEnabled)
        assertFalse(viewModel.uiState.value.serviceRunning)
        assertTrue(repository.dimState.value!!.enabled)

        repository.setServiceRunning(true)

        assertTrue(viewModel.uiState.value.dimEnabled)
        assertTrue(viewModel.uiState.value.serviceRunning)
    }

    @Test
    fun `オンのあとオフにすると元に戻る`() = runTest {
        collectUiState()
        repository.setServiceRunning(true)
        viewModel.onToggle(true)

        viewModel.onToggle(false)

        assertFalse(viewModel.uiState.value.dimEnabled)
    }

    @Test
    fun `案内を出していないときの onResume は何も変えない`() = runTest {
        collectUiState()
        repository.setServiceRunning(true)
        val before = viewModel.uiState.value

        viewModel.onResume()

        assertEquals(before, viewModel.uiState.value)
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
        repository.finishLoading(DimState(enabled = true, level = 0.3f))

        viewModel = MainViewModel(repository)

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.dimEnabled)
        assertEquals(0.7f, viewModel.uiState.value.brightness)
        assertEquals(70, viewModel.uiState.value.brightnessPercent)
    }

    @Test
    fun `保存した状態がオンでも、サービスが未稼働ならオフ表示`() = runTest {
        repository.finishLoading(DimState(enabled = true))
        collectUiState()

        assertFalse(viewModel.uiState.value.dimEnabled)
        assertFalse(viewModel.uiState.value.serviceRunning)
    }

    @Test
    fun `明るさを変えると暗さに変えて保存し、表示に反映される`() = runTest {
        collectUiState()
        repository.setServiceRunning(true)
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
        repository.setServiceRunning(true)

        viewModel.onBrightnessChange(0.8f)

        assertEquals(0.2f, repository.dimState.value!!.level)
        assertEquals(80, viewModel.uiState.value.brightnessPercent)
        assertFalse(viewModel.uiState.value.dimEnabled)
        assertFalse(repository.dimState.value!!.enabled)
    }
}
