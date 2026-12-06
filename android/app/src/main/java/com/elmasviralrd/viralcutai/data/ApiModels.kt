package com.elmasviralrd.viralcutai.data

/**
 * Modelos JSON exactos del backend ViralCut AI (server.js).
 *
 * Fórmula canónica de puntuación (aprobada por Juan, lib/viral-score.js):
 * gancho 25 + retención 25 + emocional 20 + sorpresa 15 + interacción 10
 * + claridad 5 = 100. La app NUNCA recalcula ni inventa el score: usa el
 * que devuelve el servidor y valida que sea la suma de su desglose.
 */

// GET /api/health — comprobación REAL de dependencias del servidor.
data class HealthResponse(
    val ok: Boolean = false,
    val aiConfigured: Boolean = false,
    val aiMode: String? = null,              // "openai" | "local"
    val localMode: Boolean = false,
    val localWhisperConfigured: Boolean = false,
    val localWhisperError: String? = null,
    val localTtsConfigured: Boolean = false,
    val ffmpegConfigured: Boolean = false,
    val ffmpegError: String? = null,
    val youtubeImporterConfigured: Boolean = false,
    val ytDlpError: String? = null,
    val authenticationEnabled: Boolean = false
)

// POST /api/jobs/upload y POST /api/jobs/youtube → 202
data class JobCreatedResponse(
    val jobId: String,
    val clipDuration: String? = null
)

data class YoutubeJobRequest(
    val url: String,
    val authorized: Boolean,
    val clipDuration: String,
    // Modo Reality Viral: el backend SÍ lee "mode" ("reality" o "standard")
    // y aplica el ajuste Reality en el análisis local (ver lib/local-analysis.js).
    val mode: String? = null
)

data class JobMetadata(
    val duration: Double = 0.0,
    val size: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val hasAudio: Boolean = false
)

data class ScoreBreakdown(
    val hook: Int = 0,        // gancho inicial, máx. 25
    val retention: Int = 0,   // retención, máx. 25
    val emotion: Int = 0,     // intensidad emocional, máx. 20
    val surprise: Int = 0,    // sorpresa / controversia, máx. 15
    val interaction: Int = 0, // interacción / comentarios, máx. 10
    val clarity: Int = 0,     // claridad narrativa, máx. 5
    val estimated: Boolean = false // true si el servidor repartió el score sin desglose preciso
)

data class ClipDto(
    val id: String,
    val start: Double = 0.0,
    val end: Double = 0.0,
    val title: String = "Momento destacado",
    val description: String = "",
    val hook: String = "",
    val platform: String = "Instagram Reels",
    val hashtags: List<String> = emptyList(),
    val scoreBreakdown: ScoreBreakdown? = null,
    val score: Int = 0,
    val reason: String = "",
    val shoutOnly: Boolean = false,
    val video: String? = null,   // "/media/<archivo>.mp4" cuando está renderizado
    val rendered: Boolean = false,
    val duration: Double? = null,
    val fileName: String? = null
)

// GET /api/jobs/:jobId — publicJob(job) en server.js.
// NOTA: el backend actual NO expone la transcripción ni los word timestamps
// en esta respuesta; por eso la edición de subtítulos palabra por palabra
// en la app es manual hasta que el servidor exponga esos datos.
data class JobResponse(
    val id: String,
    val status: String = "queued", // queued|metadata|extracting|transcribing|analyzing|rendering|completed|error|cancelled|downloading
    val progress: Int = 0,
    val message: String? = null,
    val error: String? = null,
    val metadata: JobMetadata? = null,
    val clipDuration: String? = null,
    val aiMode: String? = null,
    val sourceName: String? = null,
    val clips: List<ClipDto> = emptyList(),
    val createdAt: String? = null,
    val updatedAt: String? = null
) {
    val isTerminal: Boolean
        get() = status in setOf("completed", "error", "cancelled")
}

// POST /api/jobs/:jobId/clips/:clipId/render
data class RenderRequest(
    val start: Double,
    val end: Double,
    val title: String? = null,
    val subtitles: Boolean = true,
    val voiceoverText: String? = null,
    val voice: String? = null,
    val voiceSpeed: Double? = null,
    val audioMode: String? = null // "mix" | "replace"
)

data class RenderResponse(
    val clip: ClipDto
)

// POST /api/jobs/:jobId/export — responde un ZIP (ResponseBody en streaming).
data class ExportRequest(
    val clipIds: List<String> = emptyList()
)

data class CancelResponse(
    val ok: Boolean = false
)
