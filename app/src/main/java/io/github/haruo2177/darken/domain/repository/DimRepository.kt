package io.github.haruo2177.darken.domain.repository

import io.github.haruo2177.darken.domain.model.DimState
import io.github.haruo2177.darken.domain.model.ToggleResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface DimRepository {

    /**
     * オン/オフ（ユーザー補助の有効一覧に Darken がいるか）と暗さ。保存した暗さの読み込みが終わるまでは null。
     * オン/オフだけを見たいとき（通知バーのボタン）は [enabled] を使う。
     */
    val dimState: StateFlow<DimState?>

    /**
     * オン/オフ（ユーザー補助の有効一覧に Darken がいるか）。暗さの読み込みを待たず、作った時点から正しい。
     * 読み込み後は [dimState] の enabled と常に一致する。
     */
    val enabled: StateFlow<Boolean>

    /** ユーザー補助サービスが接続済み（暗くできる状態）か。 */
    val serviceRunning: StateFlow<Boolean>

    /** 設定画面を開かずにオンにする準備の許可（WRITE_SECURE_SETTINGS）があるか。 */
    val canTurnOnAutomatically: StateFlow<Boolean>

    /**
     * オフ要求の出来事。サービスが購読し、膜を消して disableSelf() を呼ぶ。
     * - 出すのはサービスが接続中（[serviceRunning] が true）のときだけ。
     * - サービスは購読を始めてから setServiceRunning(true) を呼ぶ（取りこぼし防止。呼び出しはすべてメインスレッド）。
     * - disableSelf() を 2 回呼んでも害はない。
     */
    val disableRequests: Flow<Unit>

    /** オンにする（有効一覧に Darken を書き足す）。準備の許可がなく、書けないときは [ToggleResult.NEEDS_PERMISSION]。 */
    fun turnOn(): ToggleResult

    /** オフにする（接続中ならサービスに disableSelf() させる）。接続しておらず、許可もないときは [ToggleResult.NEEDS_PERMISSION]。 */
    fun turnOff(): ToggleResult

    /** 暗さを変える。範囲外の値は上下限に収め、5% 刻みに丸める。オン/オフは変えない。読み込み前の呼び出しは無視する。 */
    fun setLevel(level: Float)

    /** サービスが接続・切断を通知する。 */
    fun setServiceRunning(running: Boolean)

    /** 準備の許可と有効一覧を読み直す（画面に戻ったときに呼ぶ）。 */
    fun refresh()
}
