package io.github.haruo2177.darken.domain.repository

import io.github.haruo2177.darken.domain.model.DimState
import kotlinx.coroutines.flow.StateFlow

interface DimRepository {

    /** 暗さのオン/オフと強さ。 */
    val dimState: StateFlow<DimState>

    /** ユーザー補助サービスが接続済み（暗くできる状態）か。暗さのオン/オフとは別に持つ。 */
    val serviceRunning: StateFlow<Boolean>

    /** オン/オフを切り替える。サービスが未稼働のときの true は無視する。 */
    fun setEnabled(enabled: Boolean)

    /** サービスが接続・切断を通知する。false にするとオンも解除する。 */
    fun setServiceRunning(running: Boolean)
}
