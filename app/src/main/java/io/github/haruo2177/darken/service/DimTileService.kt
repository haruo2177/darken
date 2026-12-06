package io.github.haruo2177.darken.service

import android.app.PendingIntent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dagger.hilt.android.AndroidEntryPoint
import io.github.haruo2177.darken.GuideRequest
import io.github.haruo2177.darken.MainActivity
import io.github.haruo2177.darken.R
import io.github.haruo2177.darken.domain.repository.DimRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 通知バーのボタン（クイック設定タイル、#5）。押すたびにオン/オフを切り替え、表示でいまの状態を示す。
 * リポジトリの turnOn / turnOff / refresh を呼ぶだけで、Secure 設定や disableSelf() には直接触れない。
 * 許可がなくて切り替えられなかったときは、アプリの画面を開いて案内を出させる（案内はオン/オフを変えない）。
 * コールバックはすべてメインスレッドで呼ばれる。
 */
@AndroidEntryPoint
class DimTileService : TileService() {

    @Inject
    lateinit var dimRepository: DimRepository

    /** 通知バーにボタンが見えている間だけの購読。 */
    private var listeningScope: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        listeningScope?.cancel()
        // 設定画面やアプリの画面での変化を取りこぼしていても、見えた時点で正しい表示にする
        dimRepository.refresh()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        listeningScope = scope
        scope.launch {
            dimTileStates(dimRepository.enabled, dimRepository.serviceRunning).collect(::render)
        }
    }

    override fun onStopListening() {
        listeningScope?.cancel()
        listeningScope = null
        super.onStopListening()
    }

    override fun onDestroy() {
        listeningScope?.cancel()
        listeningScope = null
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        // 向きは、保持している値ではなく読み直した一覧で決める
        dimRepository.refresh()
        val turningOn = !dimRepository.enabled.value
        val result = if (turningOn) dimRepository.turnOn() else dimRepository.turnOff()
        guideAfterTileClick(turningOn, result)?.let(::openGuide)
    }

    /**
     * 表示を変える。リポジトリの値の更新（ロックの中）から同期的に呼ばれうるので、ここからリポジトリを呼ばない。
     */
    private fun render(state: DimTileState) {
        val tile = qsTile ?: return
        tile.state = if (state.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = if (state.connecting) getString(R.string.dim_connecting) else null
        tile.updateTile()
    }

    /** アプリの画面を開いて案内を出させ、通知バーを閉じる。ロック中は、ロックを解除してから開く。 */
    private fun openGuide(request: GuideRequest) {
        // 案内の向きごとに別の PendingIntent にする（extra だけが違う Intent は同じものとみなされるため）
        val pendingIntent = PendingIntent.getActivity(
            this,
            request.ordinal,
            MainActivity.createGuideIntent(this, request),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val start = Runnable { startActivityAndCollapse(pendingIntent) }
        if (isLocked) unlockAndRun(start) else start.run()
    }
}
