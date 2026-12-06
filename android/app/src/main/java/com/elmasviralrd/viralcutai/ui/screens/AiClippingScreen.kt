package com.elmasviralrd.viralcutai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.elmasviralrd.viralcutai.AppViewModel
import com.elmasviralrd.viralcutai.domain.ScoreMath
import com.elmasviralrd.viralcutai.domain.toDomain
import com.elmasviralrd.viralcutai.ui.components.ClipCard
import com.elmasviralrd.viralcutai.ui.components.EmptyState
import com.elmasviralrd.viralcutai.ui.components.ScoreBreakdownBar
import com.elmasviralrd.viralcutai.ui.components.SectionTitle
import com.elmasviralrd.viralcutai.ui.navigation.Routes

/**
 * Clipping con IA: progreso real del trabajo en el servidor (transcripción
 * con Whisper, análisis con GPT-4o-mini o reglas locales, puntuación viral).
 * Si el servidor no está configurado o no responde, se muestra el error real:
 * nunca se muestran clips de ejemplo como si fueran reales.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiClippingScreen(viewModel: AppViewModel, navController: NavController) {
    val job by viewModel.currentJob.collectAsState()
    val isWorking by viewModel.isWorking.collectAsState()
    val jobError by viewModel.jobError.collectAsState()
    val selected by viewModel.selectedClip.collectAsState()
    val autoMode by viewModel.autoModeState.collectAsState()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Clipping con IA") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Atrás")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                // MODO AUTOMÁTICO: pasos reales, sin simular. Cada paso
                // muestra lo que está pasando de verdad en el servidor.
                when (val auto = autoMode) {
                    is AppViewModel.AutoModeState.Analyzing -> {
                        Text("⚡ Modo automático: analizando el video…", fontWeight = FontWeight.Bold)
                        Text(
                            "1/4 Analizar · 2/4 Elegir el mejor clip · 3/4 Renderizar en 9:16 con subtítulos · 4/4 Guardar en la galería",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is AppViewModel.AutoModeState.Rendering -> {
                        Text("⚡ Modo automático: renderizando el mejor clip…", fontWeight = FontWeight.Bold)
                        Text("«${auto.clipTitle}» — render 9:16 1080p con subtítulos karaoke en el servidor.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    is AppViewModel.AutoModeState.Exporting -> {
                        Text("⚡ Modo automático: guardando en la galería…", fontWeight = FontWeight.Bold)
                        Text("«${auto.clipTitle}» — descargando el MP4 renderizado a Movies/ViralCut AI.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    is AppViewModel.AutoModeState.Ready -> {
                        Text("⚡ Modo automático: listo", fontWeight = FontWeight.Bold)
                        Text(
                            "Mejor clip: «${auto.clip.title}» — ${auto.clip.score} puntos (${auto.clip.level.label}). " +
                                if (auto.galleryUri != null) "Guardado en la galería (Movies/ViralCut AI)." else "Renderizado en el servidor, pero no se pudo descargar a la galería: ábrelo en el Editor y vuelve a intentarlo.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { viewModel.selectClip(auto.clip); navController.navigate(Routes.EDITOR) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Abrir en el editor (títulos y textos listos)") }
                        if (auto.galleryUri != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    val uri = android.net.Uri.parse(auto.galleryUri)
                                    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "video/mp4"
                                        putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(
                                        android.content.Intent.createChooser(intent, "Compartir clip")
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Compartir el clip") }
                        }
                    }
                    is AppViewModel.AutoModeState.Failed -> {
                        Text("⚡ Modo automático: no se pudo completar", fontWeight = FontWeight.Bold)
                        Text(auto.message, color = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = { viewModel.resetAutoMode() }) { Text("Entendido") }
                    }
                    is AppViewModel.AutoModeState.Idle -> Unit
                }
            }
            item {
                when {
                    job == null && jobError == null -> Text(
                        "Aún no hay ningún trabajo. Importa un video desde la pantalla anterior.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    job != null -> {
                        Text(
                            "Estado: ${job!!.status} — ${job!!.message ?: ""}",
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (job!!.progress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("${job!!.progress}% · Modo IA: ${job!!.aiMode ?: "—"}")
                        job!!.metadata?.let { meta ->
                            Text(
                                "Video: ${ScoreMath.formatDuration(meta.duration)} · ${meta.width}x${meta.height} · audio: ${if (meta.hasAudio) "sí" else "no"}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isWorking) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = { viewModel.cancelCurrentJob() }) {
                                Text("Cancelar")
                            }
                        }
                    }
                }
                if (jobError != null) {
                    Text(jobError!!, color = MaterialTheme.colorScheme.error)
                }
            }
            // Ordenados por puntuación viral real del servidor (mayor a menor).
            // El servidor ya los devuelve ordenados; se reordena aquí por
            // seguridad para que la lista nunca dependa del orden de llegada.
            val clips = job?.clips?.map { it.toDomain() }?.sortedByDescending { it.score }.orEmpty()
            if (job?.status == "completed") {
                item {
                    SectionTitle("${clips.size} clips detectados")
                    Text(
                        "Ordenados por potencial viral. La puntuación es una estimación editorial, no una garantía de viralidad.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(clips) { clip ->
                    ClipCard(
                        clip = clip,
                        onPlay = { viewModel.selectClip(clip); navController.navigate(Routes.EDITOR) },
                        onEdit = { viewModel.selectClip(clip); navController.navigate(Routes.EDITOR) },
                        onExport = { viewModel.selectClip(clip); navController.navigate(Routes.EDITOR) }
                    )
                }
                if (selected != null) {
                    item {
                        SectionTitle("Desglose de «${selected!!.title}»")
                        ScoreBreakdownBar(selected!!)
                        Button(
                            onClick = { navController.navigate(Routes.EDITOR) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Abrir en el editor") }
                    }
                }
            } else if (job?.status == "error") {
                item { EmptyState("El análisis falló: ${job?.error ?: job?.message ?: "error desconocido"}") }
            }
        }
    }
}
