package com.elmasviralrd.viralcutai

import com.elmasviralrd.viralcutai.data.JobResponse
import com.elmasviralrd.viralcutai.domain.ScoreMath
import com.elmasviralrd.viralcutai.domain.SocialCopyBuilder
import com.elmasviralrd.viralcutai.domain.toDomain
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas de mapeo contra el JSON REAL que devuelve publicJob(job) en
 * server.js. Si el backend cambia el formato, estas pruebas fallan primero
 * y avisan antes que los usuarios.
 */
class ApiMappingTest {

    private val gson = Gson()

    // Respuesta real de GET /api/jobs/:jobId (campos de publicJob en server.js).
    private val sampleJobJson = """
        {
          "id": "job-123",
          "status": "completed",
          "progress": 100,
          "message": "3 momentos detectados (modo local gratuito). Renderiza cada clip cuando lo revises.",
          "error": null,
          "metadata": {"duration": 3600.0, "size": 123456789, "width": 1920, "height": 1080, "hasAudio": true},
          "clipDuration": "60",
          "aiMode": "local",
          "sourceName": "live.mp4",
          "clips": [
            {
              "id": "clip-1",
              "start": 100.5,
              "end": 160.5,
              "title": "Una confesión inesperada",
              "description": "Revelación en medio de la conversación.",
              "hook": "No vas a creer lo que dijo.",
              "platform": "Instagram Reels",
              "hashtags": ["#LaCasaDeAlofoke3", "#Alofoke", "#ElMásViralRD", "#RepublicaDominicana", "#Reels", "#Extra"],
              "scoreBreakdown": {"hook": 22, "retention": 20, "emotion": 16, "surprise": 12, "interaction": 8, "clarity": 4},
              "score": 82,
              "reason": "Confesión con giro emocional fuerte.",
              "shoutOnly": false,
              "video": null,
              "rendered": false
            },
            {
              "id": "clip-2",
              "start": 500.0,
              "end": 530.0,
              "title": "Momento sin desglose",
              "description": "",
              "hook": "",
              "platform": "TikTok",
              "hashtags": [],
              "scoreBreakdown": null,
              "score": 55,
              "reason": "",
              "shoutOnly": false,
              "video": null,
              "rendered": false
            }
          ],
          "createdAt": "2026-12-06T01:00:00.000Z",
          "updatedAt": "2026-12-06T01:05:00.000Z"
        }
    """.trimIndent()

    @Test
    fun `server job JSON parses and maps to domain clips`() {
        val job = gson.fromJson(sampleJobJson, JobResponse::class.java)
        assertEquals("completed", job.status)
        assertTrue(job.isTerminal)
        assertEquals(2, job.clips.size)
        assertEquals(3600.0, job.metadata?.duration ?: 0.0, 0.001)
        assertTrue(job.metadata?.hasAudio == true)
    }

    @Test
    fun `clip score equals the sum of its breakdown`() {
        val job = gson.fromJson(sampleJobJson, JobResponse::class.java)
        val clip = job.clips[0].toDomain()
        assertEquals(82, clip.score)
        assertTrue(ScoreMath.isConsistent(clip.score, clip.breakdown))
        assertEquals(ScoreMath.Level.HIGH, clip.level)
        assertFalse(clip.scoreIsEstimate)
    }

    @Test
    fun `hashtags are capped at 5`() {
        val job = gson.fromJson(sampleJobJson, JobResponse::class.java)
        val clip = job.clips[0].toDomain()
        assertEquals(5, clip.hashtags.size)
        assertFalse(clip.hashtags.contains("#Extra"))
    }

    @Test
    fun `clip without breakdown is marked as estimated, not invented`() {
        val job = gson.fromJson(sampleJobJson, JobResponse::class.java)
        val clip = job.clips[1].toDomain()
        assertEquals(55, clip.score)
        assertTrue(clip.scoreIsEstimate)
        assertEquals(55, ScoreMath.computeScore(clip.breakdown))
    }

    @Test
    fun `social copy uses only server text and caps hashtags at 5`() {
        val job = gson.fromJson(sampleJobJson, JobResponse::class.java)
        val clip = job.clips[0].toDomain()
        val copy = SocialCopyBuilder.build(clip)
        assertTrue(copy.hashtags.size <= 5)
        assertTrue(copy.facebookDescription.contains("Revelación en medio de la conversación."))
        assertTrue(copy.facebookDescription.contains("@ElMásViralRD"))
        assertTrue(copy.titles.contains("Una confesión inesperada"))
        assertTrue(copy.titles.size <= 5)
    }

    @Test
    fun `terminal statuses are completed error cancelled`() {
        val completed = gson.fromJson(sampleJobJson, JobResponse::class.java)
        assertTrue(completed.isTerminal)
        val running = completed.copy(status = "analyzing", progress = 50)
        assertFalse(running.isTerminal)
        val failed = completed.copy(status = "error", error = "falló")
        assertTrue(failed.isTerminal)
    }
}
