package io.github.haruo2177.darken.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import dagger.hilt.android.AndroidEntryPoint
import io.github.haruo2177.darken.domain.repository.DimRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 画面全体に暗い膜を重ねるためのユーザー補助サービス。
 * リポジトリの状態を購読して膜を出し入れするだけで、画面の内容は読み取らず、イベントも受け取らない。
 * オフ要求を受けたときは、膜を消して disableSelf() で自分をオフにする。
 */
@AndroidEntryPoint
class DimAccessibilityService : AccessibilityService() {

    @Inject
    lateinit var dimRepository: DimRepository

    private var scope: CoroutineScope? = null
    private var overlay: DimOverlay? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        // 再接続で購読や膜が二重にならないよう、先に片付けてから作り直す
        release()
        val newOverlay = DimOverlay(this)
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        overlay = newOverlay
        scope = newScope
        newScope.launch {
            dimRepository.dimState.collect { state ->
                // 読み込み前（null）は膜を出さない
                if (state?.enabled == true) newOverlay.show(state.level) else newOverlay.hide()
            }
        }
        newScope.launch {
            // オフ要求：膜を消してから、有効一覧から自分を外す（ほかのアプリのサービスは残る）
            dimRepository.disableRequests.collect {
                newOverlay.hide()
                disableSelf()
            }
        }
        // 出来事を取りこぼさないよう、購読を始めてから接続済みを伝える
        dimRepository.setServiceRunning(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        release()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    /** 購読を止めて膜を消し、未稼働をリポジトリへ伝える。接続前でも、何度呼んでもよい。 */
    private fun release() {
        scope?.cancel()
        scope = null
        overlay?.hide()
        overlay = null
        if (::dimRepository.isInitialized) {
            dimRepository.setServiceRunning(false)
        }
    }
}
