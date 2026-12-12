package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.security.KeystoreCryptoManager
import com.example.ui.StudioViewModel
import com.example.ui.components.MetricTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.*

// Screen 23: File Manager
@Composable
fun FileManagerScreen(viewModel: StudioViewModel) {
    val files by viewModel.workspaceFiles.collectAsStateWithLifecycle()
    val telemetry by viewModel.systemTelemetry.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var newFolderName by remember { mutableStateOf("") }

    val exportZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) viewModel.exportWorkspaceZip(uri)
    }
    val importZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importWorkspaceZip(uri)
    }

    val filtered = files.filter { searchQuery.isBlank() || it.name.contains(searchQuery, true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("file_manager_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = "Project File Manager", subtitle = "Storage free: ${telemetry.freeStorageMb} MB • ${files.size} workspace files")
            StudioCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Button(onClick = { exportZipLauncher.launch("neural_ai_studio_workspace.zip") }) { Text("Export ZIP") }
                    OutlinedButton(onClick = { importZipLauncher.launch(arrayOf("application/zip")) }) { Text("Import ZIP") }
                    OutlinedButton(onClick = { viewModel.refreshWorkspaceFiles() }) { Text("Refresh") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = newFolderName, onValueChange = { newFolderName = it }, label = { Text("New Folder") }, modifier = Modifier.weight(1f), singleLine = true)
                    Button(onClick = { viewModel.createWorkspaceFolder(newFolderName); newFolderName = "" }) { Text("Create") }
                }
                OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it }, label = { Text("Search files...") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            }
        }
        items(filtered, key = { it.absolutePath }) { f ->
            StudioCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(f.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${f.parentFile?.name}/${f.name} • ${f.length()} bytes", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                    }
                    IconButton(onClick = { viewModel.deleteWorkspaceFile(f) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete File", tint = CrimsonError)
                    }
                }
            }
        }
    }
}

// Screen 24: Project Manager
@Composable
fun ProjectManagerScreen(viewModel: StudioViewModel) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val activeId by viewModel.activeProjectId.collectAsStateWithLifecycle()

    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var modality by remember { mutableStateOf("MULTIMODAL") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("project_manager_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = "Project Manager (${projects.size})", subtitle = "Create, switch, duplicate, and version AI engineering workspaces")
            StudioCard {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("MULTIMODAL", "LLM", "VISION", "AUDIO", "3D").forEach { m ->
                        FilterChip(selected = modality == m, onClick = { modality = m }, label = { Text(m) })
                    }
                }
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            viewModel.createProject(name, desc, modality)
                            name = ""; desc = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("create_project_btn")
                ) { Text("Create Project") }
            }
        }
        items(projects, key = { it.id }) { p ->
            val isActive = p.id == activeId
            StudioCard(accentBorder = if (isActive) ElectricBlue else null) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { viewModel.selectProject(p.id) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("${p.modality} • v${p.version} • ${p.description}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (isActive) StatusPill("ACTIVE", EmeraldSuccess)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isActive) OutlinedButton(onClick = { viewModel.selectProject(p.id) }) { Text("Open") }
                    OutlinedButton(onClick = { viewModel.duplicateProject(p) }) { Text("Duplicate") }
                    TextButton(onClick = { viewModel.deleteProject(p.id) }) { Text("Delete", color = CrimsonError) }
                }
            }
        }
    }
}

// Screen 25: System Monitoring
@Composable
fun SystemMonitoringScreen(viewModel: StudioViewModel) {
    val t by viewModel.systemTelemetry.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("system_monitoring_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = "Real-Time System Monitoring", subtitle = "Authentic Android OS hardware & memory telemetry")
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricTile("System RAM", "${t.usedRamMb}/${t.totalRamMb} MB", Icons.Filled.Memory, ElectricBlue, Modifier.weight(1f))
                MetricTile("App Heap", "${t.appHeapUsedMb} MB", Icons.Filled.DataUsage, IceCyan, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricTile("Native Heap", "${t.appNativeHeapMb} MB", Icons.Filled.DeveloperBoard, PurpleNode, Modifier.weight(1f))
                MetricTile("Storage Free", "${t.freeStorageMb}/${t.totalStorageMb} MB", Icons.Filled.Storage, EmeraldSuccess, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricTile("Battery", "${t.batteryPercent}% (${t.batteryTempCelsius}°C)", Icons.Filled.BatteryChargingFull, AmberWarning, Modifier.weight(1f))
                MetricTile("Thermal", t.thermalLabel, Icons.Filled.Thermostat, EmeraldSuccess, Modifier.weight(1f))
            }
        }
        item {
            StudioCard {
                Text("Capabilities & Connectivity", style = MaterialTheme.typography.titleMedium)
                Text("Network: ${t.networkStatus}", style = MaterialTheme.typography.bodySmall)
                Text("CPU Cores: ${t.cpuCores} • Load Est: ${"%.1f".format(t.cpuUsageEstimatePercent)}%", style = MaterialTheme.typography.bodySmall)
                Text("ABIs: ${t.supportedAbis}", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                Text("NNAPI Hardware Delegate Available: ${t.nnapiSupported}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

// Screen 27: Logs and Diagnostics
@Composable
fun LogsDiagnosticsScreen(viewModel: StudioViewModel) {
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    var filterLevel by remember { mutableStateOf("ALL") }

    val shown = logs.filter { filterLevel == "ALL" || it.level == filterLevel }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("logs_diagnostics_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            SectionHeader(
                title = "Logs & Diagnostics (${shown.size})",
                trailing = {
                    TextButton(onClick = { viewModel.clearDiagnosticLogs() }) { Text("Clear", color = CrimsonError) }
                }
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ALL", "INFO", "TRAINING", "AGENT", "AUDIT", "WARN", "ERROR").forEach { lvl ->
                    FilterChip(selected = filterLevel == lvl, onClick = { filterLevel = lvl }, label = { Text(lvl) })
                }
            }
        }
        items(shown, key = { it.id }) { entry ->
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("[${entry.level}] ${entry.source}", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                    Text(entry.message, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

// Screen 28: Settings & Security
@Composable
fun SettingsScreen(viewModel: StudioViewModel) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val lockEnabled by viewModel.isLockEnabled.collectAsStateWithLifecycle()
    val bioEnabled by viewModel.isBiometricEnabled.collectAsStateWithLifecycle()

    var pinInput by remember { mutableStateOf("") }
    val bioSupported = remember { viewModel.securityManager.isBiometricHardwareAvailable() }
    val keystoreReady = remember { KeystoreCryptoManager.isKeystoreBacked() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = "Studio Settings & Security", subtitle = "Appearance, Android Keystore, PIN & Biometric protection")
        }
        item {
            StudioCard {
                Text("Theme Mode", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { m ->
                        FilterChip(
                            selected = themeMode == m,
                            onClick = { viewModel.setThemeMode(m) },
                            label = { Text(m.name) }
                        )
                    }
                }
            }
        }
        item {
            StudioCard {
                Text("Android Security System", style = MaterialTheme.typography.titleMedium)
                Text("Android Keystore AES-256-GCM: ${if (keystoreReady) "Active" else "Fallback"}", style = MaterialTheme.typography.labelMedium, color = EmeraldSuccess)
                Text("Biometric Hardware Available: $bioSupported", style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Biometric App Lock", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = bioEnabled, onCheckedChange = { viewModel.toggleBiometric(it) }, enabled = bioSupported)
                }
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 8) pinInput = it },
                    label = { Text("Set Studio PIN (4-8 digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        if (pinInput.length >= 4) {
                            viewModel.configurePinLock(pinInput)
                            pinInput = ""
                        }
                    }) { Text("Enable PIN Lock") }
                    if (lockEnabled) {
                        OutlinedButton(onClick = { viewModel.disableAppLock() }) { Text("Disable Lock") }
                    }
                }
            }
        }
    }
}
