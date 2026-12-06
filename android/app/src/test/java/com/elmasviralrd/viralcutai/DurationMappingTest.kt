package com.elmasviralrd.viralcutai

import com.elmasviralrd.viralcutai.domain.ClipDurationOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Pruebas del mapeo duración de la UI → valor del backend
 * (lib/viral-score.js: normalizeClipDuration solo acepta
 * "30" | "60" | "90" | "auto"). Si el backend acepta un valor nuevo,
 * estas pruebas y ClipDurationOption deben cambiar juntas.
 */
class DurationMappingTest {

    @Test
    fun `every ui option maps to a valid backend value`() {
        ClipDurationOption.entries.forEach { option ->
            val backend = option.backendValueFor(45)
            assertEquals(
                "La opción ${option.id} debe mapear a un valor válido del servidor",
                true,
                backend in setOf("30", "60", "90", "auto")
            )
        }
    }

    @Test
    fun `automatic maps to auto`() {
        assertEquals("auto", ClipDurationOption.AUTO.backendValueFor(45))
    }

    @Test
    fun `30 seconds maps to 30`() {
        assertEquals("30", ClipDurationOption.SHORT_30.backendValueFor(30))
    }

    @Test
    fun `30 to 60 range maps to auto because the server has no 30-60 range`() {
        assertEquals("auto", ClipDurationOption.RANGE_30_60.backendValueFor(45))
        assertNotNull(ClipDurationOption.RANGE_30_60.mappingNote)
    }

    @Test
    fun `60 to 90 range maps to 90`() {
        assertEquals("90", ClipDurationOption.RANGE_60_90.backendValueFor(75))
    }

    @Test
    fun `up to 3 minutes maps to 90 because the server never generates 3 minute clips`() {
        assertEquals("90", ClipDurationOption.UP_TO_3_MIN.backendValueFor(180))
        assertNotNull(ClipDurationOption.UP_TO_3_MIN.mappingNote)
    }

    @Test
    fun `custom picks the nearest backend value`() {
        assertEquals("30", ClipDurationOption.nearestBackendValue(3))
        assertEquals("30", ClipDurationOption.nearestBackendValue(30))
        assertEquals("30", ClipDurationOption.nearestBackendValue(45))
        assertEquals("60", ClipDurationOption.nearestBackendValue(46))
        assertEquals("60", ClipDurationOption.nearestBackendValue(60))
        assertEquals("60", ClipDurationOption.nearestBackendValue(75))
        assertEquals("90", ClipDurationOption.nearestBackendValue(76))
        assertEquals("90", ClipDurationOption.nearestBackendValue(90))
        assertEquals("90", ClipDurationOption.nearestBackendValue(180))
    }

    @Test
    fun `custom option reports its mapped value`() {
        assertEquals("60", ClipDurationOption.CUSTOM.backendValueFor(60))
        assertEquals("90", ClipDurationOption.CUSTOM.backendValueFor(120))
    }

    @Test
    fun `mapped options explain the mapping in the UI`() {
        // Toda opción que no es directa (su backendValue no es su propio
        // número) debe tener nota visible para no prometer de más.
        assertNotNull(ClipDurationOption.RANGE_30_60.mappingNote)
        assertNotNull(ClipDurationOption.RANGE_60_90.mappingNote)
        assertNotNull(ClipDurationOption.UP_TO_3_MIN.mappingNote)
    }

    @Test
    fun `legacy backend values migrate to a ui option`() {
        assertEquals(ClipDurationOption.SHORT_30, ClipDurationOption.fromLegacyBackend("30"))
        assertEquals(ClipDurationOption.CUSTOM, ClipDurationOption.fromLegacyBackend("60"))
        assertEquals(ClipDurationOption.CUSTOM, ClipDurationOption.fromLegacyBackend("90"))
        assertEquals(ClipDurationOption.AUTO, ClipDurationOption.fromLegacyBackend("auto"))
        assertEquals(ClipDurationOption.AUTO, ClipDurationOption.fromLegacyBackend(null))
        assertEquals(60, ClipDurationOption.legacyCustomSeconds("60"))
        assertEquals(90, ClipDurationOption.legacyCustomSeconds("90"))
    }

    @Test
    fun `fromId falls back to auto`() {
        assertEquals(ClipDurationOption.RANGE_60_90, ClipDurationOption.fromId("range_60_90"))
        assertEquals(ClipDurationOption.AUTO, ClipDurationOption.fromId("desconocida"))
        assertEquals(ClipDurationOption.AUTO, ClipDurationOption.fromId(null))
    }
}
