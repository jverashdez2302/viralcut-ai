package com.elmasviralrd.viralcutai.media

import android.media.MediaCodecList
import android.media.MediaFormat
import androidx.media3.common.MimeTypes

/**
 * Comprobación REAL de lo que el codificador H.264 del dispositivo puede
 * codificar, antes de ofrecer 2K/4K en la UI.
 *
 * No es un dato inventado ni un escalado artificial: se pregunta a
 * MediaCodecList por cada codificador H.264 y se comprueba
 * VideoCapabilities.isSizeSupported para el tamaño de salida. Si ningún
 * codificador declara 2160x3840 (o 3840x2160), la opción 4K aparece
 * desactivada con su motivo; igual para 2K (1440x2560).
 *
 * Límite honesto: que el codificador declare el tamaño no garantiza que
 * Media3 Transformer complete la exportación (el perfil de color o la
 * memoria pueden fallar); si falla, el error queda registrado en
 * Exportaciones. Y aunque el dispositivo lo permita, exportar por encima
 * de la resolución de la fuente NO añade detalle real: solo agranda el
 * archivo.
 */
object ExportCapabilities {

    /** Borde largo máximo que el dispositivo declara poder codificar en H.264. */
    fun maxSupportedLongEdge(): Int {
        return try {
            val infos = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            var maxEdge = 1080
            for (info in infos) {
                if (!info.isEncoder) continue
                val caps = try {
                    info.getCapabilitiesForType(MimeTypes.VIDEO_H264)
                } catch (_: IllegalArgumentException) {
                    continue
                }
                val videoCaps = caps.videoCapabilities ?: continue
                if (videoCaps.isSizeSupported(2160, 3840) || videoCaps.isSizeSupported(3840, 2160)) {
                    return 2160
                }
                if (videoCaps.isSizeSupported(1440, 2560) || videoCaps.isSizeSupported(2560, 1440)) {
                    maxEdge = 1440
                }
            }
            maxEdge
        } catch (_: Exception) {
            // Sin poder preguntar al sistema, no se promete más de 1080p.
            1080
        }
    }

    /** ¿Puede este dispositivo exportar a esta resolución (borde largo en px)? */
    fun supportsLongEdge(longEdgePx: Int): Boolean = longEdgePx <= maxSupportedLongEdge()

    /**
     * FPS de la fuente, si el sistema lo expone (MediaMetadataRetriever).
     * Null = no se pudo leer; la exportación conserva el FPS de la fuente
     * en cualquier caso (Transformer no lo cambia), así que el valor solo
     * se muestra como información.
     */
    fun sourceFrameRate(context: android.content.Context, uri: android.net.Uri): Float? {
        val retriever = android.media.MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                ?.toFloatOrNull()
        } catch (_: Exception) {
            null
        } finally {
            try { retriever.release() } catch (_: Exception) { }
        }
    }

    /** Dimensiones de la fuente (ancho x alto), o null si no se pudieron leer. */
    fun sourceDimensions(context: android.content.Context, uri: android.net.Uri): Pair<Int, Int>? {
        val retriever = android.media.MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val w = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val h = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            if (w != null && h != null && w > 0 && h > 0) w to h else null
        } catch (_: Exception) {
            null
        } finally {
            try { retriever.release() } catch (_: Exception) { }
        }
    }
}
