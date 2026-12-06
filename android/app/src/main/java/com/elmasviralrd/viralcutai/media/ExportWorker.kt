package com.elmasviralrd.viralcutai.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.room.Room
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.elmasviralrd.viralcutai.data.local.AppDatabase
import com.elmasviralrd.viralcutai.data.local.ExportEntity
import com.elmasviralrd.viralcutai.domain.AspectRatio
import com.elmasviralrd.viralcutai.domain.ExportResolution
import java.io.File
import java.util.UUID

/**
 * Exportación en segundo plano (WorkManager): recorta con Media3 Transformer
 * y guarda el MP4 en la galería (Movies/ViralCut AI). La app avisa cuando
 * termina; si falla, el error queda registrado y visible en Exportaciones.
 */
@UnstableApi
class ExportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_INPUT_URI = "input_uri"
        const val KEY_TITLE = "title"
        const val KEY_START_MS = "start_ms"
        const val KEY_END_MS = "end_ms"
        const val KEY_ASPECT = "aspect"
        const val KEY_RESOLUTION = "resolution"
        const val KEY_SPEED_12 = "speed_12"
        /** Tramos a unir, "inicio-fin;inicio-fin" en ms (vacío = tramo único). */
        const val KEY_SEGMENTS = "segments"
        /** Quitar silencios (analiza el audio en el teléfono). */
        const val KEY_REMOVE_SILENCE = "remove_silence"
        /** Añadir la marca "@ElMásViralRD" centrada al 50% (opcional). */
        const val KEY_WATERMARK = "watermark"
        const val KEY_OUTPUT_URI = "output_uri"
        const val CHANNEL_ID = "viralcut_exports"

        /** "10000-25000;40000-55000" → [Segment(10000, 25000), Segment(40000, 55000)]. */
        fun parseSegments(raw: String?): List<SilenceDetector.Segment>? {
            if (raw.isNullOrBlank()) return null
            val parsed = raw.split(";").mapNotNull { part ->
                val bounds = part.split("-").mapNotNull { it.toLongOrNull() }
                if (bounds.size == 2 && bounds[1] > bounds[0]) {
                    SilenceDetector.Segment(bounds[0], bounds[1])
                } else null
            }
            return parsed.ifEmpty { null }
        }

        fun encodeSegments(segments: List<SilenceDetector.Segment>): String =
            segments.joinToString(";") { "${it.startMs}-${it.endMs}" }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        createChannel()
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("ViralCut AI")
            .setContentText("Exportando clip…")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .build()
        return ForegroundInfo(1, notification)
    }

    override suspend fun doWork(): Result {
        setForeground(getForegroundInfo())
        val inputUri = Uri.parse(inputData.getString(KEY_INPUT_URI) ?: return Result.failure())
        val title = inputData.getString(KEY_TITLE) ?: "clip"
        val aspect = AspectRatio.from(inputData.getString(KEY_ASPECT))
        val resolution = ExportResolution.fromLabel(inputData.getString(KEY_RESOLUTION))
        val tempFile = File(applicationContext.cacheDir, "export-${UUID.randomUUID()}.mp4")
        return try {
            LocalClipper.export(
                applicationContext,
                LocalClipper.ExportRequest(
                    inputUri = inputUri,
                    outputFile = tempFile,
                    startMs = inputData.getLong(KEY_START_MS, 0),
                    endMs = inputData.getLong(KEY_END_MS, 30_000),
                    aspect = aspect,
                    resolution = resolution,
                    speed12 = inputData.getBoolean(KEY_SPEED_12, false),
                    segments = parseSegments(inputData.getString(KEY_SEGMENTS)),
                    removeSilence = inputData.getBoolean(KEY_REMOVE_SILENCE, false),
                    watermark = inputData.getBoolean(KEY_WATERMARK, false)
                )
            )
            val savedUri = GallerySaver.saveMp4ToGallery(applicationContext, tempFile, title)
            val db = Room.databaseBuilder(applicationContext, AppDatabase::class.java, "viralcut.db").build()
            db.exportDao().insert(
                ExportEntity(
                    id = UUID.randomUUID().toString(),
                    clipTitle = title,
                    fileUri = savedUri.toString(),
                    aspectRatio = aspect.value,
                    resolution = resolution.label,
                    createdAt = System.currentTimeMillis()
                )
            )
            db.close()
            Result.success(workDataOf(KEY_OUTPUT_URI to savedUri.toString()))
        } catch (e: Exception) {
            Result.failure(workDataOf("error" to (e.message ?: "Error de exportación")))
        } finally {
            tempFile.delete()
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Exportaciones", NotificationManager.IMPORTANCE_LOW
            )
            applicationContext.getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(channel)
        }
    }
}
