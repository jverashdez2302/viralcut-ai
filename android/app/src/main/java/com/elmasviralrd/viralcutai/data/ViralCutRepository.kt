package com.elmasviralrd.viralcutai.data

import android.content.Context
import android.net.Uri
import com.elmasviralrd.viralcutai.data.local.AppDatabase
import com.elmasviralrd.viralcutai.data.local.ProjectEntity
import com.elmasviralrd.viralcutai.data.local.SavedClipEntity
import com.elmasviralrd.viralcutai.domain.ScoreMath
import com.elmasviralrd.viralcutai.domain.toDomain
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

sealed class ServerState {
    object NotConfigured : ServerState()
    object Checking : ServerState()
    data class Unreachable(val message: String) : ServerState()
    data class Ready(val health: HealthResponse) : ServerState()
}

class ViralCutRepository(
    private val context: Context,
    private val settingsStore: SettingsStore,
    private val database: AppDatabase
) {

    suspend fun checkServer(settings: AppSettings): ServerState {
        if (settings.serverUrl.isBlank()) return ServerState.NotConfigured
        val api = try {
            ApiClient.create(settings) ?: return ServerState.NotConfigured
        } catch (e: IllegalArgumentException) {
            return ServerState.Unreachable(e.message ?: "URL del servidor no válida.")
        }
        return try {
            val health = api.health()
            if (!health.ok) {
                ServerState.Unreachable(
                    health.ffmpegError ?: "El servidor responde pero FFmpeg no está disponible."
                )
            } else {
                ServerState.Ready(health)
            }
        } catch (e: Exception) {
            ServerState.Unreachable(
                "No se pudo conectar con ${settings.serverUrl}. Revisa la URL y tu conexión. (${e.message})"
            )
        }
    }

    /** Sube un video local al servidor y crea el proyecto. Límite del servidor: 2 GB por defecto. */
    suspend fun uploadVideo(
        settings: AppSettings,
        videoUri: Uri,
        fileName: String,
        clipDuration: String,
        realityMode: Boolean
    ): String {
        val api = ApiClient.create(settings)
            ?: throw IllegalStateException("Configura la URL del servidor en Ajustes.")
        val cacheFile = copyUriToCache(videoUri, fileName)
        val part = MultipartBody.Part.createFormData(
            "video", fileName, cacheFile.asRequestBody("video/*".toMediaType())
        )
        val durationPart = ScoreMath.normalizeClipDuration(clipDuration)
            .toRequestBody("text/plain".toMediaType())
        val modePart = if (realityMode) "reality".toRequestBody("text/plain".toMediaType()) else null
        val created = api.uploadJob(part, durationPart, modePart)
        val project = ProjectEntity(
            id = UUID.randomUUID().toString(),
            title = fileName,
            sourceName = fileName,
            sourceUri = videoUri.toString(),
            jobId = created.jobId,
            clipDuration = created.clipDuration ?: clipDuration,
            realityMode = realityMode,
            createdAt = System.currentTimeMillis()
        )
        database.projectDao().insert(project)
        return created.jobId
    }

    /** Importa un video de YouTube autorizado (el servidor descarga con yt-dlp). */
    suspend fun importYoutube(
        settings: AppSettings,
        url: String,
        authorized: Boolean,
        clipDuration: String,
        realityMode: Boolean
    ): String {
        require(authorized) { "Confirma que tienes derechos o autorización para procesar este video." }
        val api = ApiClient.create(settings)
            ?: throw IllegalStateException("Configura la URL del servidor en Ajustes.")
        val created = api.youtubeJob(
            YoutubeJobRequest(
                url = url.trim(),
                authorized = true,
                clipDuration = ScoreMath.normalizeClipDuration(clipDuration),
                mode = if (realityMode) "reality" else null
            )
        )
        val project = ProjectEntity(
            id = UUID.randomUUID().toString(),
            title = "Video de YouTube",
            sourceName = url.trim(),
            sourceUri = null,
            jobId = created.jobId,
            clipDuration = created.clipDuration ?: clipDuration,
            realityMode = realityMode,
            createdAt = System.currentTimeMillis()
        )
        database.projectDao().insert(project)
        return created.jobId
    }

    /** Consulta el trabajo hasta que termine (completed/error/cancelled). */
    suspend fun pollJob(settings: AppSettings, jobId: String): Flow<JobResponse> = kotlinx.coroutines.flow.flow {
        val api = ApiClient.create(settings)
            ?: throw IllegalStateException("Configura la URL del servidor en Ajustes.")
        while (true) {
            val job = api.getJob(jobId)
            emit(job)
            if (job.isTerminal) break
            delay(3_000)
        }
    }

    suspend fun cancelJob(settings: AppSettings, jobId: String) {
        ApiClient.create(settings)?.cancelJob(jobId)
    }

    suspend fun renderClip(
        settings: AppSettings,
        jobId: String,
        clipId: String,
        startSeconds: Double,
        endSeconds: Double,
        title: String?,
        subtitles: Boolean,
        voiceoverText: String? = null,
        voice: String? = null,
        voiceSpeed: Double? = null,
        audioMode: String? = null
    ): com.elmasviralrd.viralcutai.domain.ViralClip {
        require(ScoreMath.isValidClipRange(startSeconds, endSeconds)) {
            "Selecciona un intervalo válido de entre 3 y 120 segundos."
        }
        val api = ApiClient.create(settings)
            ?: throw IllegalStateException("Configura la URL del servidor en Ajustes.")
        val response = api.renderClip(
            jobId, clipId,
            RenderRequest(
                start = startSeconds,
                end = endSeconds,
                title = title,
                subtitles = subtitles,
                voiceoverText = voiceoverText?.takeIf { it.isNotBlank() },
                voice = voice,
                voiceSpeed = voiceSpeed,
                audioMode = audioMode
            )
        )
        return response.clip.toDomain()
    }

    /**
     * Descarga el MP4 ya renderizado en el servidor (clip.video =
     * "/media/<archivo>.mp4") y lo guarda en la galería
     * (Movies/ViralCut AI). Devuelve null si el clip aún no está
     * renderizado. La descarga pasa por el cliente con Basic auth porque
     * en producción /media exige autenticación.
     */
    suspend fun downloadRenderedClipToGallery(
        settings: AppSettings,
        clip: com.elmasviralrd.viralcutai.domain.ViralClip
    ): android.net.Uri? {
        val videoUrl = clip.videoUrl ?: return null
        val api = ApiClient.create(settings)
            ?: throw IllegalStateException("Configura la URL del servidor en Ajustes.")
        val base = settings.serverUrl.trimEnd('/')
        val body = api.downloadMedia(base + videoUrl)
        val tmpFile = File(context.cacheDir, "rendered-${clip.id}.mp4")
        try {
            body.byteStream().use { input ->
                FileOutputStream(tmpFile).use { output -> input.copyTo(output) }
            }
            return com.elmasviralrd.viralcutai.media.GallerySaver.saveMp4ToGallery(
                context, tmpFile, clip.title
            )
        } finally {
            tmpFile.delete()
        }
    }

    /** Descarga el ZIP de exportación del servidor y lo guarda en caché. */
    suspend fun downloadExportZip(settings: AppSettings, jobId: String, clipIds: List<String>): File {
        val api = ApiClient.create(settings)
            ?: throw IllegalStateException("Configura la URL del servidor en Ajustes.")
        val body = api.exportClips(jobId, ExportRequest(clipIds))
        val outFile = File(context.cacheDir, "viralcut-export-$jobId.zip")
        body.byteStream().use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        }
        return outFile
    }

    fun observeProjects(): Flow<List<ProjectEntity>> = database.projectDao().observeProjects()

    fun observeExports() = database.exportDao().observeExports()

    suspend fun saveClipsForProject(projectId: String, jobId: String, clips: List<com.elmasviralrd.viralcutai.domain.ViralClip>) {
        database.savedClipDao().insertAll(
            clips.map { clip ->
                SavedClipEntity(
                    id = "$projectId-${clip.id}",
                    projectId = projectId,
                    clipId = clip.id,
                    title = clip.title,
                    startSeconds = clip.startSeconds,
                    endSeconds = clip.endSeconds,
                    score = clip.score,
                    reason = clip.reason,
                    localPath = null,
                    renderedOnServer = clip.rendered
                )
            }
        )
    }

    private fun copyUriToCache(uri: Uri, fileName: String): File {
        // Saneado: el nombre viene del video elegido o compartido desde otra
        // app y puede contener separadores ("../"); sin sanear, File()
        // escaparía de cacheDir (path traversal local).
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80).ifBlank { "video.mp4" }
        val outFile = File(context.cacheDir, "upload-${UUID.randomUUID()}-$safeName")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("No se pudo leer el video seleccionado.")
        return outFile
    }
}
