package com.elmasviralrd.viralcutai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.elmasviralrd.viralcutai.AppViewModel
import com.elmasviralrd.viralcutai.domain.toDomain
import com.elmasviralrd.viralcutai.ui.components.ClipCard
import com.elmasviralrd.viralcutai.ui.components.EmptyState
import com.elmasviralrd.viralcutai.ui.navigation.Routes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipsScreen(viewModel: AppViewModel, navController: NavController) {
    val job by viewModel.currentJob.collectAsState()
    val clips = job?.clips?.map { it.toDomain() }?.sortedByDescending { it.score }.orEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Clips detectados") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Atrás")
                    }
                }
            )
        }
    ) { padding ->
        if (clips.isEmpty()) {
            EmptyState(
                "Aún no hay clips detectados. Genera clips con IA desde Inicio " +
                    "y aparecerán aquí con su puntuación viral, título y motivo."
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
