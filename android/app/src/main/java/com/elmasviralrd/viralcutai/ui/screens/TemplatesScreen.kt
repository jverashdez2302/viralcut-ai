package com.elmasviralrd.viralcutai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.elmasviralrd.viralcutai.AppViewModel
import com.elmasviralrd.viralcutai.domain.SubtitleTemplates
import com.elmasviralrd.viralcutai.ui.theme.GraphiteBlack

/**
 * Plantillas de subtítulos ORIGINALES de ViralCut AI.
 * Se aplican a la vista previa local. El render del servidor usa su propio
 * estilo karaoke (ASS) incrustado en el MP4; las plantillas de aquí no
 * cambian ese render hasta que el backend lo soporte.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesScreen(viewModel: AppViewModel, navController: NavController) {
    var selectedId by remember { mutableStateOf(SubtitleTemplates.ALL.first().id) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Plantillas de subtítulos") },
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
                Text(
                    "Estilos propios, inspirados en los subtítulos de redes sociales. " +
                        "La palabra activa se resalta mientras se habla (karaoke).",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(SubtitleTemplates.ALL) { template ->
                Card(
                    onClick = { selectedId = template.id },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedId == template.id)
                            MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(template.name, fontWeight = FontWeight.Bold)
                        Text(template.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                                .background(GraphiteBlack)
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "¿TÚ ERES UN FRECO?",
                                fontSize = template.fontSizeSp.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(android.graphics.Color.parseColor(template.highlightColorHex))
                            )
                        }
                        Text(
                            "Tamaño ${template.fontSizeSp}sp · Mayúsculas: ${if (template.uppercase) "sí" else "no"} · Emojis: ${if (template.emoji) "sí" else "no"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
