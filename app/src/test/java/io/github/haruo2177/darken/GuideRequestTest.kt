package io.github.haruo2177.darken

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuideRequestTest {

    @Test
    fun `extra の値から案内の向きを読む`() {
        assertEquals(GuideRequest.TURN_ON, GuideRequest.fromExtra("TURN_ON"))
        assertEquals(GuideRequest.TURN_OFF, GuideRequest.fromExtra("TURN_OFF"))
    }

    @Test
    fun `extra がない・空・知らない値なら案内を出さない`() {
        assertNull(GuideRequest.fromExtra(null))
        assertNull(GuideRequest.fromExtra(""))
        assertNull(GuideRequest.fromExtra("turn_on"))
        assertNull(GuideRequest.fromExtra("ENABLE"))
    }
}
