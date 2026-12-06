package com.elmasviralrd.viralcutai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elmasviralrd.viralcutai.data.ServerState
import com.elmasviralrd.viralcutai.domain.ClipDurationOption
import com.elmasviralrd.viralcutai.domain.ScoreMath
import com.elmasviralrd.viralcutai.domain.ViralClip
import com.elmasviralrd.viralcutai.ui.theme.ElectricBlue
import com.elmasviralrd.viralcutai.ui.theme.ElectricViolet
import com.elmasviralrd.viralcutai.ui.theme.ViralError
import com.elmasviralrd.viralcutai.ui.theme.ViralMuted
import com.elmasviralrd.viralcutai.ui.theme.ViralSuccess
import com.elmasviralrd.viralcutai.ui.theme.ViralWarning

@Composable
fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(vertical = 8.dp)
    )
}

@Composable
fun ServerStatusCard(state: ServerState, onConfigure: () -> Unit) {
    when (state) {
        is ServerState.NotConfigured -> StatusBox(
            title = "Servidor no configurado",
            body = "Configura la URL del servidor ViralCut AI en Ajustes para detectar clips con IA. Sin servidor no hay análisis: la app nunca inventa clips ni puntajes.",
            color = ViralWarning,
            actionLabel = "Ir a Ajustes",
            onAction = onConfigure
        )
        is ServerState.Checking -> StatusBox(
            title = "Comprobando servidor…",
            body = "Verificando que el servidor ViralCut AI responde.",
            color = ElectricBlue,
            actionLabel = null,
            onAction = null
        )
        is ServerState.Unreachable -> StatusBox(
            title = "No se pudo conectar con el servidor",
            body = state.message,
            color = ViralError,
            actionLabel = "Reintentar / Ajustes",
            onAction = onConfigure
        )
        is ServerState.Ready -> {
            val h = state.health
            val modeText = when {
                h.aiMode == "openai" -> "IA: OpenAI (Whisper + GPT-4o-mini)"
                h.localMode && h.localWhisperConfigured -> "IA: modo local gratuito (Whisper en el servidor)"
                h.localMode -> "IA: modo local, pero Whisper no está listo en el servidor"
                else -> "IA: sin configurar en el servidor"
            }
            // Guía de modelos: qué falta en el servidor para que la IA
            // funcione de verdad. Los modelos (Whisper/Piper) se descargan
            // en el servidor, no en el teléfono; la app solo avisa.
            val modelGuidance = when {
                h.aiMode == "openai" -> null
                h.localMode && !h.localWhisperConfigured ->
                    "Falta el modelo Whisper en el servidor" +
                        (h.localWhisperError?.let { ": $it" } ?: "") +
                        ". El operador debe descargar el modelo (ver DEPLOY.md del repo) o configurar OPENAI_API_KEY con facturación."
                h.localMode && !h.localTtsConfigured ->
                    "Nota: la narración local (Piper) no está lista en el servidor; el texto a voz usará la voz local solo cuando el modelo esté descargado."
                !h.aiConfigured ->
                    "El servidor no tiene IA configurada: necesita OPENAI_API_KEY con facturación o Whisper local listo para analizar videos."
                else -> null
            }
            val body = buildString {
                append("$modeText · FFmpeg: ${if (h.ffmpegConfigured) "listo" else "NO disponible"} · YouTube: ${if (h.youtubeImporterConfigured) "listo" else "no disponible"}")
                if (modelGuidance != null) append("\n").append(modelGuidance)
            }
            StatusBox(
                title = "Servidor conectado",
                body = body,
                color = ViralSuccess,
                actionLabel = null,
                onAction = null
            )
        }
    }
}

@Composable
private fun StatusBox(title: String, body: String, color: Color, actionLabel: String?, onAction: (() -> Unit)?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(10.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(color)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(title, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(body, color = ViralMuted, fontSize = 13.sp)
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(8.dp))
                androidx.compose.material3.TextButton(onClick = onAction) {
                    Text(actionLabel, color = ElectricViolet)
                }
            }
        }
    }
}

@Composable
fun ScoreBadge(score: Int) {
    val level = ScoreMath.classify(score)
    val color = when (level) {
        ScoreMath.Level.EXCEPTIONAL -> ViralSuccess
        ScoreMath.Level.HIGH -> ElectricBlue
        ScoreMath.Level.GOOD -> ElectricViolet
        ScoreMath.Level.MODERATE -> ViralWarning
        ScoreMath.Level.LOW -> ViralMuted
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "$score",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(level.label, fontSize = 11.sp, color = ViralMuted)
    }
}

@Composable
fun ScoreBreakdownBar(clip: ViralClip) {
    val b = clip.breakdown
    val parts = listOf(
        "Gancho" to (b.hook to ScoreMath.MAX_HOOK),
        "Retención" to (b.retention to ScoreMath.MAX_RETENTION),
        "Emocional" to (b.emotion to ScoreMath.MAX_EMOTION),
        "Sorpresa" to (b.surprise to ScoreMath.MAX_SURPRISE),
        "Interacción" to (b.interaction to ScoreMath.MAX_INTERACTION),
        "Claridad" to (b.clarity to ScoreMath.MAX_CLARITY)
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        parts.forEach { (label, valueMax) ->
            val (value, max) = valueMax
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontSize = 12.sp, modifier = Modifier.width(90.dp), color = ViralMuted)
                LinearProgressIndicator(
                    progress = { value.toFloat() / max },
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = ElectricViolet,
                    trackColor = MaterialTheme.colorScheme.surface
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("$value/$max", fontSize = 12.sp)
            }
        }
        if (clip.scoreIsEstimate) {
            Text(
                "Desglose estimado: el servidor no devolvió el detalle por componente.",
                fontSize = 11.sp,
                color = ViralWarning
            )
        }
        Text(
            "La puntuación es una estimación editorial, no una garantía de viralidad.",
            fontSize = 11.sp,
            color = ViralMuted
        )
    }
}

@Composable
fun ClipCard(
    clip: ViralClip,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onExport: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(modifier = Modifier.padding(16.dp)) {
            ScoreBadge(clip.score)
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(clip.title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "${ScoreMath.formatDuration(clip.duration)} · ${clip.startSeconds.toInt()}s–${clip.endSeconds.toInt()}s · ${clip.platform}",
                    fontSize = 12.sp,
                    color = ViralMuted
                )
                if (clip.reason.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(clip.reason, fontSize = 13.sp)
                }
                if (clip.shoutOnly) {
                    Text(
                        "Aviso: posible clip de solo gritos — revisar el contexto antes de publicar.",
                        fontSize = 12.sp,
                        color = ViralWarning
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.OutlinedButton(onClick = onPlay) { Text("Reproducir") }
                    androidx.compose.material3.OutlinedButton(onClick = onEdit) { Text("Editar") }
                    androidx.compose.material3.Button(onClick = onExport) { Text("Exportar") }
                }
            }
        }
    }
}

@Composable
fun EmptyState(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = ViralMuted)
    }
}

/**
 * Selector de duración de los clips con el mapeo al backend visible.
 *
 * El backend solo acepta 30/60/90/auto, así que cada opción muestra qué
 * valor se envía de verdad (ver ClipDurationOption): nunca se promete
 * una duración que el servidor no genera. En Personalizada se piden los
 * segundos y se muestra el valor más cercano que se enviará.
 */
@Composable
fun DurationPicker(
    selectedId: String,
    customSeconds: Int,
    onSelect: (option: ClipDurationOption, customSeconds: Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ClipDurationOption.entries.forEach { option ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                androidx.compose.material3.RadioButton(
                    selected = selectedId == option.id,
                    onClick = { onSelect(option, customSeconds) }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(option.label)
                    val note = if (option == ClipDurationOption.CUSTOM && selectedId == option.id) {
                        val backend = ClipDurationOption.nearestBackendValue(customSeconds)
                        "Se enviará al servidor: $backend s (el valor más cercano)" +
                            if (customSeconds > 120) " — más de 120 s no es posible: el render del servidor no pasa de 120 s." else ""
                    } else {
                        option.mappingNote
                    }
                    if (!note.isNullOrBlank()) {
                        Text(
                            note,
                            fontSize = 12.sp,
                            color = ViralMuted
                        )
                    }
                }
            }
            if (option == ClipDurationOption.CUSTOM && selectedId == option.id) {
                androidx.compose.material3.OutlinedTextField(
                    value = customSeconds.toString(),
                    onValueChange = { raw ->
                        val seconds = raw.filter { it.isDigit() }.take(3).toIntOrNull() ?: customSeconds
                        onSelect(option, seconds.coerceIn(3, 180))
                    },
                    label = { Text("Segundos (3–180)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 48.dp, bottom = 8.dp),
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                    )
                )
            }
        }
    }
}
