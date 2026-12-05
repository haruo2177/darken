package io.github.haruo2177.darken.ui.main

import io.github.haruo2177.darken.domain.model.DimState
import kotlin.math.roundToInt

data class MainUiState(
    /** 保存した値の読み込み中。終わるまでスイッチとスライダーを出さない。 */
    val isLoading: Boolean = true,
    /** オンか（ユーザー補助の有効一覧に Darken がいる）。接続前でもオンと表示する。 */
    val dimEnabled: Boolean = false,
    /** オンだが、サービスがまだ接続されていない（暗くなる前）。「準備中…」と添える。 */
    val connecting: Boolean = false,
    /**
     * 画面に出す明るさ（= 1 − 暗さ）。スライダーの値で、左ほど暗い（端末の明るさバーと同じ向き）。
     * 保存するのは暗さ（[DimState.level]）のままで、変換は [brightnessFromLevel] / [levelFromBrightness] だけで行う。
     */
    val brightness: Float = brightnessFromLevel(DimState.DEFAULT_LEVEL),
    /** 設定画面を開かずにオンにする準備の許可があるか。 */
    val canTurnOnAutomatically: Boolean = false,
    val showPermissionGuide: Boolean = false,
    /** 案内がオフ用か（false ならオン用）。 */
    val permissionGuideForOff: Boolean = false,
) {
    /** 明るさの表示用の百分率。 */
    val brightnessPercent: Int get() = (brightness * 100).roundToInt()

    companion object {
        /** 明るさの下限（暗さの上限に対応する。スライダーの左端）。 */
        val MIN_BRIGHTNESS: Float = brightnessFromLevel(DimState.MAX_LEVEL)

        /** 明るさの上限（暗さの下限に対応する。スライダーの右端）。 */
        val MAX_BRIGHTNESS: Float = brightnessFromLevel(DimState.MIN_LEVEL)

        /**
         * スライダーの、両端の間で止まる位置の数。両端の間を暗さの刻み（[DimState.LEVEL_STEP]）で割った区間数 − 1
         * （明るさ 10%〜90% は 16 区間なので 15）。
         */
        val BRIGHTNESS_SLIDER_STEPS: Int =
            ((DimState.MAX_LEVEL - DimState.MIN_LEVEL) * DimState.LEVEL_STEPS_PER_UNIT).roundToInt() - 1

        /** 暗さを明るさに変える。浮動小数の誤差で表示がずれないよう、暗さの刻み（段の数）で計算する。 */
        fun brightnessFromLevel(level: Float): Float {
            val levelSteps = (level * DimState.LEVEL_STEPS_PER_UNIT).roundToInt()
            return (DimState.LEVEL_STEPS_PER_UNIT - levelSteps) / DimState.LEVEL_STEPS_PER_UNIT.toFloat()
        }

        /** 明るさを暗さに変える。範囲への収めと刻みへの丸めは保存時に [DimState.coerceLevel] が行う。 */
        fun levelFromBrightness(brightness: Float): Float = 1f - brightness
    }
}
