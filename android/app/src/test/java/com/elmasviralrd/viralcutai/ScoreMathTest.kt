package com.elmasviralrd.viralcutai

import com.elmasviralrd.viralcutai.domain.ScoreMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas de la fórmula canónica de ViralCut AI (lib/viral-score.js):
 * gancho 25 + retención 25 + emocional 20 + sorpresa 15 + interacción 10
 * + claridad 5 = 100. Si el servidor cambia la fórmula, estas pruebas deben
 * cambiar con él: la app nunca usa otra ponderación.
 */
class ScoreMathTest {

    @Test
    fun `weights sum to 100`() {
        val total = ScoreMath.MAX_HOOK + ScoreMath.MAX_RETENTION + ScoreMath.MAX_EMOTION +
            ScoreMath.MAX_SURPRISE + ScoreMath.MAX_INTERACTION + ScoreMath.MAX_CLARITY
        assertEquals(100, total)
    }

    @Test
    fun `canonical weights are 25 25 20 15 10 5`() {
        assertEquals(25, ScoreMath.MAX_HOOK)
        assertEquals(25, ScoreMath.MAX_RETENTION)
        assertEquals(20, ScoreMath.MAX_EMOTION)
        assertEquals(15, ScoreMath.MAX_SURPRISE)
        assertEquals(10, ScoreMath.MAX_INTERACTION)
        assertEquals(5, ScoreMath.MAX_CLARITY)
    }

    @Test
    fun `score is the sum of the clamped breakdown`() {
        val breakdown = ScoreMath.Breakdown(20, 18, 15, 10, 7, 4)
        assertEquals(74, ScoreMath.computeScore(breakdown))
    }

    @Test
    fun `components are clamped to their weights`() {
        val breakdown = ScoreMath.Breakdown(99, 99, 99, 99, 99, 99)
        assertEquals(100, ScoreMath.computeScore(breakdown))
        val negative = ScoreMath.Breakdown(-5, -1, 0, 0, 0, 0)
        assertEquals(0, ScoreMath.computeScore(negative))
    }

    @Test
    fun `classification boundaries match the server scale`() {
        assertEquals(ScoreMath.Level.EXCEPTIONAL, ScoreMath.classify(96))
        assertEquals(ScoreMath.Level.EXCEPTIONAL, ScoreMath.classify(90))
        assertEquals(ScoreMath.Level.HIGH, ScoreMath.classify(89))
        assertEquals(ScoreMath.Level.HIGH, ScoreMath.classify(80))
        assertEquals(ScoreMath.Level.GOOD, ScoreMath.classify(79))
        assertEquals(ScoreMath.Level.GOOD, ScoreMath.classify(70))
        assertEquals(ScoreMath.Level.MODERATE, ScoreMath.classify(69))
        assertEquals(ScoreMath.Level.MODERATE, ScoreMath.classify(60))
        assertEquals(ScoreMath.Level.LOW, ScoreMath.classify(59))
        assertEquals(ScoreMath.Level.LOW, ScoreMath.classify(0))
    }

    @Test
    fun `clip duration normalization only accepts server values`() {
        assertEquals("30", ScoreMath.normalizeClipDuration("30"))
        assertEquals("60", ScoreMath.normalizeClipDuration("60"))
        assertEquals("90", ScoreMath.normalizeClipDuration("90"))
        assertEquals("auto", ScoreMath.normalizeClipDuration("auto"))
        assertEquals("auto", ScoreMath.normalizeClipDuration("45"))
        assertEquals("auto", ScoreMath.normalizeClipDuration(null))
        assertEquals("auto", ScoreMath.normalizeClipDuration(""))
    }

    @Test
    fun `valid clip range is 3 to 120 seconds`() {
        assertTrue(ScoreMath.isValidClipRange(10.0, 40.0))
        assertTrue(ScoreMath.isValidClipRange(0.0, 3.0))
        assertTrue(ScoreMath.isValidClipRange(0.0, 120.0))
        assertFalse(ScoreMath.isValidClipRange(10.0, 12.0)) // 2 s: demasiado corto
        assertFalse(ScoreMath.isValidClipRange(0.0, 121.0)) // demasiado largo
        assertFalse(ScoreMath.isValidClipRange(40.0, 10.0)) // fin antes que inicio
        assertFalse(ScoreMath.isValidClipRange(-1.0, 30.0))
    }

    @Test
    fun `duration formatting is mm ss`() {
        assertEquals("00:48", ScoreMath.formatDuration(48.0))
        assertEquals("01:12", ScoreMath.formatDuration(72.0))
        assertEquals("00:00", ScoreMath.formatDuration(0.0))
    }
}
