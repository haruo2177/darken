package io.github.haruo2177.darken.data.repository

import io.github.haruo2177.darken.domain.model.DimState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InMemoryDimRepositoryTest {

    private val repository = InMemoryDimRepository()

    @Test
    fun `初期状態はオフで、暗さは固定値、サービスは未稼働`() {
        assertFalse(repository.dimState.value.enabled)
        assertEquals(DimState.DEFAULT_LEVEL, repository.dimState.value.level)
        assertFalse(repository.serviceRunning.value)
    }

    @Test
    fun `サービスが未稼働ならオンにできない`() {
        repository.setEnabled(true)

        assertFalse(repository.dimState.value.enabled)
    }

    @Test
    fun `サービスが稼働中ならオンとオフを切り替えられる`() {
        repository.setServiceRunning(true)

        repository.setEnabled(true)
        assertTrue(repository.dimState.value.enabled)

        repository.setEnabled(false)
        assertFalse(repository.dimState.value.enabled)
    }

    @Test
    fun `サービスが稼働しただけではオンにならない`() {
        repository.setServiceRunning(true)

        assertTrue(repository.serviceRunning.value)
        assertFalse(repository.dimState.value.enabled)
    }

    @Test
    fun `オン中にサービスが止まるとオフになる`() {
        repository.setServiceRunning(true)
        repository.setEnabled(true)

        repository.setServiceRunning(false)

        assertFalse(repository.serviceRunning.value)
        assertFalse(repository.dimState.value.enabled)
    }

    @Test
    fun `サービスが止まったあと再び稼働してもオフのまま`() {
        repository.setServiceRunning(true)
        repository.setEnabled(true)
        repository.setServiceRunning(false)

        repository.setServiceRunning(true)

        assertTrue(repository.serviceRunning.value)
        assertFalse(repository.dimState.value.enabled)
    }

    @Test
    fun `オンとオフを切り替えても暗さは変わらない`() {
        repository.setServiceRunning(true)

        repository.setEnabled(true)
        assertEquals(DimState.DEFAULT_LEVEL, repository.dimState.value.level)

        repository.setEnabled(false)
        assertEquals(DimState.DEFAULT_LEVEL, repository.dimState.value.level)
    }
}
