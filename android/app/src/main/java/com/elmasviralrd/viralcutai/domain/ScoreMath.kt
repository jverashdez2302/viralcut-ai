package com.elmasviralrd.viralcutai.domain

/**
 * Fórmula canónica de ViralCut AI (lib/viral-score.js del backend):
 * gancho 25 + retención 25 + emocional 20 + sorpresa 15 + interacción 10
 * + claridad 5 = 100.
 *
 * CONFLICTO DOCUMENTADO: el prompt maestro nuevo proponía otra ponderación
 * (gancho 25 / emocional 20 / retención 20 / relevancia 15 / interacción 10
 * / claridad 10). Esa ponderación NO se usa: la canónica es la del servidor,
 * que es la aprobada por Juan y la que normaliza el backend. Si el servidor
 * cambia la fórmula, este archivo y el backend deben cambiar juntos.
 */
object ScoreMath {

    const val MAX_HOOK = 25
    const val MAX_RETENTION = 25
    const val MAX_EMOTION = 20
    const val MAX_SURPRISE = 15
    const val MAX_INTERACTION = 10
    const val MAX_CLARITY = 5
    const val MAX_SCORE = 100

    data class Breakdown(
        val hook: Int,
        val retention: Int,
        val emotion: Int,
        val surprise: Int,
        val interaction: Int,
        val clarity: Int
    )

    fun clamp(b: Breakdown): Breakdown = Breakdown(
        hook = b.hook.coerceIn(0, MAX_HOOK),
        retention = b.retention.coerceIn(0, MAX_RETENTION),
        emotion = b.emotion.coerceIn(0, MAX_EMOTION),
        surprise = b.surprise.coerceIn(0, MAX_SURPRISE),
        interaction = b.interaction.coerceIn(0, MAX_INTERACTION),
        clarity = b.clarity.coerceIn(0, MAX_CLARITY)
    )

    /** score = suma del desglose (igual que normalizeScoreBreakdown en el servidor). */
    fun computeScore(b: Breakdown): Int {
        val c = clamp(b)
        return c.hook + c.retention + c.emotion + c.surprise + c.interaction + c.clarity
    }

    /** Comprueba que el score que devuelve el servidor sea la suma de su desglose. */
    fun isConsistent(score: Int, b: Breakdown): Boolean = computeScore(b) == score.coerceIn(0, MAX_SCORE)

    enum class Level(val label: String, val min: Int) {
        EXCEPTIONAL("Potencial excepcional", 90),
        HIGH("Potencial alto", 80),
        GOOD("Potencial bueno", 70),
        MODERATE("Potencial moderado", 60),
        LOW("Potencial bajo", 0)
    }

    fun classify(score: Int): Level = when (score.coerceIn(0, MAX_SCORE)) {
        in 90..100 -> Level.EXCEPTIONAL
        in 80..89 -> Level.HIGH
        in 70..79 -> Level.GOOD
        in 60..69 -> Level.MODERATE
        else -> Level.LOW
    }

    /** Duraciones aceptadas por el servidor (normalizeClipDuration). */
    val VALID_DURATIONS = setOf("30", "60", "90", "auto")

    fun normalizeClipDuration(value: String?): String =
        if (value in VALID_DURATIONS) value!! else "auto"

    /** Duración objetivo en segundos (null = automática, 18–60 s en el servidor). */
    fun targetDurationSeconds(clipDuration: String): Int? = when (normalizeClipDuration(clipDuration)) {
        "30" -> 30
        "60" -> 60
        "90" -> 90
        else -> null
    }

    /** Un clip válido dura entre 3 y 120 s (límites de renderClip en server.js). */
    fun isValidClipRange(startSeconds: Double, endSeconds: Double): Boolean {
        val duration = endSeconds - startSeconds
        return startSeconds >= 0 && duration in 3.0..120.0
    }

    fun formatDuration(seconds: Double): String {
        val total = seconds.toInt().coerceAtLeast(0)
        return "%02d:%02d".format(total / 60, total % 60)
    }
}
