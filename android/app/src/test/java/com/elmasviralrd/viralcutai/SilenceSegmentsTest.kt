package com.elmasviralrd.viralcutai

import androidx.media3.common.util.UnstableApi
import com.elmasviralrd.viralcutai.media.SilenceDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas puras de "quitar silencios": de los rangos silenciosos se
 * construyen los tramos a conservar. No tocan audio ni MediaCodec: solo
 * la lógica de SilencerDetector.buildKeepSegments.
 */
@UnstableApi
class SilenceSegmentsTest {

    private fun seg(startMs: Long, endMs: Long) = SilenceDetector.Segment(startMs, endMs)

    @Test
    fun `no silence keeps the whole video`() {
        val keep = SilenceDetector.buildKeepSegments(10_000, emptyList())
        assertEquals(listOf(seg(0, 10_000)), keep)
    }

    @Test
    fun `a long silence in the middle splits the video in two`() {
        // Silencio 4000–6000 ms (>= 400 ms) con acolchado de 150 ms por lado:
        // corte real 4150–5850.
        val keep = SilenceDetector.buildKeepSegments(10_000, listOf(seg(4000, 6000)))
        assertEquals(listOf(seg(0, 4150), seg(5850, 10_000)), keep)
    }

    @Test
    fun `short silences are ignored as natural pauses between words`() {
        // Silencio de 200 ms < 400 ms: no se corta nada.
        val keep = SilenceDetector.buildKeepSegments(10_000, listOf(seg(4000, 4200)))
        assertEquals(listOf(seg(0, 10_000)), keep)
    }

    @Test
    fun `silence at the start and end is trimmed`() {
        val keep = SilenceDetector.buildKeepSegments(
            10_000, listOf(seg(0, 1000), seg(9000, 10_000))
        )
        assertEquals(listOf(seg(850, 9150)), keep)
    }

    @Test
    fun `tiny kept fragments at the edges are dropped`() {
        // Silencio 100–2000 ms: queda un fragmento inicial de 0–250 ms
        // (< 300 ms tras el acolchado) que se descarta.
        val keep = SilenceDetector.buildKeepSegments(10_000, listOf(seg(100, 2000)))
        assertEquals(listOf(seg(1850, 10_000)), keep)
    }

    @Test
    fun `everything silent returns no segments`() {
        val keep = SilenceDetector.buildKeepSegments(10_000, listOf(seg(0, 10_000)))
        assertTrue(keep.isEmpty())
    }

    @Test
    fun `zero duration returns no segments`() {
        assertTrue(SilenceDetector.buildKeepSegments(0, emptyList()).isEmpty())
    }

    @Test
    fun `segments are encoded and parsed back by ExportWorker`() {
        val segments = listOf(seg(10_000, 25_000), seg(40_000, 55_000))
        val encoded = com.elmasviralrd.viralcutai.media.ExportWorker.encodeSegments(segments)
        assertEquals("10000-25000;40000-55000", encoded)
        assertEquals(
            segments,
            com.elmasviralrd.viralcutai.media.ExportWorker.parseSegments(encoded)
        )
        assertEquals(null, com.elmasviralrd.viralcutai.media.ExportWorker.parseSegments(""))
        assertEquals(null, com.elmasviralrd.viralcutai.media.ExportWorker.parseSegments(null))
    }
}
