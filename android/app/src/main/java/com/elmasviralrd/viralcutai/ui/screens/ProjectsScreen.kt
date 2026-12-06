package com.elmasviralrd.viralcutai.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.elmasviralrd.viralcutai.AppViewModel
import com.elmasviralrd.viralcutai.ui.components.EmptyState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(viewModel: AppViewModel, navController: NavController) {
    val projects by viewModel.projects.collectAsState()
    val dateFormat = SimpleDateFormat("d MMM yyyy HH:mm", Locale("es", "DO"))

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Proyectos guardados") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Atrás")
                    }
                }
            )
        }
    ) { padding ->
        if (projects.isEmpty()) {
            EmptyState("No hay proyectos guardados todavía. Los proyectos se guardan automáticamente al importar un video.")
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(projects) { project ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(project.title, fontWeight = FontWeight.Bold)
                            Text(project.sourceName, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${dateFormat.format(Date(project.createdAt))} · Duración: ${project.clipDuration} · Reality Viral: ${if (project.realityMode) "sí" else "no"}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (project.jobId != null) {
                                Text(
                                    "Trabajo en servidor: ${project.jobId.take(8)}…",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
