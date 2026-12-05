package io.github.haruo2177.darken.domain.model

import kotlin.math.roundToInt

/**
 * 画面を暗くする機能の状態。
 * [enabled] はユーザー補助の有効一覧に Darken がいるか（＝ユーザーから見たオン/オフ。保存はしない）。
 * PayPay などが見ているのもこの一覧なので、表示とずれない。実際に暗くなるのは、これがオンでサービスが接続中のときだけ。
 */
data class DimState(
    val enabled: Boolean = false,
    val level: Float = DEFAULT_LEVEL,
) {
    companion object {
        /** 暗さ（黒い膜の不透明度）の下限。0f = 膜なし、1f = 真っ黒。 */
        const val MIN_LEVEL = 0.1f

        /** 暗さの上限。9 割でも画面の文字が読め、操作できることを実機で確認した（#3）。 */
        const val MAX_LEVEL = 0.9f

        /** 暗さの既定値。実機で確認して決めた（#3）。 */
        const val DEFAULT_LEVEL = 0.5f

        /** 0〜1 を何段に分けるか。暗さはこの段ごと（5% 刻み）に動く。上下限と既定値はこの段の上にある。 */
        const val LEVEL_STEPS_PER_UNIT = 20

        /** 暗さの刻み幅（5%）。 */
        const val LEVEL_STEP = 1f / LEVEL_STEPS_PER_UNIT

        /**
         * 暗さを [MIN_LEVEL]〜[MAX_LEVEL] に収め、[LEVEL_STEP] 刻みに丸める。NaN は既定値にする。
         * 浮動小数の誤差が出ないよう、段の数（整数）に丸めてから割り戻す。
         */
        fun coerceLevel(level: Float): Float {
            if (level.isNaN()) return DEFAULT_LEVEL
            val coerced = level.coerceIn(MIN_LEVEL, MAX_LEVEL)
            return (coerced * LEVEL_STEPS_PER_UNIT).roundToInt() / LEVEL_STEPS_PER_UNIT.toFloat()
        }
    }
}
