package io.github.haruo2177.darken.service

import io.github.haruo2177.darken.GuideRequest
import io.github.haruo2177.darken.domain.model.CONNECTING_DISPLAY_DELAY_MS
import io.github.haruo2177.darken.domain.model.ToggleResult
import io.github.haruo2177.darken.domain.model.connectingDisplay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** 通知バーのボタン（クイック設定タイル）の表示。 */
data class DimTileState(
    /** オン表示にするか（ユーザー補助の有効一覧に Darken がいる）。接続前でもオンと表示する。 */
    val active: Boolean,
    /** オンだが、サービスがまだ接続されていない。「準備中…」と添える。 */
    val connecting: Boolean,
)

/**
 * ボタンの表示を、オン/オフ（[enabled]）とサービスの接続（[serviceRunning]）から決める。
 * 暗さの読み込みを待たないので、プロセスの起動直後でもすぐに表示が決まる。
 * 「準備中…」はアプリの画面と同じく、オンで接続前の状態が [connectingDelayMs] 以上続いたときだけ出す（[connectingDisplay]）。
 */
fun dimTileStates(
    enabled: Flow<Boolean>,
    serviceRunning: Flow<Boolean>,
    connectingDelayMs: Long = CONNECTING_DISPLAY_DELAY_MS,
): Flow<DimTileState> = combine(
    enabled,
    connectingDisplay(enabled, serviceRunning, connectingDelayMs),
) { isEnabled, connecting ->
    DimTileState(active = isEnabled, connecting = isEnabled && connecting)
}.distinctUntilChanged()

/** ボタンで切り替えたあと、アプリの画面に出させる案内。許可がなくて切り替えられなかったときだけで、向きは押したときの向き。 */
fun guideAfterTileClick(turningOn: Boolean, result: ToggleResult): GuideRequest? = when (result) {
    ToggleResult.DONE -> null
    ToggleResult.NEEDS_PERMISSION -> if (turningOn) GuideRequest.TURN_ON else GuideRequest.TURN_OFF
}
