package com.elmasviralrd.viralcutai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.elmasviralrd.viralcutai.AppViewModel
import com.elmasviralrd.viralcutai.domain.toDomain
import com.elmasviralrd.viralcutai.ui.components.ClipCard
import com.elmasviralrd.viralcutai.ui.components.EmptyState
import com.elmasviralrd.viralcutai.ui.components.SectionTitle
import com.elmasviralrd.viralcutai.ui.components.ServerStatusCard
import com.elmasviralrd.viralcutai.ui.navigation.Routes
import com.elmasviralrd.viralcutai.ui.theme.ElectricViolet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(viewModel: AppViewModel, navController: NavController) {
    val serverState by viewModel.serverState.collectAsState()
    val job by viewModel.currentJob.collectAsState()
    val settings by viewModel.settings.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(title = {
                Column {
                    Text("ViralCut AI", fontWeight = FontWeight.Bold)
                    Text(
                        "Estudio de creación inteligente",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            })
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = true,
                    onClick = {},
                    icon = { Icon(Icons.Default.Home, contentDescription = "Inicio") },
                    label = { Text("Inicio") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = { navController.navigate(Routes.CLIPS) },
                    icon = { Icon(Icons.Default.Movie, contentDescription = "Clips") },
                    label = { Text("Clips") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = { navController.navigate(Routes.PROJECTS) },
                    icon = { Icon(Icons.Default.Person, contentDescription = "Proyectos") },
                    label = { Text("Proyectos") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = { navController.navigate(Routes.SETTINGS) },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Ajustes") },
                    label = { Text("Ajustes") }
                )
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Crea tu próximo clip viral",
                    style = MaterialTheme.typography.headlineLarge
                )
                Text(
                    "Transforma horas de contenido en segundos de entretenimiento.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { navController.navigate(Routes.IMPORT) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Text("+ GENERAR CLIPS CON IA", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { navController.navigate(Routes.IMPORT) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Text("⚡ MODO AUTOMÁTICO", fontWeight = FontWeight.Bold)
                }
                Text(
                    "Modo automático: analiza, toma el mejor clip, lo renderiza en 9:16 con subtítulos y lo guarda en la galería. Una sola acción.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item { ServerStatusCard(serverState) { navController.navigate(Routes.SETTINGS) } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShortcutCard(
                        title = "Importar enlace",
                        subtitle = "YouTube autorizado",
                        modifier = Modifier.weight(1f)
                    ) { navController.navigate(Routes.IMPORT) }
                    ShortcutCard(
                        title = "Clipping LIVE",
                        subtitle = "En tiempo real",
                        modifier = Modifier.weight(1f)
                    ) { navController.navigate(Routes.LIVE) }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShortcutCard(
                        title = "Importar video",
                        subtitle = "Desde tu móvil",
                        modifier = Modifier.weight(1f)
                    ) { navController.navigate(Routes.IMPORT) }
                    ShortcutCard(
                        title = "Reality Viral",
                        subtitle = if (settings.realityMode) "Activado" else "Detección avanzada",
                        modifier = Modifier.weight(1f)
                    ) { navController.navigate(Routes.SETTINGS) }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShortcutCard(
                        title = "Subtítulos IA",
                        subtitle = "Estilos animados",
                        modifier = Modifier.weight(1f)
                    ) { navController.navigate(Routes.TEMPLATES) }
                    ShortcutCard(
                        title = "Texto a voz",
                        subtitle = "Narración inteligente",
                        modifier = Modifier.weight(1f)
                    ) { navController.navigate(Routes.EDITOR) }
                }
            }
            item { SectionTitle("Clips detectados") }
            val clips = job?.clips?.map { it.toDomain() }?.sortedByDescending { it.score }.orEmpty()
            if (clips.isEmpty()) {
                item {
                    EmptyState(
                        if (job == null) "Aún no hay clips detectados. Importa un video para empezar."
                        else "El trabajo está en estado: ${job?.status} — ${job?.message ?: ""}"
                    )
                }
            } else {
                items(clips) { clip ->
                    ClipCard(
                        clip = clip,
                        onPlay = { viewModel.selectClip(clip); navController.navigate(Routes.EDITOR) },
                        onEdit = { viewModel.selectClip(clip); navController.navigate(Routes.EDITOR) },
                        onExport = { viewModel.selectClip(clip); navController.navigate(Routes.EDITOR) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ShortcutCard(title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = ElectricViolet)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
