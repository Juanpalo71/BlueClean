package com.example

import com.example.data.CacheRepository
import org.junit.Assert.assertEquals
import org.junit.Test

class CacheRepositoryUnitTest {

    @Test
    fun formatBytes_formatsUnitsAccurately() {
        assertEquals("0 B", CacheRepository.formatBytes(0L))
        assertEquals("512 B", CacheRepository.formatBytes(512L))
        assertEquals("2 KB", CacheRepository.formatBytes(2048L))
        assertEquals("1.5 MB", CacheRepository.formatBytes((1.5 * 1024 * 1024).toLong()))
        assertEquals("2.00 GB", CacheRepository.formatBytes(2L * 1024L * 1024L * 1024L))
    }

    @Test
    fun calculateFreedSpace_computesNonNegativeDelta() {
        val freed = CacheRepository.calculateFreedSpace(
            freeBeforeBytes = 1_000_000_000L,
            freeAfterBytes = 1_300_000_000L,
        )
        assertEquals(300_000_000L, freed)

        val clamped = CacheRepository.calculateFreedSpace(
            freeBeforeBytes = 1_300_000_000L,
            freeAfterBytes = 1_200_000_000L,
        )
        assertEquals(0L, clamped)
    }
}
