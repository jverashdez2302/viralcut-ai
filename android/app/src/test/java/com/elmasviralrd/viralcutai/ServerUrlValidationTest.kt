package com.elmasviralrd.viralcutai

import com.elmasviralrd.viralcutai.data.ApiClient
import com.elmasviralrd.viralcutai.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Regresión del bug reportado por Juan el 6 dic 2026 (captura 03:03 AST):
 * pegó el enlace del live de YouTube en el campo "URL del servidor" y el
 * Modo automático falló con el error técnico de Retrofit
 * "baseUrl must end in /: https://www.youtube.com/live/Dxi1CRQMQZo?si=...".
 * La URL del servidor debe validarse ANTES de llegar a Retrofit y el error
 * debe ser un mensaje claro en español, nunca el de Retrofit.
 */
class ServerUrlValidationTest {

    private val bugUrl =
        "https://www.youtube.com/live/Dxi1CRQMQZo?si=RgAWUK3G3c_x3n4b"

    @Test
    fun `bug reportado - enlace del live de YouTube se rechaza con mensaje claro`() {
        val error = ApiClient.validateServerUrl(bugUrl)
        assertNotNull("El enlace de YouTube debe rechazarse como URL de servidor", error)
        assertEquals(ApiClient.VIDEO_URL_MESSAGE, error)
    }

    @Test
    fun `bug reportado - ApiClient create con el enlace del live no llega a Retrofit`() {
        try {
            ApiClient.create(AppSettings(serverUrl = bugUrl))
            fail("create() debía lanzar IllegalArgumentException con el mensaje claro")
        } catch (e: IllegalArgumentException) {
            assertEquals(ApiClient.VIDEO_URL_MESSAGE, e.message)
            assertTrue("El mensaje no debe ser el técnico de Retrofit", !e.message!!.contains("baseUrl"))
        }
    }

    @Test
    fun `bug reportado - enlace con barra final tras la query tambien se rechaza`() {
        // Así aparecía en la captura: "...?si=RgAWUK3G3c_x3n4b/"
        val error = ApiClient.validateServerUrl("$bugUrl/")
        assertEquals(ApiClient.VIDEO_URL_MESSAGE, error)
    }

    @Test
    fun `enlace corto youtu be se rechaza`() {
        assertEquals(
            ApiClient.VIDEO_URL_MESSAGE,
            ApiClient.validateServerUrl("https://youtu.be/Dxi1CRQMQZo")
        )
    }

    @Test
    fun `enlace watch de YouTube se rechaza`() {
        assertEquals(
            ApiClient.VIDEO_URL_MESSAGE,
            ApiClient.validateServerUrl("https://www.youtube.com/watch?v=Dxi1CRQMQZo")
        )
    }

    @Test
    fun `cualquier URL con ruta o query se rechaza`() {
        assertNotNull(ApiClient.validateServerUrl("https://viralcut-ai.onrender.com/api/health"))
        assertNotNull(ApiClient.validateServerUrl("https://example.com/?foo=bar"))
    }

    @Test
    fun `URL sin esquema se rechaza`() {
        assertNotNull(ApiClient.validateServerUrl("viralcut-ai.onrender.com"))
    }

    @Test
    fun `URL valida del servidor en Render crea el cliente`() {
        assertNull(ApiClient.validateServerUrl("https://viralcut-ai.onrender.com"))
        assertNotNull(ApiClient.create(AppSettings(serverUrl = "https://viralcut-ai.onrender.com")))
    }

    @Test
    fun `URL valida con barra final crea el cliente`() {
        assertNull(ApiClient.validateServerUrl("https://viralcut-ai.onrender.com/"))
        assertNotNull(ApiClient.create(AppSettings(serverUrl = "https://viralcut-ai.onrender.com/")))
    }

    @Test
    fun `URL local con puerto crea el cliente`() {
        assertNull(ApiClient.validateServerUrl("http://192.168.1.5:3000"))
        assertNotNull(ApiClient.create(AppSettings(serverUrl = "http://192.168.1.5:3000")))
    }

    @Test
    fun `URL vacia no crea cliente pero tampoco lanza`() {
        assertNull(ApiClient.validateServerUrl(""))
        assertNull(ApiClient.create(AppSettings(serverUrl = "")))
    }

    @Test
    fun `error tecnico de Retrofit se traduce al mensaje claro`() {
        val retro = IllegalArgumentException(
            "baseUrl must end in /: https://www.youtube.com/live/Dxi1CRQMQZo?si=RgAWUK3G3c_x3n4b/"
        )
        assertEquals(ApiClient.VIDEO_URL_MESSAGE, ApiClient.userFriendlyMessage(retro))
    }
}
