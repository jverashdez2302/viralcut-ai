package com.elmasviralrd.viralcutai.domain

import com.elmasviralrd.viralcutai.data.ClipDto
import com.elmasviralrd.viralcutai.data.ScoreBreakdown

/** Clip tal como lo ve la UI: solo datos reales devueltos por el servidor. */
data class ViralClip(
    val id: String,
    val startSeconds: Double,
    val endSeconds: Double,
    val title: String,
    val description: String,
    val hook: String,
    val platform: String,
    val hashtags: List<String>,
    val breakdown: ScoreMath.Breakdown,
    val breakdownEstimated: Boolean,
    val score: Int,
    val reason: String,
    val shoutOnly: Boolean,
    val videoUrl: String?, // URL relativa "/media/..." cuando el servidor lo renderizó
    val rendered: Boolean,
    val durationSeconds: Double?
) {
    val duration: Double get() = durationSeconds ?: (endSeconds - startSeconds)
    val level: ScoreMath.Level get() = ScoreMath.classify(score)
    /** El servidor marcó el desglose como estimado (sin desglose preciso). */
    val scoreIsEstimate: Boolean get() = breakdownEstimated
}

fun ClipDto.toDomain(): ViralClip {
    val raw = scoreBreakdown ?: ScoreBreakdown()
    val breakdown = ScoreMath.clamp(
        ScoreMath.Breakdown(
            hook = raw.hook,
            retention = raw.retention,
            emotion = raw.emotion,
            surprise = raw.surprise,
            interaction = raw.interaction,
            clarity = raw.clarity
        )
    )
    // Si el servidor no devolvió desglose, NO se inventa uno: se reparte el
    // score total de forma proporcional (igual que el backend) y se marca
    // como estimado para que la UI lo muestre así.
    val finalBreakdown = if (scoreBreakdown == null) {
        var remaining = score.coerceIn(0, 100)
        val parts = listOf(
            ScoreMath.MAX_HOOK, ScoreMath.MAX_RETENTION, ScoreMath.MAX_EMOTION,
            ScoreMath.MAX_SURPRISE, ScoreMath.MAX_INTERACTION, ScoreMath.MAX_CLARITY
        ).map { max -> minOf(max, remaining).also { remaining -= minOf(max, remaining) } }
        ScoreMath.Breakdown(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5])
    } else breakdown
    return ViralClip(
        id = id,
        startSeconds = start,
        endSeconds = end,
        title = title,
        description = description,
        hook = hook,
        platform = platform,
        hashtags = hashtags.take(5), // nunca más de 5 hashtags en ninguna publicación
        breakdown = finalBreakdown,
        breakdownEstimated = scoreBreakdown?.estimated ?: (scoreBreakdown == null),
        score = score.coerceIn(0, 100),
        reason = reason,
        shoutOnly = shoutOnly,
        videoUrl = video,
        rendered = rendered,
        durationSeconds = duration
    )
}

/**
 * Duración de los clips que elige el usuario en la UI y su mapeo al
 * backend (lib/viral-score.js: normalizeClipDuration solo acepta
 * "30" | "60" | "90" | "auto").
 *
 * La UI ofrece 6 opciones; el backend solo 4 valores. El mapeo es
 * explícito y visible en la UI (mappingNote) para no prometer algo que
 * el servidor no hace:
 *
 * - 30 s            → "30"   (clips de 20–40 s, tolerancia ±10 s)
 * - 30–60 s         → "auto" (el servidor no tiene rango 30–60; "auto"
 *                              acepta 18–60 s, que es lo más cercano)
 * - 60–90 s         → "90"   (clips de 80–100 s, tolerancia ±10 s)
 * - Hasta 3 min      → "90"   (el servidor NO genera clips de 3 min:
 *                              su objetivo máximo es 90 s y el render
 *                              no admite más de 120 s; se usa 90 s)
 * - Personalizada    → el valor más cercano de 30/60/90 según los
 *                      segundos elegidos (≤45→30, ≤75→60, resto→90;
 *                      más de 120 s se limita a 90 s)
 * - Automática       → "auto" (18–60 s, el servidor elige)
 *
 * `id` es la opción de la UI (persistida en Ajustes como durationChoice)
 * y `backendValue` es lo que se envía al servidor (persistido como
 * clipDuration). No confundirlos: dos opciones pueden compartir el mismo
 * backendValue ("auto" lo comparten Automática y 30–60 s).
 */
enum class ClipDurationOption(
    val id: String,
    val backendValue: String,
    val label: String,
    val mappingNote: String? = null
) {
    AUTO(
        "auto", "auto", "Automática (18–60 s)",
        "El servidor elige la mejor duración entre 18 y 60 s."
    ),
    SHORT_30(
        "30", "30", "30 segundos",
        "El servidor acepta clips de 20–40 s (tolerancia ±10 s)."
    ),
    RANGE_30_60(
        "range_30_60", "auto", "30–60 segundos",
        "El servidor no tiene rango 30–60: se usa Automática (18–60 s)."
    ),
    RANGE_60_90(
        "range_60_90", "90", "60–90 segundos",
        "El servidor devuelve clips de 80–100 s (tolerancia ±10 s sobre 90 s)."
    ),
    UP_TO_3_MIN(
        "up_to_3min", "90", "Hasta 3 minutos",
        "El servidor no genera clips de 3 min: su máximo es 90 s (120 s al renderizar). Se usa 90 s."
    ),
    CUSTOM(
        "custom", "auto", "Personalizada",
        "Se envía al servidor el valor más cercano: 30, 60 o 90 s."
    );

    /** Valor que se envía al servidor para esta opción. */
    fun backendValueFor(customSeconds: Int): String =
        if (this == CUSTOM) nearestBackendValue(customSeconds) else backendValue

    companion object {
        /** Valor del backend más cercano a los segundos pedidos. */
        fun nearestBackendValue(seconds: Int): String = when {
            seconds <= 45 -> "30"
            seconds <= 75 -> "60"
            else -> "90" // más de 120 s también: el render del servidor no pasa de 120 s
        }

        fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: AUTO

        /**
         * Migración de ajustes viejos que solo guardaban clipDuration
         * ("30"/"60"/"90"/"auto") sin durationChoice: "60" y "90" no
         * tienen opción propia en la UI nueva y se recuperan como
         * Personalizada con esos segundos (su valor más cercano es
         * ellos mismos).
         */
        fun fromLegacyBackend(value: String?): ClipDurationOption = when (value) {
            "30" -> SHORT_30
            "60", "90" -> CUSTOM
            else -> AUTO
        }

        fun legacyCustomSeconds(value: String?): Int = when (value) {
            "60" -> 60
            "90" -> 90
            else -> 45
        }
    }
}

enum class AspectRatio(val value: String, val label: String, val ratio: Float) {
    VERTICAL("9:16", "9:16 vertical", 9f / 16f),
    HORIZONTAL("16:9", "16:9 horizontal", 16f / 9f),
    SQUARE("1:1", "1:1 cuadrado", 1f),
    PORTRAIT("4:5", "4:5 publicación", 4f / 5f);

    companion object {
        fun from(value: String?) = entries.firstOrNull { it.value == value } ?: VERTICAL
    }
}

enum class ExportResolution(val label: String, val longEdgePx: Int, val requiresCapabilityCheck: Boolean = false) {
    HD_720("720p", 720),
    FULL_HD_1080("1080p Full HD", 1080),
    /** 2K: solo si el codificador H.264 del dispositivo lo declara (ExportCapabilities). */
    QHD_1440("1440p 2K", 1440, requiresCapabilityCheck = true),
    /** 4K: solo si el codificador H.264 del dispositivo lo declara (ExportCapabilities). */
    UHD_2160("2160p 4K", 2160, requiresCapabilityCheck = true);

    /** 2K/4K solo si el dispositivo y la fuente lo permiten; no se ofrece
     *  como opción fija para no prometer un upscale artificial. */
    companion object {
        fun fromLabel(label: String?) = entries.firstOrNull { it.label == label } ?: FULL_HD_1080
    }
}

data class SubtitleWord(val word: String, val startSeconds: Double, val endSeconds: Double)

/**
 * Plantillas de subtítulos ORIGINALES de ViralCut AI (estilo karaoke/TikTok).
 * No copian diseños de OpusClip ni CapCut: son estilos propios con nombre
 * propio. La sincronización palabra por palabra solo es posible cuando el
 * servidor exponga word timestamps; hoy el render del servidor ya incrusta
 * subtítulos karaoke (ASS) en el MP4 renderizado.
 */
data class SubtitleTemplate(
    val id: String,
    val name: String,
    val description: String,
    val highlightColorHex: String,
    val fontSizeSp: Int,
    val uppercase: Boolean,
    val emoji: Boolean
)

object SubtitleTemplates {
    val ALL = listOf(
        SubtitleTemplate("viral-neon", "Neón Viral", "Palabra activa en violeta eléctrico sobre fondo oscuro.", "#A855F7", 22, true, false),
        SubtitleTemplate("karaoke-dorado", "Karaoke Dorado", "Estilo karaoke con la palabra actual en amarillo.", "#FACC15", 22, false, false),
        SubtitleTemplate("titular-blanco", "Titular Blanco", "Texto grande blanco con borde negro, estilo titular.", "#FFFFFF", 26, true, false),
        SubtitleTemplate("charla-dom", "Charla RD", "Pensado para español dominicano: frases cortas y ritmo rápido.", "#38BDF8", 20, false, true),
        SubtitleTemplate("minimal", "Minimal", "Letra pequeña y limpia, sin distraer del video.", "#E5E7EB", 16, false, false)
    )
    fun byId(id: String?) = ALL.firstOrNull { it.id == id } ?: ALL.first()
}
