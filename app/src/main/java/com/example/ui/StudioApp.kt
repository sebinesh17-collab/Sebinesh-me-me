package com.example.ui

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.navigation.ScreenCategory
import com.example.ui.navigation.StudioScreen
import com.example.ui.screens.*
import com.example.ui.theme.NeuralAiStudioTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioApp(viewModel: StudioViewModel) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val isUnlocked by viewModel.isAppUnlocked.collectAsStateWithLifecycle()
    val isBioEnabled by viewModel.isBiometricEnabled.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    NeuralAiStudioTheme(themeMode = themeMode) {
        if (!isUnlocked) {
            LockGateScreen(
                isBiometricEnabled = isBioEnabled,
                onPinSubmit = { pin, cb -> viewModel.unlockWithPin(pin, cb) },
                onBiometricSuccess = { viewModel.unlockViaBiometric() }
            )
            return@NeuralAiStudioTheme
        }

        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route ?: StudioScreen.HOME_DASHBOARD.route
        val currentScreen = StudioScreen.entries.firstOrNull { it.route == currentRoute } ?: StudioScreen.HOME_DASHBOARD

        val drawerState = rememberDrawerState(DrawerValue.Closed)
        val scope = rememberCoroutineScope()
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(statusBanner) {
            statusBanner?.let { msg ->
                snackbarHostState.showSnackbar(msg)
                viewModel.clearBanner()
            }
        }

        fun navigateTo(screen: StudioScreen) {
            navController.navigate(screen.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        var drawerSearch by remember { mutableStateOf("") }

        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.widthIn(max = 310.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            "NEURAL AI STUDIO",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        Text(
                            "28 Engineering Modules",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = drawerSearch,
                            onValueChange = { drawerSearch = it },
                            placeholder = { Text("Filter screens...") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            singleLine = true
                        )
                        LazyColumn(modifier = Modifier.weight(1f)) {
                            ScreenCategory.entries.forEach { cat ->
                                val catScreens = StudioScreen.entries.filter {
                                    it.category == cat && (drawerSearch.isBlank() || it.title.contains(drawerSearch, true))
                                }
                                if (catScreens.isNotEmpty()) {
                                    item(key = "header_${cat.name}") {
                                        Text(
                                            text = cat.label.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 4.dp)
                                        )
                                    }
                                    items(catScreens, key = { it.route }) { scr ->
                                        NavigationDrawerItem(
                                            label = { Text(scr.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            selected = currentRoute == scr.route,
                                            onClick = {
                                                navigateTo(scr)
                                                scope.launch { drawerState.close() }
                                            },
                                            icon = { Icon(scr.icon, contentDescription = scr.title) },
                                            modifier = Modifier.padding(vertical = 2.dp).testTag("drawer_${scr.route}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    text = currentScreen.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            navigationIcon = {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_drawer_btn")
                                ) {
                                    Icon(Icons.Filled.Menu, contentDescription = "Open Studio Navigation Drawer")
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        )
                    },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                StudioScreen.primaryTabs.forEach { tab ->
                                    NavigationBarItem(
                                        selected = currentRoute == tab.route,
                                        onClick = { navigateTo(tab) },
                                        icon = { Icon(tab.icon, contentDescription = tab.shortTitle) },
                                        label = { Text(tab.shortTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.testTag("nav_${tab.route}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                Spacer(Modifier.height(8.dp))
                                StudioScreen.primaryTabs.forEach { tab ->
                                    NavigationRailItem(
                                        selected = currentRoute == tab.route,
                                        onClick = { navigateTo(tab) },
                                        icon = { Icon(tab.icon, contentDescription = tab.shortTitle) },
                                        label = { Text(tab.shortTitle, maxLines = 1) },
                                        modifier = Modifier.testTag("rail_${tab.route}")
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = StudioScreen.HOME_DASHBOARD.route,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            composable(StudioScreen.HOME_DASHBOARD.route) { DashboardScreen(viewModel, ::navigateTo) }
                            composable(StudioScreen.NEURAL_BUILDER.route) { NodeBuilderScreen(viewModel) }
                            composable(StudioScreen.TRANSFORMER_STUDIO.route) { TransformerStudioScreen(viewModel) }
                            composable(StudioScreen.AI_MODEL_CREATOR.route) { ModelCreatorScreen(viewModel, ::navigateTo) }
                            composable(StudioScreen.DATASET_MANAGER.route) { DatasetManagerScreen(viewModel) }
                            composable(StudioScreen.MULTIMODAL_STUDIO.route) { MultimodalStudioScreen(viewModel) }
                            composable(StudioScreen.TRAINING_CENTER.route) { TrainingCenterScreen(viewModel, ::navigateTo) }
                            composable(StudioScreen.LIVE_MONITOR.route) { LiveTrainingMonitorScreen(viewModel) }
                            composable(StudioScreen.MODEL_LIBRARY.route) { ModelLibraryScreen(viewModel, ::navigateTo) }
                            composable(StudioScreen.MODEL_TESTING.route) { ModelTestingScreen(viewModel) }
                            composable(StudioScreen.EVALUATION_CENTER.route) { EvaluationCenterScreen(viewModel) }
                            composable(StudioScreen.MULTI_AGENT_CENTER.route) { MultiAgentCenterScreen(viewModel) }
                            composable(StudioScreen.AI_TOOLS.route) { AiToolsScreen(viewModel) }
                            composable(StudioScreen.AI_SKILLS.route) { AiSkillsScreen(viewModel) }
                            composable(StudioScreen.WORKFLOW_BUILDER.route) { WorkflowBuilderScreen(viewModel) }
                            composable(StudioScreen.HUGGING_FACE_HUB.route) { HuggingFaceHubScreen(viewModel) }
                            composable(StudioScreen.API_MANAGER.route) { ApiManagerScreen(viewModel) }
                            composable(StudioScreen.DATABASE_CONNECTIONS.route) { DatabaseConnectionsScreen(viewModel) }
                            composable(StudioScreen.LOCAL_AI_STUDIO.route) { LocalAiStudioScreen(viewModel, ::navigateTo) }
                            composable(StudioScreen.MODEL_OPTIMIZATION.route) { ModelOptimizationScreen(viewModel) }
                            composable(StudioScreen.MODEL_EXPORT_CENTER.route) { ModelExportCenterScreen(viewModel) }
                            composable(StudioScreen.ANDROID_AI_RUNTIME.route) { AndroidAiRuntimeScreen(viewModel) }
                            composable(StudioScreen.FILE_MANAGER.route) { FileManagerScreen(viewModel) }
                            composable(StudioScreen.PROJECT_MANAGER.route) { ProjectManagerScreen(viewModel) }
                            composable(StudioScreen.SYSTEM_MONITORING.route) { SystemMonitoringScreen(viewModel) }
                            composable(StudioScreen.EXPERIMENT_MANAGER.route) { ExperimentManagerScreen(viewModel) }
                            composable(StudioScreen.LOGS_DIAGNOSTICS.route) { LogsDiagnosticsScreen(viewModel) }
                            composable(StudioScreen.SETTINGS.route) { SettingsScreen(viewModel) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LockGateScreen(
    isBiometricEnabled: Boolean,
    onPinSubmit: (String, (Boolean) -> Unit) -> Unit,
    onBiometricSuccess: () -> Unit
) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isBiometricEnabled) {
        if (isBiometricEnabled && context is FragmentActivity) {
            val executor = ContextCompat.getMainExecutor(context)
            val prompt = BiometricPrompt(
                context,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        onBiometricSuccess()
                    }
                }
            )
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Neural AI Studio")
                .setSubtitle("Authenticate to access encrypted models and API keys")
                .setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
                .build()
            runCatching { prompt.authenticate(info) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
            Text("Neural AI Studio Locked", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it; errorMsg = null },
                label = { Text("Enter Studio PIN") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(
                onClick = {
                    onPinSubmit(pin) { ok -> if (!ok) errorMsg = "Incorrect PIN" }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Unlock") }
        }
    }
}
