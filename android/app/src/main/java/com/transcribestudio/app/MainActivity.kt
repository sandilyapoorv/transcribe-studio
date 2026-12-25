package com.transcribestudio.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.transcribestudio.app.data.AppTab
import com.transcribestudio.app.data.LocalTranscript
import com.transcribestudio.app.ui.components.OnDeviceBadge
import com.transcribestudio.app.ui.components.StudioGridBackground
import com.transcribestudio.app.ui.screens.EngineInfoDialog
import com.transcribestudio.app.ui.screens.HistoryScreen
import com.transcribestudio.app.ui.screens.HomeScreen
import com.transcribestudio.app.ui.screens.TranscriptScreen
import com.transcribestudio.app.ui.theme.StudioColors
import com.transcribestudio.app.ui.theme.TranscribeStudioTheme
import com.transcribestudio.app.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pine = 0xFF001713.toInt()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(pine),
            navigationBarStyle = SystemBarStyle.dark(pine),
        )
        handleIncomingIntent(intent)

        setContent {
            TranscribeStudioTheme {
                val state by viewModel.uiState.collectAsState()
                val snackbarHostState = remember { SnackbarHostState() }
                var pendingSaveContent by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(state.statusBanner) {
                    val msg = state.statusBanner
                    if (!msg.isNullOrBlank()) {
                        snackbarHostState.showSnackbar(msg)
                        viewModel.clearBanner()
                    }
                }

                val mediaPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        viewModel.handleSelectedMedia(uri, contentResolver)
                    }
                }

                val createTxtLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("text/plain")
                ) { uri ->
                    val content = pendingSaveContent
                    pendingSaveContent = null
                    if (uri != null && content != null) {
                        runCatching {
                            contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(content.toByteArray(Charsets.UTF_8))
                            } ?: error("Unable to open destination file.")
                        }.onSuccess {
                            viewModel.showBanner("Saved .txt file")
                        }.onFailure { err ->
                            viewModel.showBanner("Save failed: ${err.message}")
                        }
                    }
                }

                val activeTranscript = state.activeTranscript
                if (activeTranscript != null) {
                    TranscriptScreen(
                        transcript = activeTranscript,
                        onBack = viewModel::closeTranscript,
                        onCopy = { text ->
                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Transcript", text))
                            viewModel.showBanner("Copied transcript to clipboard")
                        },
                        onSaveTxt = { item, showTs ->
                            pendingSaveContent = item.textForDisplay(showTs)
                            createTxtLauncher.launch(item.suggestedFileName())
                        },
                        onShareTxt = { item, showTs ->
                            shareTranscriptFile(item, showTs)
                        },
                        onDelete = viewModel::deleteTranscript,
                    )
                } else {
                    StudioGridBackground {
                        Scaffold(
                            containerColor = Color.Transparent,
                            snackbarHost = {
                                SnackbarHost(snackbarHostState) { data ->
                                    Snackbar(
                                        snackbarData = data,
                                        containerColor = StudioColors.AcidLime,
                                        contentColor = StudioColors.InkOnLime,
                                        shape = RoundedCornerShape(8.dp),
                                    )
                                }
                            },
                            topBar = {
                                Column {
                                    TopAppBar(
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = StudioColors.PineBlack.copy(alpha = 0.94f),
                                            titleContentColor = StudioColors.TextPrimary,
                                        ),
                                        title = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    text = "TRANSCRIBE",
                                                    style = MaterialTheme.typography.titleLarge,
                                                    color = StudioColors.TextPrimary,
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(StudioColors.AcidLime)
                                                        .padding(horizontal = 5.dp, vertical = 2.dp),
                                                ) {
                                                    Text(
                                                        text = "STD",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = FontWeight.Black,
                                                        ),
                                                        color = StudioColors.InkOnLime,
                                                    )
                                                }
                                            }
                                        },
                                        actions = {
                                            OnDeviceBadge(
                                                onClick = viewModel::openEngineInfo,
                                                modifier = Modifier.padding(end = 2.dp),
                                            )
                                            IconButton(onClick = viewModel::openEngineInfo) {
                                                Icon(
                                                    Icons.Rounded.Info,
                                                    contentDescription = "Engine info",
                                                    tint = StudioColors.TextSecondary,
                                                )
                                            }
                                        },
                                    )
                                    HorizontalDivider(color = StudioColors.PineBorder)
                                }
                            },
                            bottomBar = {
                                Surface(
                                    color = StudioColors.PineBlack,
                                    border = BorderStroke(1.dp, StudioColors.PineBorder),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .navigationBarsPadding()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        StudioNavButton(
                                            label = "TRANSCRIBE",
                                            icon = Icons.Rounded.Mic,
                                            selected = state.activeTab == AppTab.HOME,
                                            onClick = { viewModel.selectTab(AppTab.HOME) },
                                            modifier = Modifier.weight(1f),
                                        )
                                        StudioNavButton(
                                            label = "LIBRARY (${state.history.size})",
                                            icon = Icons.Rounded.History,
                                            selected = state.activeTab == AppTab.HISTORY,
                                            onClick = { viewModel.selectTab(AppTab.HISTORY) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            },
                        ) { innerPadding ->
                            when (state.activeTab) {
                                AppTab.HOME -> HomeScreen(
                                    state = state,
                                    onSelectInputMode = viewModel::selectInputMode,
                                    onUrlChange = viewModel::updateYouTubeUrl,
                                    onPickFile = {
                                        mediaPicker.launch(arrayOf("audio/*", "video/*"))
                                    },
                                    onClearFile = viewModel::clearSelectedFile,
                                    onPreferCaptionsChange = viewModel::updatePreferCaptions,
                                    onIncludeTimestampsChange = viewModel::updateIncludeTimestamps,
                                    onLanguageChange = viewModel::updateLanguage,
                                    onStartTranscription = viewModel::startTranscription,
                                    onCancelJob = viewModel::cancelActiveJob,
                                    onClearError = viewModel::clearError,
                                    contentPadding = innerPadding,
                                )

                                AppTab.HISTORY -> HistoryScreen(
                                    items = state.history,
                                    onOpenTranscript = viewModel::openTranscript,
                                    onDeleteTranscript = viewModel::deleteTranscript,
                                    contentPadding = innerPadding,
                                )
                            }
                        }
                    }
                }

                if (state.showEngineInfoDialog) {
                    EngineInfoDialog(onDismiss = viewModel::closeEngineInfo)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val type = intent.type.orEmpty()
        when {
            type.startsWith("text/") -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!text.isNullOrBlank()) {
                    viewModel.handleSharedText(text)
                }
            }

            type.startsWith("audio/") || type.startsWith("video/") -> {
                val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) {
                    viewModel.handleSelectedMedia(uri, contentResolver, switchToHome = true)
                }
            }
        }
    }

    private fun shareTranscriptFile(item: LocalTranscript, showTimestamps: Boolean) {
        runCatching {
            val file = viewModel.prepareShareFile(item, showTimestamps)
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, item.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Share transcript (.txt)"))
        }.onFailure { err ->
            viewModel.showBanner("Share failed: ${err.message}")
        }
    }
}

@androidx.compose.runtime.Composable
private fun StudioNavButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) StudioColors.AcidLime else StudioColors.PineSurface,
        border = BorderStroke(
            1.dp,
            if (selected) StudioColors.AcidLime else StudioColors.PineBorderStrong,
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            modifier = Modifier.padding(horizontal = 10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (selected) StudioColors.InkOnLime else StudioColors.TextSecondary,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) StudioColors.InkOnLime else StudioColors.TextSecondary,
            )
        }
    }
}
