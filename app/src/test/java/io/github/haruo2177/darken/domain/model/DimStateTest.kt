package io.github.haruo2177.darken.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class DimStateTest {

    @Test
    fun `範囲内の暗さはそのまま`() {
        assertEquals(0.3f, DimState.coerceLevel(0.3f))
        assertEquals(DimState.MIN_LEVEL, DimState.coerceLevel(DimState.MIN_LEVEL))
        assertEquals(DimState.MAX_LEVEL, DimState.coerceLevel(DimState.MAX_LEVEL))
    }

    @Test
    fun `下限未満は下限にする`() {
        assertEquals(DimState.MIN_LEVEL, DimState.coerceLevel(0.05f))
        assertEquals(DimState.MIN_LEVEL, DimState.coerceLevel(-1f))
    }

    @Test
    fun `上限超えは上限にする`() {
        assertEquals(DimState.MAX_LEVEL, DimState.coerceLevel(0.95f))
        assertEquals(DimState.MAX_LEVEL, DimState.coerceLevel(Float.POSITIVE_INFINITY))
    }

    @Test
    fun `NaN は既定値にする`() {
        assertEquals(DimState.DEFAULT_LEVEL, DimState.coerceLevel(Float.NaN))
    }

    @Test
    fun `5% 刻みの最も近い値に丸める`() {
        assertEquals(0.75f, DimState.coerceLevel(0.73f))
        assertEquals(0.7f, DimState.coerceLevel(0.72f))
        assertEquals(0.35f, DimState.coerceLevel(0.3504f))
    }

    @Test
    fun `0_725 の前後で丸めの向きが変わる`() {
        assertEquals(0.7f, DimState.coerceLevel(0.7249f))
        assertEquals(0.75f, DimState.coerceLevel(0.7251f))
        // 中間の 0.725 は大きい方に丸める
        assertEquals(0.75f, DimState.coerceLevel(0.725f))
    }

    @Test
    fun `刻み幅は 5% で、上下限と既定値は刻みの上にある`() {
        assertEquals(0.05f, DimState.LEVEL_STEP)
        assertEquals(DimState.MIN_LEVEL, DimState.coerceLevel(DimState.MIN_LEVEL))
        assertEquals(DimState.MAX_LEVEL, DimState.coerceLevel(DimState.MAX_LEVEL))
        assertEquals(DimState.DEFAULT_LEVEL, DimState.coerceLevel(DimState.DEFAULT_LEVEL))
    }

    @Test
    fun `上下限の内側すぐは上下限に丸まり、範囲を出ない`() {
        assertEquals(DimState.MIN_LEVEL, DimState.coerceLevel(0.12f))
        assertEquals(DimState.MAX_LEVEL, DimState.coerceLevel(0.88f))
    }

    @Test
    fun `10〜90% のすべての 5% 刻みはそのまま`() {
        for (percent in 10..90 step 5) {
            assertEquals(percent / 100f, DimState.coerceLevel(percent / 100f))
        }
    }
}
