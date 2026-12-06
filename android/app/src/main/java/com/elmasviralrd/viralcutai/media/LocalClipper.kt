package com.elmasviralrd.viralcutai.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.google.common.collect.ImmutableList
import com.elmasviralrd.viralcutai.domain.AspectRatio
import com.elmasviralrd.viralcutai.domain.ExportResolution
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Recorte y exportación LOCAL con Media3 Transformer (sin servidor).
 * - Recorta por tiempo (sin cortar frases: el inicio/fin ya viene ajustado
 *   a límites de palabra por el servidor, o lo elige el usuario en el editor).
 * - Une varios tramos en un solo video (Composition: una secuencia de
 *   EditedMediaItem con su propio recorte de tiempo cada uno).
 * - Quita silencios: decodifica el audio en el teléfono y conserva solo
 *   los tramos con voz (SilenceDetector); si no se puede analizar, no se
 *   corta nada.
 * - Convierte al aspecto elegido (9:16 / 16:9 / 1:1 / 4:5) con recorte
 *   centrado que sigue al hablante solo si el usuario lo ajusta a mano;
 *   el seguimiento facial automático del hablante vive en el servidor
 *   (pendiente) y NO se declara terminado aquí.
 * - Marca de agua opcional "@ElMásViralRD" centrada al 50% (OverlayEffect);
 *   nunca obligatoria y solo en exportación local (el render del servidor
 *   no acepta logo).
 * - Velocidad 1.2x opcional (regla de El Más Viral RD).
 * - FPS: se conserva el de la fuente (30 o 60 fps); Transformer no lo
 *   cambia. El render del servidor, en cambio, fija 30 fps.
 * - NO aumenta la resolución ni los FPS de forma artificial: la salida conserva
 *   la resolución de la fuente (recortada al aspecto); la resolución elegida
 *   solo fija el bitrate objetivo. 2K/4K solo si el codificador del
 *   dispositivo lo declara (ExportCapabilities) y, aun así, si la fuente es
 *   menor el resultado no gana detalle real y la UI lo indica.
 */
@UnstableApi
object LocalClipper {

    data class ExportRequest(
        val inputUri: Uri,
        val outputFile: File,
        val startMs: Long,
        val endMs: Long,
        val aspect: AspectRatio,
        val resolution: ExportResolution,
        val speed12: Boolean,
        /** Tramos a unir (ms). Si es null se usa el tramo único startMs–endMs. */
        val segments: List<SilenceDetector.Segment>? = null,
        /** Quitar silencios (analiza el audio en el teléfono). */
        val removeSilence: Boolean = false,
        /** Añadir la marca "@ElMásViralRD" centrada al 50% (opcional). */
        val watermark: Boolean = false
    )

    /** Dimensiones de salida según aspecto y resolución elegida.
     *
     * Convención de resolución de la app (ver LocalExportTest): el valor
     * guardado es la altura en horizontal ("720p" = 1280x720 en 16:9);
     * en vertical, 720p/1080p giran a 720x1280 / 1080x1920, mientras que
     * 1440p/2160p se toman como lado largo (810x1440 / 1215x2160 en 9:16).
     * En 1:1 el valor es ambos lados y en 4:5 es la altura.
     * Nota: la exportación local conserva la resolución de la fuente, así
     * que estas dimensiones solo fijan el bitrate objetivo y el tamaño de
     * la marca de agua, no un reescalado forzado. */
    fun outputDimensions(aspect: AspectRatio, resolution: ExportResolution): Pair<Int, Int> {
        val value = resolution.longEdgePx
        return when (aspect) {
            AspectRatio.VERTICAL ->
                if (value <= 1080) value to value * 16 / 9 else value * 9 / 16 to value
            AspectRatio.HORIZONTAL -> value * 16 / 9 to value
            AspectRatio.SQUARE -> value to value
            AspectRatio.PORTRAIT -> value * 4 / 5 to value
        }
    }

    /** Fracciones de recorte centrado para pasar del aspecto origen al destino. */
    data class CropFractions(val left: Float, val right: Float, val top: Float, val bottom: Float)

    fun cropFractions(sourceWidth: Int, sourceHeight: Int, target: AspectRatio): CropFractions? {
        if (sourceWidth <= 0 || sourceHeight <= 0) return null
        val sourceAspect = sourceWidth.toFloat() / sourceHeight
        val targetAspect = target.ratio
        if (kotlin.math.abs(sourceAspect - targetAspect) < 0.01f) return null
        return if (sourceAspect > targetAspect) {
            // Origen más ancho: recortar izquierda/derecha.
            val total = (1f - targetAspect / sourceAspect).coerceIn(0f, 0.9f) / 2f
            CropFractions(total, total, 0f, 0f)
        } else {
            // Origen más alto: recortar arriba/abajo.
            val total = (1f - sourceAspect / targetAspect).coerceIn(0f, 0.9f) / 2f
            CropFractions(0f, 0f, total, total)
        }
    }

    suspend fun export(context: Context, request: ExportRequest): File {
        // Tramos efectivos: unión elegida por el usuario, o tramos con voz
        // si pidió quitar silencios, o el tramo único del editor.
        val segments: List<SilenceDetector.Segment> = when {
            !request.segments.isNullOrEmpty() ->
                request.segments.filter { it.durationMs >= 500 }
            request.removeSilence ->
                SilenceDetector.detectKeepSegments(context, request.inputUri)
                    ?.filter { it.durationMs >= 500 }
                    ?.takeIf { it.isNotEmpty() }
                    ?: listOf(SilenceDetector.Segment(request.startMs, request.endMs))
            else -> listOf(SilenceDetector.Segment(request.startMs, request.endMs))
        }
        require(segments.isNotEmpty()) { "No quedó ningún tramo válido para exportar." }
        val totalMs = segments.sumOf { it.durationMs }
        require(totalMs in 3_000..120_000) {
            "El clip debe durar entre 3 y 120 segundos (ahora: ${totalMs / 1000} s)."
        }
        val (outWidth, outHeight) = outputDimensions(request.aspect, request.resolution)
        val retriever = MediaMetadataRetriever()
        val crop: Crop? = try {
            retriever.setDataSource(context, request.inputUri)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            cropFractions(w, h, request.aspect)?.let { f -> Crop(f.left, f.right, f.top, f.bottom) }
        } catch (_: Exception) {
            null
        } finally {
            try { retriever.release() } catch (_: Exception) { }
        }

        val effects = mutableListOf<Effect>()
        if (crop != null) effects.add(crop)
        if (request.speed12) effects.add(SpeedChangeEffect(1.2f))
        if (request.watermark) {
            effects.add(
                OverlayEffect(
                    ImmutableList.of<TextureOverlay>(
                        BitmapOverlay.createStaticBitmapOverlay(
                            Watermark.createBitmap(outWidth, outHeight)
                        )
                    )
                )
            )
        }

        val editedItems = segments.map { segment ->
            // El recorte de tiempo vive en el MediaItem (MediaItem.ClippingConfiguration),
            // no en EditedMediaItem (Media3 1.4).
            val mediaItem = MediaItem.Builder()
                .setUri(request.inputUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(segment.startMs)
                        .setEndPositionMs(segment.endMs)
                        .build()
                )
                .build()
            EditedMediaItem.Builder(mediaItem)
                // Effects(audio, video): solo efectos de video; audio sin efectos.
                .setEffects(Effects(emptyList<AudioProcessor>(), effects))
                .build()
        }

        // VideoEncoderSettings.Builder no tiene setWidth/setHeight en Media3 1.4:
        // la salida conserva la resolución de la fuente (recortada al aspecto
        // por el efecto Crop); aquí solo se fija el bitrate objetivo.
        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(outWidth * outHeight * 6)
                    .build()
            )
            .build()

        return suspendCancellableCoroutine { cont ->
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoderFactory)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, result: ExportResult) {
                        if (cont.isActive) cont.resume(request.outputFile)
                    }

                    override fun onError(
                        composition: Composition,
                        result: ExportResult,
                        exception: ExportException
                    ) {
                        if (cont.isActive) {
                            cont.resumeWithException(
                                IllegalStateException("No se pudo exportar el clip: ${exception.message}", exception)
                            )
                        }
                    }
                })
                .build()
            cont.invokeOnCancellation { transformer.cancel() }
            // Unir (o un solo tramo): siempre una Composition con la secuencia.
            val composition = Composition.Builder(
                EditedMediaItemSequence(editedItems)
            ).build()
            transformer.start(composition, request.outputFile.absolutePath)
        }
    }
}
