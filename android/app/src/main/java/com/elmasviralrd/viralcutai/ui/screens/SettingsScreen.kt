package com.elmasviralrd.viralcutai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.elmasviralrd.viralcutai.AppViewModel
import com.elmasviralrd.viralcutai.data.ApiClient
import com.elmasviralrd.viralcutai.domain.AspectRatio
import com.elmasviralrd.viralcutai.domain.ClipDurationOption
import com.elmasviralrd.viralcutai.ui.components.DurationPicker
import com.elmasviralrd.viralcutai.ui.components.SectionTitle
import com.elmasviralrd.viralcutai.ui.components.ServerStatusCard

/**
 * Configuración: URL del servidor ViralCut AI (Render), credenciales Basic
 * opcionales, duración de clips, Reality Viral, modo económico, aspecto y
 * velocidad 1.2x. Sin URL no hay funciones de IA; sin claves en el código.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: AppViewModel, navController: NavController) {
    val settings by viewModel.settings.collectAsState()
    val serverState by viewModel.serverState.collectAsState()

    var serverUrl by remember(settings.serverUrl) { mutableStateOf(settings.serverUrl) }
    var basicUser by remember(settings.basicAuthUser) { mutableStateOf(settings.basicAuthUser) }
    var basicPass by remember(settings.basicAuthPass) { mutableStateOf(settings.basicAuthPass) }
    var savedMessage by remember { mutableStateOf<String?>(null) }
    var serverUrlError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Configuración") },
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
            ServerStatusCard(serverState) { viewModel.checkServer() }

            SectionTitle("Servidor ViralCut AI")
            OutlinedTextField(
                value = serverUrl,
                onValueChange = { serverUrl = it },
                label = { Text("URL del servidor (Render)") },
                placeholder = { Text("https://tu-servidor.onrender.com") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
            )
            Text(
                "Es la URL del backend Node.js/Express de ViralCut AI desplegado en Render. " +
                    "Sin esta URL la app solo puede editar y exportar en local: no hay análisis con IA.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "⚠️ Aquí NO va el enlace del video de YouTube: ese enlace va en Importar. " +
                    "Aquí va solo la dirección del servidor, por ejemplo https://viralcut-ai.onrender.com",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold
            )
            if (serverUrlError != null) {
                Text(
                    serverUrlError!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedTextField(
                value = basicUser,
                onValueChange = { basicUser = it },
                label = { Text("Usuario (opcional, si el servidor exige login)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = basicPass,
                onValueChange = { basicPass = it },
                label = { Text("Contraseña (opcional)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )
            Button(
                onClick = {
                    // v1.0.1: validar ANTES de guardar. Si el usuario pegó el
                    // enlace de YouTube, no se guarda y se explica el error.
                    val error = ApiClient.validateServerUrl(serverUrl.trim())
                    if (error != null) {
                        serverUrlError = error
                        savedMessage = null
                        return@Button
                    }
                    serverUrlError = null
                    viewModel.updateSettings {
                        it.copy(
                            serverUrl = serverUrl.trim().trimEnd('/'),
                            basicAuthUser = basicUser.trim(),
                            basicAuthPass = basicPass
                        )
                    }
                    savedMessage = "Ajustes guardados. Comprobando conexión…"
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Guardar y comprobar conexión") }
            OutlinedButton(
                onClick = { viewModel.checkServer() },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Comprobar conexión ahora") }
            if (savedMessage != null) Text(savedMessage!!, color = MaterialTheme.colorScheme.primary)

            SectionTitle("Duración de los clips")
            val durationChoiceId = settings.durationChoice.ifBlank {
                ClipDurationOption.fromLegacyBackend(settings.clipDuration).id
            }
            val customSeconds = if (settings.durationChoice.isBlank()) {
                ClipDurationOption.legacyCustomSeconds(settings.clipDuration)
            } else {
                settings.customDurationSeconds
            }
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

            SectionTitle("Reality Viral")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Prioriza español dominicano y caribeño, sarcasmo y cambios de tono.",
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = settings.realityMode,
                    onCheckedChange = { checked -> viewModel.updateSettings { it.copy(realityMode = checked) } }
                )
            }

            SectionTitle("Aspecto por defecto")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AspectRatio.entries.forEach { option ->
                    androidx.compose.material3.FilterChip(
                        selected = settings.defaultAspect == option.value,
                        onClick = { viewModel.updateSettings { it.copy(defaultAspect = option.value) } },
                        label = { Text(option.value) }
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Velocidad 1.2x al exportar", modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.speed12,
                    onCheckedChange = { checked -> viewModel.updateSettings { it.copy(speed12 = checked) } }
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Modo económico (menos datos y batería)", modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.economyMode,
                    onCheckedChange = { checked -> viewModel.updateSettings { it.copy(economyMode = checked) } }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            SectionTitle("Qué funciona sin conexión")
            Text("✓ Importar archivos locales")
            Text("✓ Recortar videos")
            Text("✓ Unir tramos en un solo clip")
            Text("✓ Quitar silencios (analiza el audio en el teléfono)")
            Text("✓ Marca @ElMásViralRD opcional (nunca obligatoria)")
            Text("✓ Editar subtítulos (manual)")
            Text("✓ Reproducir proyectos")
            Text("✓ Exportar en local a la galería (720p/1080p; 2K/4K si el dispositivo lo permite)")
            Spacer(modifier = Modifier.height(4.dp))
            SectionTitle("Qué necesita el servidor")
            Text("• Detección de momentos virales y puntuación")
            Text("• Transcripción con Whisper y análisis con GPT-4o-mini (o reglas locales)")
            Text("• Importar desde YouTube autorizado")
            Text("• Render con subtítulos karaoke en el servidor (siempre 9:16 1080p 30 fps)")
            Text("• Narración con IA (texto a voz) al renderizar")
            Text("• Descarga de modelos (Whisper/Piper): la hace el operador en el servidor; si falta un modelo, la app lo avisa en Inicio con el motivo exacto.")
            Spacer(modifier = Modifier.height(4.dp))
            SectionTitle("Pendiente (no terminado)")
            Text(
                "• Clipping en vivo / Live Radar: el servidor no tiene endpoint de monitoreo en vivo.",
                fontWeight = FontWeight.Bold
            )
            Text(
                "• Seguimiento facial y del hablante: no implementado en el backend; el recorte local es centrado.",
                fontWeight = FontWeight.Bold
            )
            Text(
                "• Subtítulos palabra por palabra editables: la API no expone los word timestamps.",
                fontWeight = FontWeight.Bold
            )
            Text(
                "• Modo Reality Viral en el backend: la app envía mode=reality y el servidor lo aplica en el análisis local (ajuste acotado sobre la transcripción).",
                fontWeight = FontWeight.Bold
            )
            Text(
                "• Render del servidor con otro aspecto, resolución o marca: el servidor fija 9:16 1080p 30 fps sin logo; esas opciones solo existen en exportación local.",
                fontWeight = FontWeight.Bold
            )
        }
    }
}
