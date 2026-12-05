package io.github.haruo2177.darken.data.system

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first

/** テスト用。有効一覧の文字列と準備の許可をメモリ上に持ち、書き込みを記録する。 */
class FakeAccessibilitySettings(
    var enabledServices: String? = null,
    var canWrite: Boolean = false,
    override val darkenServiceId: String = DARKEN,
) : AccessibilitySettings {

    /** 書き込んだ値の記録（古い順）。 */
    val writes = mutableListOf<String>()

    /** true なら、許可があっても書き込みで SecurityException が出たことにする。 */
    var failWrite = false

    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    override val enabledServicesChanges = changes

    override fun readEnabledServices(): String? = enabledServices

    override fun writeEnabledServices(value: String): Boolean {
        if (!canWrite || failWrite) return false
        writes += value
        enabledServices = value
        return true
    }

    override fun canWriteSecureSettings(): Boolean = canWrite

    /** 外（設定画面や disableSelf()）から一覧が書き換わったことにする。合図はリポジトリが購読してから出す。 */
    suspend fun changeExternally(value: String?) {
        enabledServices = value
        changes.subscriptionCount.first { it > 0 }
        changes.emit(Unit)
    }

    companion object {
        const val DARKEN = "io.github.haruo2177.darken/io.github.haruo2177.darken.service.DimAccessibilityService"
        const val OTHER = "com.mlhg.screenfilter/com.mlhg.services.OverlayAccessibilityService"
    }
}
