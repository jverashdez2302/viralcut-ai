package com.elmasviralrd.viralcutai.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.elmasviralrd.viralcutai.AppViewModel
import com.elmasviralrd.viralcutai.domain.ClipDurationOption
import com.elmasviralrd.viralcutai.ui.components.DurationPicker
import com.elmasviralrd.viralcutai.ui.components.SectionTitle
import com.elmasviralrd.viralcutai.ui.components.ServerStatusCard
import com.elmasviralrd.viralcutai.ui.navigation.Routes

/**
 * Importar video: local (teléfono / Google Drive mediante el selector del
 * sistema), enlace de YouTube autorizado o enlace directo compatible.
 * Solo contenido propio o autorizado; nunca se descarga ni reutiliza video
 * de Instagram. Sin música añadida por defecto.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(viewModel: AppViewModel, navController: NavController) {
    val settings by viewModel.settings.collectAsState()
    val serverState by viewModel.serverState.collectAsState()
    val isWorking by viewModel.isWorking.collectAsState()
    val jobError by viewModel.jobError.collectAsState()

    var youtubeUrl by remember { mutableStateOf("") }
    var authorized by remember { mutableStateOf(false) }
    var pickedName by remember { mutableStateOf<String?>(null) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }

    // Opción de duración elegida: si es un ajuste viejo sin durationChoice,
    // se deriva del clipDuration guardado (60/90 → Personalizada con esos segundos).
    val durationChoiceId = settings.durationChoice.ifBlank {
        ClipDurationOption.fromLegacyBackend(settings.clipDuration).id
    }
    val customSeconds = if (settings.durationChoice.isBlank()) {
        ClipDurationOption.legacyCustomSeconds(settings.clipDuration)
    } else {
        settings.customDurationSeconds
    }

    val pickVideo = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        pickedUri = uri
        pickedName = uri?.lastPathSegment?.substringAfterLast('/') ?: "video"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Nuevo proyecto") },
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
            ServerStatusCard(serverState) { navController.navigate(Routes.SETTINGS) }

            SectionTitle("Importar video")
            Button(
                onClick = { pickVideo.launch("video/*") },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Elegir video del teléfono o Drive") }
            Text(
                "Formatos: MP4, MOV, MKV y WebM. El selector del sistema también permite elegir archivos de Google Drive.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (pickedUri != null) {
                Text("Seleccionado: $pickedName", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.setLocalVideo(pickedUri, pickedName)
                            navController.navigate(Routes.EDITOR)
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Editar en local") }
                    Button(
                        onClick = {
                            viewModel.startUpload(pickedUri!!, pickedName ?: "video.mp4")
                            navController.navigate(Routes.AI_CLIPPING)
                        },
                        enabled = !isWorking,
                        modifier = Modifier.weight(1f)
                    ) { Text("Analizar con IA") }
                }
                Text(
                    "«Editar en local» funciona sin servidor (recortar, subtítulos, exportar). «Analizar con IA» sube el video al servidor ViralCut AI.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        viewModel.startAutoModeUpload(pickedUri!!, pickedName ?: "video.mp4")
                        navController.navigate(Routes.AI_CLIPPING)
                    },
                    enabled = !isWorking,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("⚡ MODO AUTOMÁTICO (todo en un toque)") }
                Text(
                    "Modo automático: analiza el video, toma el clip con mayor puntuación viral, lo renderiza en 9:16 con subtítulos, prepara sus 5 títulos y textos, y lo guarda en la galería. Una sola acción.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SectionTitle("Enlace de YouTube")
            OutlinedTextField(
                value = youtubeUrl,
                onValueChange = { youtubeUrl = it },
                label = { Text("https://www.youtube.com/watch?v=…") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = authorized, onCheckedChange = { authorized = it })
                Text("Confirmo que tengo derechos o autorización para procesar este video.")
            }
            Button(
                onClick = {
                    viewModel.startYoutube(youtubeUrl.trim(), authorized)
                    navController.navigate(Routes.AI_CLIPPING)
                },
                enabled = youtubeUrl.isNotBlank() && authorized && !isWorking,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Importar y analizar") }
            Button(
                onClick = {
                    viewModel.startAutoModeYoutube(youtubeUrl.trim(), authorized)
                    navController.navigate(Routes.AI_CLIPPING)
                },
                enabled = youtubeUrl.isNotBlank() && authorized && !isWorking,
                modifier = Modifier.fillMaxWidth()
            ) { Text("⚡ MODO AUTOMÁTICO (todo en un toque)") }

            SectionTitle("Duración de los clips")
            DurationPicker(
                selectedId = durationChoiceId,
                customSeconds = customSeconds,
                onSelect = { option, seconds ->
                    viewModel.updateSettings {
                        it.copy(
                            clipDuration = option.backendValueFor(seconds),
                            durationChoice = option.id,
                            customDurationSeconds = seconds
                        )
                    }
                }
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Reality Viral", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Switch(
                    checked = settings.realityMode,
                    onCheckedChange = { checked -> viewModel.updateSettings { it.copy(realityMode = checked) } }
                )
            }
            Text(
                "Reality Viral prioriza español dominicano y caribeño, conversaciones simultáneas y cambios de tono. El servidor aplica el ajuste Reality sobre la transcripción (marcadores dominicanos y cambios de hablante).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (jobError != null) {
                Text(jobError!!, color = MaterialTheme.colorScheme.error)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Solo contenido propio o autorizado. No se descarga ni reutiliza video de Instagram. Sin música añadida por defecto.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
