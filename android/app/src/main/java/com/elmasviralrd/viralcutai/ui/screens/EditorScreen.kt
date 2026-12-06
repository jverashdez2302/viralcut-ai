package com.elmasviralrd.viralcutai.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.navigation.NavController
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.elmasviralrd.viralcutai.AppViewModel
import com.elmasviralrd.viralcutai.domain.AspectRatio
import com.elmasviralrd.viralcutai.domain.ExportResolution
import com.elmasviralrd.viralcutai.domain.ScoreMath
import com.elmasviralrd.viralcutai.domain.SocialCopyBuilder
import com.elmasviralrd.viralcutai.media.ExportCapabilities
import com.elmasviralrd.viralcutai.media.ExportWorker
import com.elmasviralrd.viralcutai.media.SilenceDetector
import com.elmasviralrd.viralcutai.ui.components.ScoreBreakdownBar
import com.elmasviralrd.viralcutai.ui.components.SectionTitle
import okhttp3.Credentials

/**
 * Editor profesional integrado.
 * - Vista previa con ExoPlayer (video local o clip renderizado en el servidor).
 *   En producción /media exige Basic auth (server.js: authRequired va antes
 *   del estático), así que el reproductor envía las credenciales de Ajustes;
 *   sin esto los clips renderizados no se reproducirían (401).
 * - Línea de tiempo: inicio/fin del clip (3–120 s, sin cortar frases: los
 *   límites del servidor ya están ajustados a palabras).
 * - Unir: varios tramos del mismo video en un solo clip (exportación local).
 * - Quitar silencios: analiza el audio en el teléfono y conserva solo los
 *   tramos con voz (exportación local).
 * - Marca "@ElMásViralRD" opcional centrada al 50% (exportación local).
 * - Velocidad 1.2x opcional, subtítulos sí/no, aspecto y resolución.
 * - Narración con IA (texto a voz): el servidor la mezcla al renderizar
 *   (OpenAI TTS o Piper local, según el modo del servidor).
 * - Render en servidor (usa POST /clips/:clipId/render) o exportación local
 *   en segundo plano (Media3 Transformer → galería).
 * - El render del servidor es SIEMPRE 9:16 1080p 30 fps y un solo tramo:
 *   el aspecto, la resolución, la unión, los silencios y la marca solo
 *   aplican a la exportación local. La UI lo dice así para no prometer
 *   algo que el servidor no hace.
 * - Subtítulos palabra por palabra: el backend actual NO expone los word
 *   timestamps en la API, así que la edición fina de subtítulos es manual
 *   hasta que el servidor los exponga; el render del servidor ya incrusta
 *   subtítulos karaoke en el MP4.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(viewModel: AppViewModel, navController: NavController) {
    val clip by viewModel.selectedClip.collectAsState()
    val localUri by viewModel.localVideoUri.collectAsState()
    val localName by viewModel.localVideoName.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val isWorking by viewModel.isWorking.collectAsState()
    val jobError by viewModel.jobError.collectAsState()
    val currentJob by viewModel.currentJob.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var startSeconds by remember(clip) { mutableStateOf(clip?.startSeconds ?: 0.0) }
    var endSeconds by remember(clip) { mutableStateOf(clip?.endSeconds ?: 30.0) }
    var title by remember(clip) { mutableStateOf(clip?.title ?: "") }
    var subtitlesOn by remember { mutableStateOf(true) }
    var aspect by remember(settings.defaultAspect) { mutableStateOf(AspectRatio.from(settings.defaultAspect)) }
    var resolution by remember { mutableStateOf(ExportResolution.FULL_HD_1080) }
    var speed12 by remember(settings.speed12) { mutableStateOf(settings.speed12) }
    var removeSilence by remember { mutableStateOf(false) }
    var watermarkOn by remember { mutableStateOf(false) }
    var segments by remember(localUri, clip?.id) { mutableStateOf<List<Pair<Double, Double>>>(emptyList()) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var videoDurationMs by remember { mutableStateOf(0L) }

    // Narración con IA (texto a voz) — solo para el render del servidor.
    var voiceoverText by remember { mutableStateOf("") }
    var voice by remember { mutableStateOf("alloy") }
    var voiceSpeed by remember { mutableStateOf(1.0f) }
    var audioMode by remember { mutableStateOf("mix") }

    // Fuente de video: local si hay, si no el clip renderizado en el servidor.
    val playUri: Uri? = localUri ?: clip?.videoUrl?.let { path ->
        val base = settings.serverUrl.trimEnd('/')
        if (base.isBlank()) null else Uri.parse(base + path)
    }

    // En producción /media está detrás de Basic auth: el reproductor debe
    // enviar las credenciales o el clip renderizado devuelve 401.
    val dataSourceFactory = remember(settings.basicAuthUser, settings.basicAuthPass) {
        val httpFactory = DefaultHttpDataSource.Factory()
        if (settings.basicAuthUser.isNotBlank()) {
            httpFactory.setDefaultRequestProperties(
                mapOf("Authorization" to Credentials.basic(settings.basicAuthUser, settings.basicAuthPass))
            )
        }
        DefaultDataSource.Factory(context, httpFactory)
    }

    val player = remember(playUri, dataSourceFactory) {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build().apply {
                playUri?.let { setMediaItem(MediaItem.fromUri(it)) }
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_READY) videoDurationMs = duration.coerceAtLeast(0L)
                    }
                })
                prepare()
            }
    }
    DisposableEffect(player) { onDispose { player.release() } }

    // Resolución máxima real que el codificador del dispositivo declara.
    val maxSupportedEdge = remember { ExportCapabilities.maxSupportedLongEdge() }
    val sourceDims = remember(localUri) {
        localUri?.let { ExportCapabilities.sourceDimensions(context, it) }
    }
    val sourceFps = remember(localUri) {
        localUri?.let { ExportCapabilities.sourceFrameRate(context, it) }
    }

    val maxSeconds = if (videoDurationMs > 0) videoDurationMs / 1000.0 else (clip?.endSeconds ?: 60.0)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Editor de video") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Atrás")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (playUri != null) {
                AndroidView(
                    factory = { ctx -> PlayerView(ctx).apply { this.player = player } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                )
            } else {
                Text(
                    "Sin video para previsualizar. Elige un video local o un clip detectado por la IA.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (clip != null) {
                SectionTitle(clip!!.title)
                Text("Potencial viral: ${clip!!.score} — ${clip!!.level.label}")
                ScoreBreakdownBar(clip!!)
            } else if (localName != null) {
                Text("Editando en local: $localName", fontWeight = FontWeight.Bold)
                Text(
                    "Modo sin conexión: recortar, unir, quitar silencios, marca y exportar funcionan sin servidor. " +
                        "La detección de clips con IA necesita el servidor.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (sourceDims != null) {
                    Text(
                        "Fuente: ${sourceDims.first}x${sourceDims.second}" +
                            (sourceFps?.let { " · ${it.toInt()} fps" } ?: "") +
                            " — la exportación conserva el FPS de la fuente (30 o 60 fps).",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SectionTitle("Línea de tiempo")
            Text("Inicio: ${ScoreMath.formatDuration(startSeconds)}")
            Slider(
                value = startSeconds.toFloat(),
                onValueChange = { startSeconds = it.toDouble().coerceAtMost(endSeconds - 3.0) },
                valueRange = 0f..maxSeconds.toFloat()
            )
            Text("Fin: ${ScoreMath.formatDuration(endSeconds)}")
            Slider(
                value = endSeconds.toFloat(),
                onValueChange = { endSeconds = it.toDouble().coerceAtLeast(startSeconds + 3.0) },
                valueRange = 0f..maxSeconds.toFloat()
            )
            Text(
                "Duración: ${ScoreMath.formatDuration(endSeconds - startSeconds)} (entre 3 s y 120 s)",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (localUri != null) {
                SectionTitle("Unir tramos (exportación local)")
                OutlinedButton(
                    onClick = {
                        val range = startSeconds to endSeconds
                        if (range !in segments && segments.size < 6) segments = segments + range
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("＋ Añadir este tramo a la unión (máx. 6)") }
                if (segments.isEmpty()) {
                    Text(
                        "Sin tramos añadidos: se exporta el tramo de arriba. Añade hasta 6 tramos y se unen en un solo video, en orden.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    segments.forEachIndexed { index, range ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Tramo ${index + 1}: ${ScoreMath.formatDuration(range.first)}–${ScoreMath.formatDuration(range.second)}",
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { segments = segments - range }) {
                                Icon(Icons.Default.Delete, contentDescription = "Quitar tramo")
                            }
                        }
                    }
                    val total = segments.sumOf { it.second - it.first }
                    Text(
                        "Total unido: ${ScoreMath.formatDuration(total)} (entre 3 s y 120 s). La unión solo funciona en exportación local: el render del servidor es un solo tramo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Título del clip") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Subtítulos", modifier = Modifier.weight(1f))
                Switch(checked = subtitlesOn, onCheckedChange = { subtitlesOn = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Velocidad 1.2x", modifier = Modifier.weight(1f))
                Switch(checked = speed12, onCheckedChange = { speed12 = it })
            }
            if (localUri != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Quitar silencios")
                        Text(
                            "Analiza el audio en el teléfono y conserva solo los tramos con voz.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = removeSilence, onCheckedChange = { removeSilence = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Marca @ElMásViralRD")
                        Text(
                            "Marca centrada al 50% de opacidad. Opcional, nunca obligatoria; solo en exportación local.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = watermarkOn, onCheckedChange = { watermarkOn = it })
                }
            }
            Text(
                "Los subtítulos palabra por palabra del servidor aún no se pueden editar aquí: " +
                    "la API actual no expone los word timestamps. El render del servidor incrusta subtítulos karaoke.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SectionTitle("Relación de aspecto")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AspectRatio.entries.forEach { option ->
                    FilterChip(
                        selected = aspect == option,
                        onClick = { aspect = option },
                        label = { Text(option.value) }
                    )
                }
            }
            Text(
                "El aspecto elegido aplica a la exportación local. El render del servidor es siempre 9:16 (1080x1920).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SectionTitle("Resolución de exportación")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportResolution.entries.forEach { option ->
                    val supported = !option.requiresCapabilityCheck || option.longEdgePx <= maxSupportedEdge
                    FilterChip(
                        selected = resolution == option,
                        onClick = { resolution = option },
                        enabled = supported,
                        label = { Text(option.label) }
                    )
                }
            }
            Text(
                "2K/4K solo si el codificador de este dispositivo lo permite (máx. declarado: ${maxSupportedEdge}p). " +
                    "No se aumenta la resolución de forma artificial: si la fuente es 720p, exportar a 1080p no añade detalle real. " +
                    "FPS: se conserva el de la fuente (30 o 60 fps) en exportación local; el render del servidor fija 30 fps.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (clip != null) {
                SectionTitle("Narración con IA (texto a voz)")
                OutlinedTextField(
                    value = voiceoverText,
                    onValueChange = { voiceoverText = it },
                    label = { Text("Texto de la narración (opcional)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4
                )
                Text(
                    "El servidor mezcla la narración sobre el audio original (mezcla) o en su lugar (reemplazo). " +
                        if (currentJob?.aiMode == "local") "Modo local: el servidor usa su voz Piper (la voz elegida no aplica)." else "Voz OpenAI TTS; en modo local el servidor usa su voz Piper.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("alloy", "echo", "fable", "onyx", "nova", "shimmer").forEach { v ->
                        FilterChip(
                            selected = voice == v,
                            onClick = { voice = v },
                            label = { Text(v) }
                        )
                    }
                }
                Text("Velocidad de la voz: ${"%.2f".format(voiceSpeed)}x (0.75–1.25)")
                Slider(
                    value = voiceSpeed,
                    onValueChange = { voiceSpeed = it },
                    valueRange = 0.75f..1.25f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = audioMode == "mix",
                        onClick = { audioMode = "mix" },
                        label = { Text("Mezclar con el audio") }
                    )
                    FilterChip(
                        selected = audioMode == "replace",
                        onClick = { audioMode = "replace" },
                        label = { Text("Reemplazar el audio") }
                    )
                }
                Button(
                    onClick = {
                        viewModel.renderSelectedClip(
                            startSeconds, endSeconds, title, subtitlesOn,
                            voiceoverText = voiceoverText.takeIf { it.isNotBlank() },
                            voice = voice,
                            voiceSpeed = voiceSpeed.toDouble(),
                            audioMode = audioMode
                        )
                    },
                    enabled = !isWorking,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Renderizar en el servidor") }
                Text(
                    "El render del servidor es siempre 9:16 1080p 30 fps, un solo tramo y sin marca: el aspecto, la resolución, la unión, los silencios y la marca de arriba solo aplican a la exportación local.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (localUri != null) {
                Button(
                    onClick = {
                        val unionSegments = segments.ifEmpty { null }
                        val request = OneTimeWorkRequestBuilder<ExportWorker>()
                            .setInputData(
                                workDataOf(
                                    ExportWorker.KEY_INPUT_URI to localUri.toString(),
                                    ExportWorker.KEY_TITLE to title.ifBlank { "clip" },
                                    ExportWorker.KEY_START_MS to (startSeconds * 1000).toLong(),
                                    ExportWorker.KEY_END_MS to (endSeconds * 1000).toLong(),
                                    ExportWorker.KEY_ASPECT to aspect.value,
                                    ExportWorker.KEY_RESOLUTION to resolution.label,
                                    ExportWorker.KEY_SPEED_12 to speed12,
                                    ExportWorker.KEY_SEGMENTS to (unionSegments?.let {
                                        ExportWorker.encodeSegments(
                                            it.map { (s, e) -> SilenceDetector.Segment((s * 1000).toLong(), (e * 1000).toLong()) }
                                        )
                                    } ?: ""),
                                    ExportWorker.KEY_REMOVE_SILENCE to removeSilence,
                                    ExportWorker.KEY_WATERMARK to watermarkOn
                                )
                            )
                            .build()
                        WorkManager.getInstance(context).enqueue(request)
                        exportMessage = "Exportación en curso en segundo plano. El video se guardará en la galería (Movies/ViralCut AI)."
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Exportar en local (galería)") }
            }
            if (exportMessage != null) Text(exportMessage!!, color = MaterialTheme.colorScheme.primary)
            if (jobError != null) Text(jobError!!, color = MaterialTheme.colorScheme.error)

            if (clip != null) {
                val copy = SocialCopyBuilder.build(clip!!)
                SectionTitle("Textos para redes (del servidor, sin inventar)")
                Text("Títulos sugeridos:", fontWeight = FontWeight.Bold)
                copy.titles.forEach { Text("• $it") }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Gancho: ${copy.hook.ifBlank { "—" }}")
                Text("Título para YouTube Shorts: ${copy.youtubeShortsTitle}")
                Text("Texto de portada: ${copy.coverText}")
                Spacer(modifier = Modifier.height(8.dp))
                Text("Facebook:", fontWeight = FontWeight.Bold)
                Text(copy.facebookDescription)
                OutlinedButton(
                    onClick = { clipboard.setText(AnnotatedString(copy.facebookDescription)) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Copiar descripción de Facebook") }
                Spacer(modifier = Modifier.height(8.dp))
                Text("TikTok:", fontWeight = FontWeight.Bold)
                Text(copy.tiktokDescription)
                OutlinedButton(
                    onClick = { clipboard.setText(AnnotatedString(copy.tiktokDescription)) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Copiar descripción de TikTok") }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Hashtags (${copy.hashtags.size}/5 máx.): ${copy.hashtags.joinToString(" ")}")
                Text("Comentario sugerido: ${copy.engagementComment}")
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val shareText = buildString {
                            append(copy.facebookDescription)
                            append("\n\nTikTok:\n").append(copy.tiktokDescription)
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(intent, "Compartir textos"))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Compartir textos") }
            }
        }
    }
}
