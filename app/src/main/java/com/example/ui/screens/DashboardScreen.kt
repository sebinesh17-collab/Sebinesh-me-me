package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.StudioViewModel
import com.example.ui.components.MetricTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.navigation.StudioScreen
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IceCyan

@Composable
fun DashboardScreen(
    viewModel: StudioViewModel,
    onNavigate: (StudioScreen) -> Unit
) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val activeProjectId by viewModel.activeProjectId.collectAsStateWithLifecycle()
    val nodes by viewModel.graphNodes.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val datasets by viewModel.datasets.collectAsStateWithLifecycle()
    val jobs by viewModel.trainingJobs.collectAsStateWithLifecycle()
    val agents by viewModel.agents.collectAsStateWithLifecycle()
    val telemetry by viewModel.systemTelemetry.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()

    val activeProject = projects.firstOrNull { it.id == activeProjectId }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(186.dp)
                    .clip(MaterialTheme.shapes.large)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_neural_1797055328119),
                    contentDescription = "Neural AI Studio Laboratory Banner",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.25f), Color(0xFF05070B).copy(alpha = 0.92f))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.BottomStart),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPill(text = "ENGINE ONLINE", color = EmeraldSuccess)
                            StatusPill(text = "${agents.size} AGENTS READY", color = IceCyan)
                        }
                        Text(
                            text = "NEURAL AI STUDIO",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Active Workspace: ${activeProject?.name ?: "Default Lab"} • ${nodes.size} Graph Nodes • ${models.size} Models",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFCBD5E1),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Live Hardware Telemetry Strip
        item {
            SectionHeader(
                title = "Device Telemetry",
                subtitle = "Live Android hardware metrics (${telemetry.supportedAbis.substringBefore(",")})",
                trailing = {
                    TextButton(onClick = { onNavigate(StudioScreen.SYSTEM_MONITORING) }) {
                        Text("Details")
                    }
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    label = "RAM Free",
                    value = "${telemetry.availableRamMb} MB",
                    icon = Icons.Filled.Memory,
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "CPU / Cores",
                    value = "${"%.0f".format(telemetry.cpuUsageEstimatePercent)}% / ${telemetry.cpuCores}",
                    icon = Icons.Filled.Speed,
                    accent = IceCyan,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Thermal",
                    value = telemetry.thermalLabel,
                    icon = Icons.Filled.Thermostat,
                    accent = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick Launch Studios
        item {
            SectionHeader(title = "Engineering Workbenches", subtitle = "Jump directly into any studio module")
            val shortcuts = listOf(
                StudioScreen.NEURAL_BUILDER,
                StudioScreen.TRANSFORMER_STUDIO,
                StudioScreen.AI_MODEL_CREATOR,
                StudioScreen.DATASET_MANAGER,
                StudioScreen.MULTIMODAL_STUDIO,
                StudioScreen.TRAINING_CENTER,
                StudioScreen.MULTI_AGENT_CENTER,
                StudioScreen.WORKFLOW_BUILDER,
                StudioScreen.HUGGING_FACE_HUB,
                StudioScreen.MODEL_EXPORT_CENTER,
                StudioScreen.ANDROID_AI_RUNTIME
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(shortcuts) { screen ->
                    Surface(
                        modifier = Modifier
                            .width(142.dp)
                            .clickable { onNavigate(screen) }
                            .testTag("shortcut_${screen.route}"),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = screen.icon,
                                contentDescription = screen.title,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = screen.shortTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = screen.category.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Workspace Pulse Cards
        item {
            SectionHeader(title = "Workspace Status", subtitle = "Projects, datasets, training runs, and exports")
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Active Neural Graph", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${nodes.size} nodes • Tap to edit tensor topology in native Canvas",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { onNavigate(StudioScreen.NEURAL_BUILDER) },
                        modifier = Modifier.testTag("open_node_builder_btn")
                    ) {
                        Text("Open Editor")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Datasets & Training Jobs", style = MaterialTheme.typography.titleMedium)
                        val latestJob = jobs.firstOrNull()
                        Text(
                            "${datasets.size} dataset(s) • ${jobs.size} job(s)" +
                                (latestJob?.let { " • Latest: ${it.status}" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { onNavigate(StudioScreen.TRAINING_CENTER) }) {
                        Text("Train")
                    }
                }
            }
        }

        // Recent Diagnostics Logs
        item {
            SectionHeader(
                title = "Recent System Events",
                trailing = {
                    TextButton(onClick = { onNavigate(StudioScreen.LOGS_DIAGNOSTICS) }) {
                        Text("All Logs")
                    }
                }
            )
            StudioCard {
                if (logs.isEmpty()) {
                    Text("No events recorded yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    logs.take(5).forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "[${entry.level}]",
                                style = MaterialTheme.typography.labelSmall,
                                color = when (entry.level) {
                                    "ERROR" -> MaterialTheme.colorScheme.error
                                    "TRAINING" -> EmeraldSuccess
                                    "AGENT" -> IceCyan
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )
                            Text(
                                text = "${entry.source}: ${entry.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
