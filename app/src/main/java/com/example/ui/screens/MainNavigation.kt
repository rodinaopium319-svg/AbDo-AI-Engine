package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.di.AppContainer
import com.example.ui.MainViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private enum class AppTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    OVERVIEW("overview", "الرئيسية", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    STUDIO("studio", "المولد", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    BULK("bulk", "الضخم", Icons.Filled.FolderCopy, Icons.Outlined.FolderCopy),
    LANGUAGE_CORE("language_core", "اللغة", Icons.Filled.Translate, Icons.Outlined.Translate),
    SETTINGS("settings", "الإعدادات", Icons.Filled.Settings, Icons.Outlined.Settings)
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val isFirebaseInitialized = remember(context) {
        try {
            val appCtx = context.applicationContext
            FirebaseApp.getApps(appCtx).isNotEmpty() || FirebaseApp.initializeApp(appCtx) != null
        } catch (_: Exception) {
            false
        }
    }

    if (!isFirebaseInitialized) {
        var useLocalWorkspace by remember { mutableStateOf(false) }
        if (!useLocalWorkspace) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "AbDo AI Engine",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "هذه النسخة بُنيت بدون ملف إعدادات Firebase (google-services.json)، لذلك لن يعمل تسجيل دخول Google أو Gemini السحابي عبر Firebase.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "لتشغيل Firebase أضف GOOGLE_SERVICES_JSON في GitHub Secrets، أو تابع الآن بالوضع المحلي لاستخدام OpenAI / Ollama / الأدوات المحلية.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = { useLocalWorkspace = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("continue_local_workspace_button")
                        ) {
                            Text("المتابعة بالوضع المحلي (OpenAI / Ollama)")
                        }
                    }
                }
            }
        } else {
            AuthenticatedWorkspace(
                userId = "local_offline",
                userEmail = "وضع محلي (بدون Firebase)",
                userDisplayName = "مستخدم محلي",
                isFirebaseAvailable = false,
                onExitLocalMode = { useLocalWorkspace = false }
            )
        }
        return
    }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedWorkspace(
                userId = user.uid,
                userEmail = user.email.orEmpty(),
                userDisplayName = user.displayName.orEmpty(),
                isFirebaseAvailable = true
            )
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    userId: String,
    userEmail: String,
    userDisplayName: String,
    isFirebaseAvailable: Boolean,
    onExitLocalMode: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MainViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val container = AppContainer.getInstance(app)
                MainViewModel(
                    currentUserId = userId,
                    userDisplayName = userDisplayName,
                    database = container.database,
                    settingsStore = container.settingsStore,
                    firestoreSync = container.firestoreSync,
                    aiEngine = container.aiEngine,
                    bulkManager = container.bulkManager,
                    telegramClient = container.telegramClient,
                    telegramService = container.telegramService
                )
            }
        }
    )

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: AppTab.OVERVIEW.route
    val snackbarHostState = remember { SnackbarHostState() }

    val stats by viewModel.overviewStats.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val styles by viewModel.writingStyles.collectAsStateWithLifecycle()
    val studioState by viewModel.studioState.collectAsStateWithLifecycle()
    val conversationMemory by viewModel.conversationMemory.collectAsStateWithLifecycle()
    val bulkJobs by viewModel.bulkJobs.collectAsStateWithLifecycle()
    val previewJobId by viewModel.previewJobId.collectAsStateWithLifecycle()
    val previewLines by viewModel.previewJobLines.collectAsStateWithLifecycle()
    val filteredDict by viewModel.filteredDictionary.collectAsStateWithLifecycle()
    val dictSearch by viewModel.dictSearchQuery.collectAsStateWithLifecycle()
    val dictCategory by viewModel.dictSelectedCategory.collectAsStateWithLifecycle()
    val recentLogs by viewModel.recentLogs.collectAsStateWithLifecycle()
    val isTelegramPolling by viewModel.isTelegramPolling.collectAsStateWithLifecycle()
    val telegramTestResult by viewModel.telegramTestResult.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        AppTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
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
                    NavigationRail {
                        AppTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppTab.OVERVIEW.route,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(AppTab.OVERVIEW.route) {
                        OverviewScreen(
                            stats = stats,
                            settings = settings,
                            isTelegramPolling = isTelegramPolling,
                            recentLogs = recentLogs,
                            onNavigateToStudio = { navigateTab(AppTab.STUDIO.route) },
                            onNavigateToBulk = { navigateTab(AppTab.BULK.route) },
                            onNavigateToLanguageCore = { navigateTab(AppTab.LANGUAGE_CORE.route) }
                        )
                    }
                    composable(AppTab.STUDIO.route) {
                        GeneratorStudioScreen(
                            styles = styles,
                            settings = settings,
                            studioState = studioState,
                            conversationMemory = conversationMemory,
                            onGenerate = viewModel::generateInStudio,
                            onClearMemory = viewModel::clearStudioMemory,
                            onSaveCustomStyle = viewModel::saveCustomStyle
                        )
                    }
                    composable(AppTab.BULK.route) {
                        BulkGeneratorScreen(
                            styles = styles,
                            jobs = bulkJobs,
                            previewJobId = previewJobId,
                            previewLines = previewLines,
                            getJobFiles = viewModel::getJobOutputFiles,
                            onStartBulkJob = viewModel::startBulkJob,
                            onPauseJob = viewModel::pauseBulkJob,
                            onResumeJob = viewModel::resumeBulkJob,
                            onCancelJob = viewModel::cancelBulkJob,
                            onDeleteJob = viewModel::deleteBulkJob,
                            onTogglePreview = viewModel::selectPreviewJob,
                            onSaveFileToUri = viewModel::saveExportedFileToUri
                        )
                    }
                    composable(AppTab.LANGUAGE_CORE.route) {
                        LanguageCoreScreen(
                            entries = filteredDict,
                            totalCount = stats.dictionaryCount,
                            searchQuery = dictSearch,
                            selectedCategory = dictCategory,
                            onSearchChange = viewModel::updateDictSearch,
                            onCategoryChange = viewModel::updateDictCategory,
                            onUpsertEntry = viewModel::upsertDictionaryEntry,
                            onDeleteEntry = viewModel::deleteDictionaryEntry,
                            onImportUri = { uri, name -> viewModel.importDictionaryFromUri(context, uri, name) },
                            onExportUri = { uri, fmt -> viewModel.exportDictionaryToUri(context, uri, fmt) }
                        )
                    }
                    composable(AppTab.SETTINGS.route) {
                        SettingsScreen(
                            userEmail = userEmail,
                            userDisplayName = userDisplayName,
                            settings = settings,
                            isTelegramPolling = isTelegramPolling,
                            telegramTestResult = telegramTestResult,
                            onSaveAiSettings = viewModel::saveAiSettings,
                            onTestAndSaveTelegram = viewModel::testAndSaveTelegramSettings,
                            onToggleTelegramPolling = viewModel::toggleTelegramPolling,
                            onSignOut = {
                                if (isFirebaseAvailable) {
                                    signOutUser(credentialManager, scope)
                                } else {
                                    onExitLocalMode()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
