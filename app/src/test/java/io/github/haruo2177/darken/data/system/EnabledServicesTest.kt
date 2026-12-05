package io.github.haruo2177.darken.data.system

import io.github.haruo2177.darken.data.system.FakeAccessibilitySettings.Companion.DARKEN
import io.github.haruo2177.darken.data.system.FakeAccessibilitySettings.Companion.OTHER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnabledServicesTest {

    private val darkenShort = "io.github.haruo2177.darken/.service.DimAccessibilityService"

    @Test
    fun `空・null・文字列の null に足すと Darken だけになる`() {
        assertEquals(DARKEN, EnabledServices.add(null, DARKEN))
        assertEquals(DARKEN, EnabledServices.add("", DARKEN))
        assertEquals(DARKEN, EnabledServices.add("null", DARKEN))
    }

    @Test
    fun `ほかのアプリがいるときは並びを保って末尾に足す`() {
        assertEquals("$OTHER:$DARKEN", EnabledServices.add(OTHER, DARKEN))
        assertEquals("$OTHER:b/.B:$DARKEN", EnabledServices.add("$OTHER:b/.B", DARKEN))
    }

    @Test
    fun `すでにいれば二重には足さない`() {
        assertEquals("$OTHER:$DARKEN", EnabledServices.add("$OTHER:$DARKEN", DARKEN))
        assertEquals("$darkenShort:$OTHER", EnabledServices.add("$darkenShort:$OTHER", DARKEN))
    }

    @Test
    fun `除くときは Darken だけを除き、ほかのアプリは残す`() {
        assertEquals(OTHER, EnabledServices.remove("$OTHER:$DARKEN", DARKEN))
        assertEquals(OTHER, EnabledServices.remove("$DARKEN:$OTHER", DARKEN))
        assertEquals(OTHER, EnabledServices.remove("$darkenShort:$OTHER", DARKEN))
    }

    @Test
    fun `Darken だけなら除くと空文字になる`() {
        assertEquals("", EnabledServices.remove(DARKEN, DARKEN))
    }

    @Test
    fun `いないときに除いても変わらない`() {
        assertEquals(OTHER, EnabledServices.remove(OTHER, DARKEN))
        assertEquals("", EnabledServices.remove(null, DARKEN))
    }

    @Test
    fun `いるかどうかは空の項目を無視し、短い形も含めて判定する`() {
        assertTrue(EnabledServices.contains("$OTHER::$DARKEN:", DARKEN))
        assertTrue(EnabledServices.contains(darkenShort, DARKEN))
        assertFalse(EnabledServices.contains(OTHER, DARKEN))
        assertFalse(EnabledServices.contains(null, DARKEN))
        assertFalse(EnabledServices.contains("null", DARKEN))
        assertFalse(EnabledServices.contains("", DARKEN))
    }
}
