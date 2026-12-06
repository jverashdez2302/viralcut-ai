package com.elmasviralrd.viralcutai.data

import okhttp3.Credentials
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Construye el cliente Retrofit contra la URL configurada por el usuario.
 * Sin URL no hay cliente: la UI debe mostrar el estado "servidor no
 * configurado" en vez de intentar nada. Las claves de API NUNCA van en el
 * APK: el servidor guarda su OPENAI_API_KEY; la app solo habla con el
 * servidor, con Basic auth opcional si el despliegue la exige.
 *
 * BUG CORREGIDO (v1.0.1, 6 dic 2026): Juan pegó el enlace del live de
 * YouTube en el campo "URL del servidor" y la app lo aceptó: Retrofit
 * rechazaba esa baseUrl con el error técnico "baseUrl must end in /".
 * Ahora la URL del servidor se valida ANTES de llegar a Retrofit y se
 * rechaza cualquier enlace de video con un mensaje claro en español.
 */
object ApiClient {

    /**
     * Mensaje que se muestra cuando el usuario pegó un enlace de video
     * (YouTube) donde va la URL del servidor.
     */
    const val VIDEO_URL_MESSAGE =
        "Esa es la dirección del video, no del servidor. El enlace de YouTube va en Importar. " +
            "Aquí va la dirección del servidor en Render, por ejemplo https://viralcut-ai.onrender.com"

    /**
     * Valida una URL de servidor. Devuelve null si es válida, o el mensaje
     * de error en español que debe mostrar la UI si no lo es.
     *
     * Una URL de servidor válida es SOLO un dominio base: esquema
     * http(s) + host + puerto opcional + "/" opcional. Cualquier ruta,
     * query o fragmento la invalida: eso es un enlace a un recurso
     * concreto (un video, una página), no la dirección de un servidor.
     */
    fun validateServerUrl(raw: String): String? {
        val url = raw.trim()
        if (url.isBlank()) return null // vacío = no configurado; lo gestiona la UI
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            return "La URL del servidor debe empezar por http:// o https://"
        }
        val lower = url.lowercase()
        // Enlace de video: YouTube en cualquiera de sus formas, o cualquier
        // URL con ruta de video (/live/, /watch) o parámetros (?si=, ?v=).
        val host = try {
            URI(url).host?.lowercase().orEmpty()
        } catch (_: Exception) {
            ""
        }
        val isYoutubeHost = host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "youtu.be" || host.endsWith(".youtu.be") ||
            host.contains("youtube") || host.contains("youtu.be")
        if (isYoutubeHost || lower.contains("/live/") || lower.contains("/watch") ||
            lower.contains("?si=") || lower.contains("?v=") || lower.contains("&v=")
        ) {
            return VIDEO_URL_MESSAGE
        }
        val uri = try {
            URI(url)
        } catch (_: Exception) {
            return "Esa dirección del servidor no es válida. Revisa que sea como https://viralcut-ai.onrender.com"
        }
        if (uri.host.isNullOrBlank()) {
            return "Esa dirección del servidor no es válida. Revisa que sea como https://viralcut-ai.onrender.com"
        }
        // Cualquier ruta, query o fragmento: es un enlace a un recurso, no un servidor.
        val path = uri.path.orEmpty()
        if (path.isNotEmpty() && path != "/") return VIDEO_URL_MESSAGE
        if (!uri.query.isNullOrBlank() || !uri.fragment.isNullOrBlank()) return VIDEO_URL_MESSAGE
        return null
    }

    /**
     * Traduce un error técnico a un mensaje claro para el usuario. El error
     * de Retrofit "baseUrl must end in /" aparece cuando la URL guardada
     * era en realidad un enlace de video; nunca debe llegar a la pantalla.
     */
    fun userFriendlyMessage(e: Throwable): String {
        val message = e.message.orEmpty()
        if (message.contains("baseUrl", ignoreCase = true)) return VIDEO_URL_MESSAGE
        if (message.contains("youtube", ignoreCase = true)) return VIDEO_URL_MESSAGE
        if (message.isNotBlank()) return message
        return "No se pudo completar. Revisa la URL del servidor en Ajustes."
    }

    fun create(settings: AppSettings): ViralCutApi? {
        val baseUrl = settings.serverUrl.trim().takeIf { it.isNotBlank() } ?: return null
        validateServerUrl(baseUrl)?.let { error ->
            throw IllegalArgumentException(error)
        }
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val builder = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(300, TimeUnit.SECONDS) // subidas de video grandes
        if (settings.basicAuthUser.isNotBlank()) {
            val credential = Credentials.basic(settings.basicAuthUser, settings.basicAuthPass)
            builder.addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("Authorization", credential)
                        .build()
                )
            }
        }
        // Sin interceptor de logging en producción: no registrar cuerpos.
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(builder.build())
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ViralCutApi::class.java)
    }
}
