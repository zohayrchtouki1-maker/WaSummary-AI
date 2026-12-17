package com.wasummary.ai

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wasummary.ai.ui.MainViewModel
import com.wasummary.ai.ui.screens.BackupScreen
import com.wasummary.ai.ui.screens.DashboardScreen
import com.wasummary.ai.ui.screens.MessagesScreen
import com.wasummary.ai.ui.screens.SettingsScreen
import com.wasummary.ai.ui.theme.WaSummaryTheme
import com.wasummary.ai.util.SummaryNotificationHelper
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val openSummaryIdState = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            WaSummaryTheme(darkTheme = settings.isDarkMode) {
                WaSummaryRoot(
                    viewModel = viewModel,
                    highlightedSummaryId = openSummaryIdState.value,
                    onConsumeHighlight = { openSummaryIdState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val summaryId = intent?.getLongExtra(
            SummaryNotificationHelper.EXTRA_OPEN_SUMMARY_ID,
            -1L
        ) ?: -1L
        if (summaryId > 0L) {
            openSummaryIdState.value = summaryId
        }
    }
}

private enum class NavTab(val label: String, val icon: ImageVector) {
    DASHBOARD("الرئيسية", Icons.Default.AutoAwesome),
    MESSAGES("الرسائل", Icons.Default.Forum),
    BACKUP("النسخ الاحتياطي", Icons.Default.Backup),
    SETTINGS("الإعدادات", Icons.Default.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WaSummaryRoot(
    viewModel: MainViewModel,
    highlightedSummaryId: Long?,
    onConsumeHighlight: () -> Unit
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val summaries by viewModel.summaries.collectAsStateWithLifecycle()
    val allMessages by viewModel.allMessages.collectAsStateWithLifecycle()
    val pendingMessages by viewModel.pendingMessages.collectAsStateWithLifecycle()
    val pendingCount by viewModel.unsummarizedCount.collectAsStateWithLifecycle()
    val totalMessages by viewModel.totalMessageCount.collectAsStateWithLifecycle()
    val totalSummaries by viewModel.totalSummaryCount.collectAsStateWithLifecycle()
    val apiKey by viewModel.apiKey.collectAsStateWithLifecycle()
    val healthStatus by viewModel.healthStatus.collectAsStateWithLifecycle()
    val isSummarizing by viewModel.isSummarizing.collectAsStateWithLifecycle()
    val isTestingConnection by viewModel.isTestingConnection.collectAsStateWithLifecycle()
    val isBackupBusy by viewModel.isBackupBusy.collectAsStateWithLifecycle()
    val dbSizeBytes by viewModel.databaseSizeBytes.collectAsStateWithLifecycle()
    val restoreResult by viewModel.restoreResultDialog.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshHealthStatus()
    }

    LaunchedEffect(highlightedSummaryId) {
        if (highlightedSummaryId != null) {
            selectedTabIndex = 0
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val tabs = NavTab.entries

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "ملخص واتساب الذكي",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTabIndex == index,
                        onClick = {
                            selectedTabIndex = index
                            if (index != 0) onConsumeHighlight()
                        },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (tabs[selectedTabIndex]) {
                NavTab.DASHBOARD -> DashboardScreen(
                    healthStatus = healthStatus,
                    pendingCount = pendingCount,
                    summaries = summaries,
                    isSummarizing = isSummarizing,
                    highlightedSummaryId = highlightedSummaryId,
                    onSummarizeNow = viewModel::summarizeNow,
                    onCopyAllPending = viewModel::copyAllPendingToClipboard,
                    onCopySummary = { text -> viewModel.copyText("ملخص واتساب", text) },
                    onDeleteSummary = viewModel::deleteSummary,
                    onRefreshHealth = viewModel::refreshHealthStatus
                )

                NavTab.MESSAGES -> MessagesScreen(
                    allMessages = allMessages,
                    pendingMessages = pendingMessages,
                    onDeleteMessage = viewModel::deleteMessage,
                    onClearSummarized = viewModel::clearSummarizedMessages,
                    onClearAll = viewModel::clearAllMessages
                )

                NavTab.BACKUP -> BackupScreen(
                    totalMessages = totalMessages,
                    pendingMessages = pendingCount,
                    totalSummaries = totalSummaries,
                    databaseSizeBytes = dbSizeBytes,
                    isBusy = isBackupBusy,
                    restoreResult = restoreResult,
                    generateBackupFilename = viewModel::generateBackupFilename,
                    onExportBackup = viewModel::exportBackup,
                    onImportBackup = viewModel::importBackup,
                    onDismissRestoreDialog = viewModel::dismissRestoreDialog,
                    onClearSummarized = viewModel::clearSummarizedMessages,
                    onClearAllMessages = viewModel::clearAllMessages
                )

                NavTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    savedApiKey = apiKey,
                    healthStatus = healthStatus,
                    isTestingConnection = isTestingConnection,
                    onSaveApiKey = viewModel::saveApiKey,
                    onTestConnection = viewModel::testGeminiConnection,
                    onUpdateModel = viewModel::updateModelName,
                    onUpdateInterval = viewModel::updateIntervalHours,
                    onUpdatePrompt = viewModel::updateSystemPrompt,
                    onResetPrompt = viewModel::resetSystemPrompt,
                    onToggleDarkMode = viewModel::toggleDarkMode,
                    onToggleForegroundService = viewModel::toggleForegroundService,
                    onToggleAutoClear = viewModel::toggleAutoClearSummarized,
                    onAddBlacklist = viewModel::addBlacklistChat,
                    onRemoveBlacklist = viewModel::removeBlacklistChat,
                    onRefreshHealth = viewModel::refreshHealthStatus
                )
            }
        }
    }
}
