package io.github.haruo2177.darken.domain.repository

import io.github.haruo2177.darken.domain.model.DimState
import kotlinx.coroutines.flow.StateFlow

interface DimRepository {

    /** ユーザーが望むオン/オフと暗さ。保存した値の読み込みが終わるまでは null。 */
    val dimState: StateFlow<DimState?>

    /** ユーザー補助サービスが接続済み（暗くできる状態）か。暗さのオン/オフとは別に持つ。 */
    val serviceRunning: StateFlow<Boolean>

    /** オン/オフを切り替える。サービスが未稼働のときの true と、読み込み前の呼び出しは無視する。 */
    fun setEnabled(enabled: Boolean)

    /** 暗さを変える。範囲外の値は上下限に収め、5% 刻みに丸める。オン/オフは変えない。読み込み前の呼び出しは無視する。 */
    fun setLevel(level: Float)

    /** サービスが接続・切断を通知する。望むオン/オフは変えない。 */
    fun setServiceRunning(running: Boolean)
}
