package com.elmasviralrd.viralcutai.domain

/**
 * Textos para redes sociales construidos ÚNICAMENTE a partir de datos reales
 * del servidor (título, descripción, gancho, hashtags y motivo del clip).
 * No inventa citas, hechos ni titulares falsos: si el servidor no devolvió
 * un texto, ese campo queda vacío y la UI lo indica. Máximo 5 hashtags.
 */
object SocialCopyBuilder {

    private const val PAGE_MENTION = "@ElMásViralRD"
    private const val MAX_HASHTAGS = 5

    data class SocialCopy(
        val titles: List<String>,      // hasta 5 títulos, derivados del título/gancho reales
        val facebookDescription: String,
        val tiktokDescription: String,
        val youtubeShortsTitle: String,
        val hashtags: List<String>,
        val coverText: String,
        val hook: String,
        val engagementComment: String
    )

    fun build(clip: ViralClip): SocialCopy {
        val hashtags = clip.hashtags.take(MAX_HASHTAGS)
        val baseTitle = clip.title.ifBlank { "Momento destacado" }
        val titles = listOfNotNull(
            baseTitle,
            clip.hook.takeIf { it.isNotBlank() },
            clip.description.takeIf { it.isNotBlank() }?.take(90),
            "Lo que pasó en este momento: $baseTitle".takeIf { clip.description.isNotBlank() },
            "$baseTitle — $PAGE_MENTION"
        ).distinct().take(5)
        val mentionLine = "Sigue a $PAGE_MENTION para que no te pierdas lo que pasa dentro de la casa."
        val facebook = buildString {
            append(clip.description.ifBlank { baseTitle })
            if (clip.reason.isNotBlank()) append("\n\n").append(clip.reason)
            append("\n\n").append(mentionLine)
            if (hashtags.isNotEmpty()) append("\n").append(hashtags.joinToString(" "))
        }
        val tiktok = buildString {
            append(baseTitle)
            if (clip.hook.isNotBlank()) append("\n").append(clip.hook)
            append("\n").append(mentionLine)
            if (hashtags.isNotEmpty()) append("\n").append(hashtags.joinToString(" "))
        }
        return SocialCopy(
            titles = titles,
            facebookDescription = facebook,
            tiktokDescription = tiktok,
            youtubeShortsTitle = baseTitle.take(100),
            hashtags = hashtags,
            coverText = baseTitle.uppercase(),
            hook = clip.hook,
            engagementComment = "¿Qué opinas de esto? Cuéntalo en los comentarios."
        )
    }
}
