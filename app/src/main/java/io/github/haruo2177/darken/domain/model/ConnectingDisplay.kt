package io.github.haruo2177.darken.domain.model

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformLatest

/** オンで接続前の状態がこの時間（ミリ秒）続いたら「準備中…」を出す。アプリの画面と通知バーのボタン（#5）で共通。 */
const val CONNECTING_DISPLAY_DELAY_MS = 1_000L

/**
 * 「準備中…」を出すか。オン（[enabled]）で接続前（[serviceRunning] が false）の状態が [delayMs] 以上続いたときだけ true にする。
 * オンにしてすぐ接続される通常の場合に、一瞬だけ表示がちらつくのを防ぐ。接続されたら（またはオフになったら）すぐ false にする。
 * 待っている間もほかの表示を止めないよう、最初は出さない状態（false）から始める。
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun connectingDisplay(
    enabled: Flow<Boolean>,
    serviceRunning: Flow<Boolean>,
    delayMs: Long = CONNECTING_DISPLAY_DELAY_MS,
): Flow<Boolean> = combine(enabled, serviceRunning) { isEnabled, running ->
    isEnabled && !running
}.distinctUntilChanged()
    .transformLatest { connecting ->
        if (connecting) delay(delayMs)
        emit(connecting)
    }
    .onStart { emit(false) }
    .distinctUntilChanged()
