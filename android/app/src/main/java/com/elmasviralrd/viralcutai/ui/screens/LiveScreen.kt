package com.elmasviralrd.viralcutai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.elmasviralrd.viralcutai.AppViewModel
import com.elmasviralrd.viralcutai.ui.navigation.Routes

/**
 * Clipping en vivo — ESTADO HONESTO:
 * El backend actual (server.js) NO expone ningún endpoint de monitoreo en
 * vivo ni Live Radar. No hay análisis continuo, ni búfer, ni notificaciones
 * de momentos en directo desde la app. Esta pantalla lo dice así y ofrece
 * la alternativa real: importar la grabación de la transmisión cuando esté
 * disponible. El Live Radar completo queda pendiente de implementarse en el
 * servidor; no se declara terminado.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(viewModel: AppViewModel, navController: NavController) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Clipping en vivo") },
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
            Text(
                "Monitoreo en vivo no disponible todavía",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                "El servidor ViralCut AI actual no tiene monitoreo de transmisiones en vivo (Live Radar). " +
                    "Por eso la app no puede detectar momentos mientras se transmite: no hay endpoint en el servidor " +
                    "para ello y la app no inventa detecciones.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Qué hace falta: implementar Live Radar en el servidor (análisis continuo del audio/video, " +
                    "búfer para recuperar segundos anteriores al momento y notificaciones). " +
                    "Está documentado como pendiente en README_ANDROID.md.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text("Mientras tanto, puedes:", fontWeight = FontWeight.Bold)
            Text("1. Grabar la transmisión o conseguir su grabación autorizada.")
            Text("2. Importarla desde «Nuevo proyecto» y analizarla con IA.")
            Text("3. Los clips detectados aparecerán en «Clips detectados» con su puntuación viral.")
            Button(
                onClick = { navController.navigate(Routes.IMPORT) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Importar una grabación") }
            Button(
                onClick = { navController.navigate(Routes.SETTINGS) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Comprobar el servidor") }
        }
    }
}
