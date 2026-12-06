package com.elmasviralrd.viralcutai.data

import okhttp3.Credentials
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Construye el cliente Retrofit contra la URL configurada por el usuario.
 * Sin URL no hay cliente: la UI debe mostrar el estado "servidor no
 * configurado" en vez de intentar nada. Las claves de API NUNCA van en el
 * APK: el servidor guarda su OPENAI_API_KEY; la app solo habla con el
 * servidor, con Basic auth opcional si el despliegue la exige.
 */
object ApiClient {

    fun create(settings: AppSettings): ViralCutApi? {
        val baseUrl = settings.serverUrl.takeIf { it.isNotBlank() } ?: return null
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        require(normalized.startsWith("https://") || normalized.startsWith("http://")) {
            "La URL del servidor debe empezar por http:// o https://"
        }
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
