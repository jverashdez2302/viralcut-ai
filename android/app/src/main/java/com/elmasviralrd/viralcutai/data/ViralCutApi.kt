package com.elmasviralrd.viralcutai.data

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Streaming
import retrofit2.http.Url

/**
 * Cliente Retrofit del backend ViralCut AI (server.js).
 * Endpoints reales; no existe ningún endpoint de Live Radar en el servidor:
 * el monitoreo en vivo NO se puede hacer hoy desde la app y la pantalla de
 * Clipping en vivo lo dice así, ofreciendo importar la grabación.
 */
interface ViralCutApi {

    @GET("api/health")
    suspend fun health(): HealthResponse

    @Multipart
    @POST("api/jobs/upload")
    suspend fun uploadJob(
        @Part video: MultipartBody.Part,
        @Part("clipDuration") clipDuration: RequestBody,
        @Part("mode") mode: RequestBody? = null
    ): JobCreatedResponse

    @POST("api/jobs/youtube")
    suspend fun youtubeJob(@Body body: YoutubeJobRequest): JobCreatedResponse

    @GET("api/jobs/{jobId}")
    suspend fun getJob(@Path("jobId") jobId: String): JobResponse

    @POST("api/jobs/{jobId}/cancel")
    suspend fun cancelJob(@Path("jobId") jobId: String): CancelResponse

    @POST("api/jobs/{jobId}/clips/{clipId}/render")
    suspend fun renderClip(
        @Path("jobId") jobId: String,
        @Path("clipId") clipId: String,
        @Body body: RenderRequest
    ): RenderResponse

    @Streaming
    @POST("api/jobs/{jobId}/export")
    suspend fun exportClips(
        @Path("jobId") jobId: String,
        @Body body: ExportRequest
    ): ResponseBody

    /**
     * Descarga un archivo servido por el backend (p. ej. "/media/<clip>.mp4").
     * Usa el mismo cliente Retrofit —y por tanto el mismo Basic auth— que
     * el resto de llamadas: en producción /media está detrás de authRequired
     * (server.js), así que descargarlo sin credenciales daría 401. La
     * vista previa de ExoPlayer usa la misma autenticación (ver EditorScreen).
     */
    @Streaming
    @GET
    suspend fun downloadMedia(@Url url: String): ResponseBody
}
