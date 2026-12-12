package com.example.ui.screens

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
import com.example.ui.StudioViewModel
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IceCyan

// Screen 16: Hugging Face Hub
@Composable
fun HuggingFaceHubScreen(viewModel: StudioViewModel) {
    val models by viewModel.hfModels.collectAsStateWithLifecycle()
    val datasets by viewModel.hfDatasets.collectAsStateWithLifecycle()
    val authStatus by viewModel.hfAuthStatus.collectAsStateWithLifecycle()
    val busy by viewModel.hfBusy.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("qwen") }
    var searchDatasets by remember { mutableStateOf(false) }
    var hfTokenInput by remember { mutableStateOf("") }
    var newRepoName by remember { mutableStateOf("mobile-transformer-v1") }
    var repoPrivate by remember { mutableStateOf(true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("huggingface_hub_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = "Hugging Face Hub", subtitle = "Live API search, Keystore token auth, repo creation & model downloads")
            StudioCard {
                Text("Authentication: $authStatus", style = MaterialTheme.typography.labelMedium, color = IceCyan)
                OutlinedTextField(
                    value = hfTokenInput,
                    onValueChange = { hfTokenInput = it },
                    label = { Text("HF Access Token (hf_...)") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.verifyAndSaveHfToken(hfTokenInput) }, enabled = hfTokenInput.isNotBlank() && !busy) {
                        Text("Verify & Encrypt Token")
                    }
                }
            }
        }

        item {
            StudioCard {
                Text("Create Model Repository", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = newRepoName, onValueChange = { newRepoName = it }, label = { Text("Repo Name") }, modifier = Modifier.weight(1f), singleLine = true)
                    FilterChip(selected = repoPrivate, onClick = { repoPrivate = !repoPrivate }, label = { Text(if (repoPrivate) "Private" else "Public") })
                }
                OutlinedButton(onClick = { viewModel.createHfModelRepo(newRepoName, repoPrivate) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Create Repository on Hugging Face")
                }
            }
        }

        item {
            StudioCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it }, label = { Text("Search HF Hub") }, modifier = Modifier.weight(1f), singleLine = true)
                    FilterChip(selected = searchDatasets, onClick = { searchDatasets = !searchDatasets }, label = { Text(if (searchDatasets) "Datasets" else "Models") })
                }
                Button(onClick = { viewModel.searchHuggingFace(searchQuery, searchDatasets) }, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("hf_search_btn")) {
                    Text(if (busy) "Querying HF API..." else "Search Hugging Face")
                }
            }
        }

        if (!searchDatasets) {
            items(models, key = { it.id }) { m ->
                StudioCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.id, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("${m.pipelineTag} • ${m.downloads} downloads • ${m.likes} likes", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                        }
                        if (m.isPrivate) StatusPill("PRIVATE", MaterialTheme.colorScheme.primary)
                    }
                    OutlinedButton(onClick = { viewModel.downloadHfConfigFile(m.id) }, enabled = !busy) {
                        Text("Download config.json")
                    }
                }
            }
        } else {
            items(datasets, key = { it.id }) { d ->
                StudioCard {
                    Text(d.id, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Author: ${d.author} • ${d.downloads} downloads • ${d.likes} likes", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                }
            }
        }
    }
}

// Screen 17: API Manager
@Composable
fun ApiManagerScreen(viewModel: StudioViewModel) {
    val configs by viewModel.apiConfigs.collectAsStateWithLifecycle()
    val providers = listOf("Hugging Face", "GitHub", "NVIDIA", "OpenAI", "Anthropic", "Google AI", "Custom REST", "WebSocket")

    var selectedProvider by remember { mutableStateOf("OpenAI") }
    var baseUrl by remember { mutableStateOf("https://api.openai.com/v1/models") }
    var secretKey by remember { mutableStateOf("") }
    var modelId by remember { mutableStateOf("gpt-4o-mini") }
    var authType by remember { mutableStateOf("BEARER") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("api_manager_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = "API Connection Manager", subtitle = "Android Keystore-encrypted API keys, endpoint testing & fallback routing")
            StudioCard {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    providers.forEach { p ->
                        FilterChip(
                            selected = selectedProvider == p,
                            onClick = {
                                selectedProvider = p
                                baseUrl = when (p) {
                                    "Hugging Face" -> "https://huggingface.co/api/whoami-v2"
                                    "GitHub" -> "https://api.github.com/user"
                                    "NVIDIA" -> "https://integrate.api.nvidia.com/v1/models"
                                    "Anthropic" -> "https://api.anthropic.com/v1/models"
                                    "Google AI" -> "https://generativelanguage.googleapis.com"
                                    else -> "https://api.openai.com/v1/models"
                                }
                            },
                            label = { Text(p) }
                        )
                    }
                }
                OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base / Test URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(
                    value = secretKey,
                    onValueChange = { secretKey = it },
                    label = { Text("API Key / Token (Encrypted in Keystore)") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(value = modelId, onValueChange = { modelId = it }, label = { Text("Default Model Identifier") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("BEARER", "API_KEY_HEADER", "NONE").forEach { a ->
                        FilterChip(selected = authType == a, onClick = { authType = a }, label = { Text(a) })
                    }
                }
                Button(
                    onClick = {
                        viewModel.saveApiConfig(selectedProvider, baseUrl, secretKey, authType, "{}", modelId)
                        secretKey = ""
                    },
                    modifier = Modifier.fillMaxWidth().testTag("save_api_config_btn")
                ) { Text("Encrypt & Save API Config") }
            }
        }

        if (configs.isEmpty()) {
            item { EmptyStatePanel(Icons.Filled.Api, "No external APIs configured", "Add an encrypted API provider above to test HTTP endpoints or route custom agent calls.") }
        } else {
            items(configs, key = { it.id }) { cfg ->
                StudioCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cfg.providerName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Key: ${cfg.maskedPreview} • Model: ${cfg.modelIdentifier.ifBlank { "default" }}", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                        }
                        StatusPill(
                            text = if (cfg.lastStatus.contains("200") || cfg.lastStatus.contains("OK")) "ONLINE" else cfg.lastStatus.take(16),
                            color = if (cfg.lastStatus.contains("200") || cfg.lastStatus.contains("OK")) EmeraldSuccess else MaterialTheme.colorScheme.primary
                        )
                    }
                    Text("URL: ${cfg.baseUrl}", style = MaterialTheme.typography.bodySmall)
                    Text("Requests: ${cfg.requestCount} • Errors: ${cfg.errorCount} • ${cfg.lastStatus}", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.testApiConfig(cfg) }) { Text("Test Connection") }
                        TextButton(onClick = { viewModel.deleteApiConfig(cfg.id) }) { Text("Delete", color = CrimsonError) }
                    }
                }
            }
        }
    }
}

// Screen 18: Database Connections
@Composable
fun DatabaseConnectionsScreen(viewModel: StudioViewModel) {
    val connections by viewModel.dbConnections.collectAsStateWithLifecycle()
    val sqlOut by viewModel.sqlQueryOutput.collectAsStateWithLifecycle()

    val dbTypes = listOf("SQLite", "PostgreSQL", "MySQL", "MongoDB", "Supabase", "Firebase", "Redis", "Custom REST")
    var dbName by remember { mutableStateOf("Remote Postgres Gateway") }
    var selectedType by remember { mutableStateOf("PostgreSQL") }
    var hostUri by remember { mutableStateOf("https://db-gateway.example.com") }
    var cred by remember { mutableStateOf("") }
    var sqlQuery by remember { mutableStateOf("SELECT id, name, modality FROM projects;") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("database_connections_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = "Database Connections", subtitle = "Local SQLite inspector & encrypted remote REST data source gateways")
            StudioCard {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    dbTypes.forEach { t -> FilterChip(selected = selectedType == t, onClick = { selectedType = t }, label = { Text(t) }) }
                }
                OutlinedTextField(value = dbName, onValueChange = { dbName = it }, label = { Text("Connection Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = hostUri, onValueChange = { hostUri = it }, label = { Text("Gateway / URI") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = cred, onValueChange = { cred = it }, label = { Text("Credential / Token (Encrypted)") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
                Button(onClick = { viewModel.addDatabaseConnection(dbName, selectedType, hostUri, cred); cred = "" }, modifier = Modifier.fillMaxWidth()) {
                    Text("Save Database Connection")
                }
            }
        }

        items(connections, key = { it.id }) { conn ->
            StudioCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(conn.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${conn.dbType} • ${conn.hostOrUri}", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                    }
                    StatusPill(conn.status, if (conn.status == "CONNECTED") EmeraldSuccess else MaterialTheme.colorScheme.primary)
                }
            }
        }

        item {
            StudioCard {
                Text("Local SQLite Studio Query Inspector (Read-Only)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = sqlQuery, onValueChange = { sqlQuery = it }, label = { Text("SQL SELECT / PRAGMA") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = { viewModel.runLocalSqliteInspection(sqlQuery) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Execute SQLite Query")
                }
                if (sqlOut.isNotBlank()) {
                    Text(sqlOut, style = MaterialTheme.typography.labelSmall, color = EmeraldSuccess)
                }
            }
        }
    }
}
