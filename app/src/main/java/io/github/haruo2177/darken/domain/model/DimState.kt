package io.github.haruo2177.darken.domain.model

/** 画面を暗くする機能の状態。 */
data class DimState(
    val enabled: Boolean = false,
    val level: Float = DEFAULT_LEVEL,
) {
    companion object {
        /** 暗さ（黒い膜の不透明度）の固定値。0f = 膜なし、1f = 真っ黒。実機で確認して決めた（#3）。調整は #4。 */
        const val DEFAULT_LEVEL = 0.5f
    }
}
