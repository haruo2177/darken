package io.github.haruo2177.darken.ui.main

import io.github.haruo2177.darken.data.repository.InMemoryDimRepository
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

    private val repository = InMemoryDimRepository()
    private lateinit var viewModel: MainViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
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
    fun `オン中にサービスが止まるとオフになり、再接続してもオフのまま`() = runTest {
        collectUiState()
        repository.setServiceRunning(true)
        viewModel.onToggle(true)

        repository.setServiceRunning(false)

        assertFalse(viewModel.uiState.value.dimEnabled)
        assertFalse(viewModel.uiState.value.serviceRunning)

        repository.setServiceRunning(true)
        viewModel.onResume()

        assertFalse(viewModel.uiState.value.dimEnabled)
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
}
