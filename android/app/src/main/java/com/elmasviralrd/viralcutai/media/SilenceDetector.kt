package com.elmasviralrd.viralcutai.media

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.content.Context
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Detección de silencios en un video local para "quitar silencios".
 *
 * Cómo funciona (todo en el teléfono, sin servidor): decodifica la pista
 * de audio a PCM con MediaCodec y mide el RMS por ventanas de 100 ms.
 * Una ventana es silencio si su RMS está por debajo de -40 dBFS.
 * Los silencios de menos de [minSilenceMs] no se cortan (pausas naturales
 * entre palabras), y cada tramo conservado se acolcha [paddingMs] por lado
 * para no cortar el ataque de la siguiente palabra.
 *
 * Devuelve null cuando no hay pista de audio o no se pudo analizar: en ese
 * caso la exportación NO quita nada y sigue con el video completo (nunca
 * se inventa un corte). Si todo el audio es silencio, devuelve una lista
 * vacía y el llamador también conserva el video completo.
 *
 * Límite: el análisis decodifica el audio entero y puede tardar unos
 * segundos en videos largos; por eso solo se ejecuta cuando el usuario
 * activa "Quitar silencios" en el editor, no en cada exportación.
 */
object SilenceDetector {

    data class Segment(val startMs: Long, val endMs: Long) {
        val durationMs: Long get() = endMs - startMs
    }

    private const val WINDOW_MS = 100L
    private const val DEFAULT_THRESHOLD_DB = -40f
    private const val DEFAULT_MIN_SILENCE_MS = 400L
    private const val DEFAULT_PADDING_MS = 150L
    private const val DEFAULT_MIN_KEEP_MS = 300L

    /** Tope de seguridad: si decodificar tarda más, se abandona sin cortar. */
    private const val MAX_ANALYSIS_WALL_MS = 60_000L

    fun detectKeepSegments(
        context: Context,
        uri: Uri,
        silenceThresholdDb: Float = DEFAULT_THRESHOLD_DB,
        minSilenceMs: Long = DEFAULT_MIN_SILENCE_MS,
        paddingMs: Long = DEFAULT_PADDING_MS,
        minKeepMs: Long = DEFAULT_MIN_KEEP_MS
    ): List<Segment>? {
        val startedAt = System.currentTimeMillis()
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrack = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    format = f
                    break
                }
            }
            if (audioTrack < 0 || format == null) return null
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = try { format.getInteger(MediaFormat.KEY_SAMPLE_RATE) } catch (_: Exception) { 0 }
            val channels = try { format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) } catch (_: Exception) { 0 }
            if (sampleRate <= 0 || channels <= 0) return null
            val totalMs = try {
                format.getLong(MediaFormat.KEY_DURATION) / 1_000
            } catch (_: Exception) {
                0L
            }
            extractor.selectTrack(audioTrack)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val threshold = Math.pow(10.0, silenceThresholdDb.toDouble() / 20.0).toFloat()
            val samplesPerWindow = (sampleRate / 10) * channels // 100 ms por ventana
            val silentRanges = mutableListOf<Segment>()
            var windowStartMs = 0L
            var windowSumSq = 0.0
            var windowCount = 0
            var lastPtsMs = 0L
            var windowOpenStartMs: Long? = null

            fun flushWindow() {
                if (windowCount == 0) return
                val rms = sqrt(windowSumSq / windowCount)
                val silent = rms < threshold
                val wStart = windowStartMs
                val wEnd = windowStartMs + WINDOW_MS
                if (silent) {
                    if (windowOpenStartMs == null) windowOpenStartMs = wStart
                } else if (windowOpenStartMs != null) {
                    silentRanges.add(Segment(windowOpenStartMs!!, wStart))
                    windowOpenStartMs = null
                }
                windowStartMs = wEnd
                windowSumSq = 0.0
                windowCount = 0
            }

            val bufferInfo = MediaCodec.BufferInfo()
            var inputEos = false
            var outputEos = false
            while (!outputEos) {
                if (System.currentTimeMillis() - startedAt > MAX_ANALYSIS_WALL_MS) return null
                if (!inputEos) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex)!!
                        val size = extractor.readSampleData(inBuf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEos = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                when (val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)) {
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                    in 0..Int.MAX_VALUE -> {
                        val outBuf = codec.getOutputBuffer(outIndex)
                        if (outBuf != null && bufferInfo.size > 0) {
                            lastPtsMs = maxOf(lastPtsMs, bufferInfo.presentationTimeUs / 1_000)
                            val shorts = outBuf.order(ByteOrder.nativeOrder()).asShortBuffer()
                            while (shorts.hasRemaining()) {
                                val sample = shorts.get() / 32768f
                                windowSumSq += (sample * sample).toDouble()
                                windowCount++
                                if (windowCount >= samplesPerWindow) flushWindow()
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputEos = true
                        }
                    }
                    else -> Unit
                }
            }
            flushWindow()
            if (windowOpenStartMs != null) {
                silentRanges.add(Segment(windowOpenStartMs!!, windowStartMs))
            }
            val durationMs = maxOf(totalMs, lastPtsMs, windowStartMs)
            if (durationMs <= 0L) return null
            return buildKeepSegments(durationMs, silentRanges, minSilenceMs, paddingMs, minKeepMs)
        } catch (_: Exception) {
            return null
        } finally {
            try { codec?.stop() } catch (_: Exception) { }
            try { codec?.release() } catch (_: Exception) { }
            extractor.release()
        }
    }

    /**
     * Puro y testeable: del total y de los rangos silenciosos construye los
     * tramos a conservar. Los silencios cortos (< minSilenceMs) se ignoran,
     * cada silencio recortado se acolcha [paddingMs] por lado y los tramos
     * resultantes de menos de [minKeepMs] se descartan.
     */
    fun buildKeepSegments(
        totalMs: Long,
        silentRanges: List<Segment>,
        minSilenceMs: Long = DEFAULT_MIN_SILENCE_MS,
        paddingMs: Long = DEFAULT_PADDING_MS,
        minKeepMs: Long = DEFAULT_MIN_KEEP_MS
    ): List<Segment> {
        if (totalMs <= 0L) return emptyList()
        val cuts = silentRanges
            .filter { it.durationMs >= minSilenceMs }
            .map { Segment((it.startMs + paddingMs).coerceAtMost(totalMs), (it.endMs - paddingMs).coerceAtLeast(0L)) }
            .filter { it.endMs > it.startMs }
            .sortedBy { it.startMs }
        if (cuts.isEmpty()) return listOf(Segment(0L, totalMs))
        val keep = mutableListOf<Segment>()
        var cursor = 0L
        for (cut in cuts) {
            if (cut.startMs > cursor) keep.add(Segment(cursor, cut.startMs))
            cursor = maxOf(cursor, cut.endMs)
        }
        if (cursor < totalMs) keep.add(Segment(cursor, totalMs))
        return keep.filter { it.durationMs >= minKeepMs }
    }
}
