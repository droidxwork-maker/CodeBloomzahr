package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.models.AgentErrorMapper
import com.example.ai.models.FriendlyAgentError
import com.example.ai.models.ProviderType
import com.example.videoagent.VIDEO_AGENT_VERSION
import com.example.data.db.ConversationEntity
import com.example.data.db.MessageEntity
import com.example.data.db.ProviderConnectionEntity
import com.example.data.db.TaskEntity
import com.example.localization.BidiUtils
import com.example.localization.LocalAppStrings
import com.example.planning.AgentActivityUiState
import com.example.planning.ToolCardUi
import com.example.settings.AgentSettingsState
import com.example.ui.components.AddEditProviderDialog
import com.example.ui.components.AgentActivityCard
import com.example.ui.components.AgentErrorCard
import com.example.ui.components.ChatTopEdgeFade
import com.example.ui.components.CompletedToolsSummarySection
import com.example.ui.components.FloatingAgentComposerCard
import com.example.ui.components.FloatingComposerOverlay
import com.example.ui.components.MarkdownRenderer
import com.example.ui.components.ProviderModelPickerSheet
import com.example.ui.components.SelectUserMessageTextSheet
import com.example.ui.components.UserMessageActionsDropdown
import com.example.ui.components.copyPlainTextToClipboard
import com.example.ui.components.sharePlainTextIntent
import com.example.ui.theme.LocalAgentColors
import com.example.videoagent.OfflineVideoAsset
import com.example.videoagent.VideoRenderState
import com.example.videoagent.VideoWorkspaceSummary
import org.json.JSONArray

@Composable
fun VideoAgentScreen(
    settings: AgentSettingsState,
    conversations: List<ConversationEntity>,
    currentConversation: ConversationEntity?,
    messages: List<MessageEntity>,
    connections: List<ProviderConnectionEntity>,
    activity: AgentActivityUiState,
    recoveryTasks: List<TaskEntity>,
    hasConfiguredSttService: Boolean,
    workspaceSummary: VideoWorkspaceSummary,
    renderState: VideoRenderState,
    offlineAssets: List<OfflineVideoAsset>,
    onSelectConversation: (String) -> Unit,
    onCreateNewConversation: () -> Unit,
    onDeleteConversation: (String) -> Unit,
    onSelectProviderModel: (String, String) -> Unit,
    onSendMessage: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onRetryFailedMessage: (String) -> Unit,
    onResumeRecoveryTask: (TaskEntity) -> Unit,
    onDismissRecoveryBanner: () -> Unit,
    onSwitchModelAndResume: (connectionId: String, modelId: String, errorMessageId: String?) -> Unit,
    onSaveProvider: (
        id: String?,
        type: ProviderType,
        displayName: String,
        rawKey: String?,
        baseUrl: String,
        endpointPath: String,
        defaultModelId: String,
        setAsDefault: Boolean,
        fallbackModelId: String
    ) -> Unit,
    onImportVideoUri: (Uri) -> Unit,
    onImportAudioAssetUri: (Uri) -> Unit,
    onDeleteOfflineAsset: (String) -> Unit,
    onRenderMp4: () -> Unit,
    onSaveRenderedToGallery: () -> Unit,
    onBuildShareIntent: () -> Intent?,
    onAcknowledgeTokenNotice: () -> Unit,
    onNavigateToSttSettings: () -> Unit,
    onNavigateToVideoAgentSettings: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current
    val context = LocalContext.current

    var inputText by remember { mutableStateOf("") }
    var deckExpanded by remember { mutableStateOf(true) }
    var showSessionsSheet by remember { mutableStateOf(false) }
    var showAssetsSheet by remember { mutableStateOf(false) }
    var showProviderPicker by remember { mutableStateOf(false) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var pendingErrorSwitchMessageId by remember { mutableStateOf<String?>(null) }
    var textSelectionTarget by remember { mutableStateOf<String?>(null) }
    var composerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val bottomContentPadding = (with(density) { composerHeightPx.toDp() }.coerceAtLeast(144.dp)) + 6.dp
    val emptyScrollState = rememberScrollState()

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImportVideoUri(uri)
    }

    val audioAssetLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) onImportAudioAssetUri(uri)
    }

    val launchVideoPicker = {
        videoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
        )
    }

    val activeConnection = remember(connections, currentConversation) {
        connections.firstOrNull { it.id == currentConversation?.providerConnectionId }
            ?: connections.firstOrNull { it.isDefault }
            ?: connections.firstOrNull()
    }
    val activeModelId = currentConversation?.modelId
        ?: activeConnection?.defaultModelId
        ?: "gemini-2.5-flash"
    val missingApiKey = activeConnection == null ||
        (activeConnection.providerType in listOf("GEMINI_KEY", "OPENAI", "ANTHROPIC", "MISTRAL", "GROQ", "OPENROUTER") &&
            activeConnection.maskedApiKey.isBlank())

    val isCurrentSessionActive = activity.isActive &&
        currentConversation != null &&
        activity.activeConversationId == currentConversation.id

    val listState = rememberLazyListState()
    val showTopFade by remember(messages.isEmpty(), isCurrentSessionActive, listState, emptyScrollState) {
        derivedStateOf {
            if (messages.isEmpty() && !isCurrentSessionActive) {
                emptyScrollState.canScrollBackward
            } else {
                listState.canScrollBackward
            }
        }
    }
    LaunchedEffect(messages.size, activity.streamingText) {
        val total = messages.size + if (isCurrentSessionActive) 1 else 0
        if (total > 0) {
            runCatching { listState.animateScrollToItem(total - 1) }
        }
    }

    if (!settings.videoAgentTokenNoticeAcknowledged) {
        AlertDialog(
            onDismissRequest = onAcknowledgeTokenNotice,
            icon = {
                Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            },
            title = { Text(strings.videoAgentTokenNoticeTitle) },
            text = { Text(strings.videoAgentTokenNoticeBody) },
            confirmButton = {
                Button(
                    onClick = onAcknowledgeTokenNotice,
                    modifier = Modifier.testTag("video_agent_token_notice_ok")
                ) {
                    Text(strings.videoAgentTokenNoticeAcknowledge)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onAcknowledgeTokenNotice()
                        onNavigateToVideoAgentSettings()
                    }
                ) {
                    Text(strings.navSettings)
                }
            },
            modifier = Modifier.testTag("video_agent_token_notice_dialog")
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isCompactPhone = maxWidth < 380.dp
        Column(modifier = Modifier.fillMaxSize()) {
        // Top Header Strip
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("video_agent_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.agentsHubBackToHub
                        )
                    }
                }
                IconButton(
                    onClick = { showSessionsSheet = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("video_agent_sessions_button")
                ) {
                    Icon(Icons.Default.History, contentDescription = strings.videoAgentHistory)
                }

                Surface(
                    onClick = { showProviderPicker = true },
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, agentColors.cardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 42.dp)
                        .testTag("video_agent_model_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MovieCreation,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentConversation?.title ?: strings.videoAgentTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "v$VIDEO_AGENT_VERSION • ${activeConnection?.displayName ?: strings.providerLabel} • $activeModelId",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = strings.selectProviderModel,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = { showAssetsSheet = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("video_agent_assets_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (offlineAssets.isNotEmpty()) {
                                Badge {
                                    Text(offlineAssets.size.toString())
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = strings.videoAgentAssetLibraryTitle
                        )
                    }
                }

                IconButton(
                    onClick = onCreateNewConversation,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("video_agent_new_session_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = strings.videoAgentNewChat)
                }

                IconButton(
                    onClick = onNavigateToVideoAgentSettings,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("video_agent_settings_button")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = strings.settingsVideoAgentTitle)
                }
            }
        }

        // Hard-Gate STT Banner when no Speech-to-Text provider is configured
        if (!hasConfiguredSttService) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_agent_stt_gate_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MicOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.videoAgentSttRequiredBannerTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = strings.videoAgentSttRequiredBannerBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Button(
                        onClick = onNavigateToSttSettings,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("video_agent_open_stt_settings_button")
                    ) {
                        Text(strings.videoAgentOpenSttSettings)
                    }
                }
            }
        }

        // Missing LLM API key banner
        if (missingApiKey && activeConnection != null) {
            Surface(
                color = agentColors.warning.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${activeConnection.displayName}: ${strings.providerNotConfigured}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showApiKeyDialog = true }) {
                        Text(strings.edit)
                    }
                }
            }
        }

        // Recovery banner for interrupted Video Agent tasks
        if (recoveryTasks.isNotEmpty()) {
            val firstTask = recoveryTasks.first()
            Surface(
                color = agentColors.warning.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.incompleteTasksBanner,
                            style = MaterialTheme.typography.labelMedium,
                            color = agentColors.warning,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = firstTask.title,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = { onResumeRecoveryTask(firstTask) }) {
                        Text(strings.resumeTask)
                    }
                    IconButton(
                        onClick = onDismissRecoveryBanner,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Close, contentDescription = strings.close, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Video Studio Player & Export Deck
        VideoStudioDeckCard(
            summary = workspaceSummary,
            renderState = renderState,
            expanded = deckExpanded,
            onToggleExpanded = { deckExpanded = !deckExpanded },
            onPickVideo = launchVideoPicker,
            onRenderMp4 = onRenderMp4,
            onSaveToGallery = onSaveRenderedToGallery,
            onShareRendered = {
                val shareIntent = onBuildShareIntent()
                if (shareIntent != null) {
                    runCatching {
                        context.startActivity(Intent.createChooser(shareIntent, strings.videoAgentShare))
                    }.onFailure { err ->
                        onShowSnackbar(err.localizedMessage ?: "Cannot share video")
                    }
                }
            },
            onShowPreviewFrame = { showPreviewDialog = true }
        )

        // Conversation Stream / Empty State
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty() && !isCurrentSessionActive) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(emptyScrollState)
                        .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = bottomContentPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .size(78.dp)
                            .testTag("video_agent_hero_icon")
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_agent_video_1797597612837),
                            contentDescription = strings.videoAgentAgentName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(22.dp))
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.videoAgentAgentName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier.testTag("video_agent_version_badge")
                            ) {
                                Text(
                                    text = VIDEO_AGENT_VERSION,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = strings.videoAgentEmptyTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.videoAgentEmptyDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.widthIn(max = 560.dp)
                    )

                    Column(
                        modifier = Modifier.widthIn(max = 580.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            strings.videoAgentQuickPrompt1,
                            strings.videoAgentQuickPrompt2,
                            strings.videoAgentQuickPrompt3
                        ).forEachIndexed { idx, prompt ->
                            Surface(
                                onClick = {
                                    if (hasConfiguredSttService) {
                                        onSendMessage(prompt)
                                    } else {
                                        onShowSnackbar(strings.videoAgentSttRequiredGateMessage)
                                    }
                                },
                                enabled = hasConfiguredSttService,
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(
                                    alpha = if (hasConfiguredSttService) 0.65f else 0.3f
                                ),
                                border = BorderStroke(1.dp, agentColors.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("video_agent_quick_prompt_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = if (hasConfiguredSttService) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 16.dp, bottom = bottomContentPadding),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            VideoAgentMessageCard(
                                message = msg,
                                fallbackModelId = activeModelId,
                                animationsEnabled = settings.animationsEnabled,
                                onRetryFailedMessage = {
                                    if (missingApiKey) {
                                        showApiKeyDialog = true
                                    } else {
                                        onRetryFailedMessage(msg.id)
                                    }
                                },
                                onSwitchProviderModel = {
                                    pendingErrorSwitchMessageId = msg.id
                                    showProviderPicker = true
                                },
                                onOpenSettings = onNavigateToVideoAgentSettings,
                                onCopyUserMessage = { text ->
                                    if (copyPlainTextToClipboard(context, text)) {
                                        onShowSnackbar(strings.copied)
                                    }
                                },
                                onShareUserMessage = { text ->
                                    sharePlainTextIntent(context, text, strings.share)
                                },
                                onSelectUserMessageText = { text ->
                                    textSelectionTarget = text
                                },
                                modifier = Modifier.widthIn(max = 780.dp)
                            )
                        }
                    }

                    if (isCurrentSessionActive) {
                        item(key = "video_agent_live_activity") {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 780.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AgentActivityCard(
                                        activity = activity,
                                        animationsEnabled = settings.animationsEnabled
                                    )
                                    if (activity.streamingText.isNotBlank()) {
                                        MarkdownRenderer(
                                            markdown = activity.streamingText,
                                            textColor = MaterialTheme.colorScheme.onBackground,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // Smooth scroll-aware fade beneath the top toolbar / deck
            ChatTopEdgeFade(
                visible = showTopFade,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // Floating Prompt Composer matching ChatScreen
            FloatingComposerOverlay(
                isCompactPhone = isCompactPhone,
                onHeightMeasured = { composerHeightPx = it },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                FloatingAgentComposerCard(
                    inputText = inputText,
                    onInputChange = { inputText = it },
                    placeholder = if (hasConfiguredSttService) {
                        strings.videoAgentPlaceholder
                    } else {
                        strings.videoAgentSttRequiredBannerTitle
                    },
                    canSend = inputText.isNotBlank() && hasConfiguredSttService,
                    isGenerating = isCurrentSessionActive,
                    isCompactPhone = isCompactPhone,
                    inputTestTag = "video_agent_prompt_input",
                    sendTestTag = "video_agent_send_button",
                    stopTestTag = "video_agent_stop_button",
                    onSend = {
                        val msg = inputText.trim()
                        if (msg.isNotEmpty()) {
                            if (!hasConfiguredSttService) {
                                onShowSnackbar(strings.videoAgentSttRequiredGateMessage)
                            } else {
                                inputText = ""
                                onSendMessage(msg)
                            }
                        }
                    },
                    onStop = onStopGeneration,
                    trailingActions = {
                        IconButton(
                            onClick = launchVideoPicker,
                            modifier = Modifier.testTag("video_agent_composer_attach_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AttachFile,
                                contentDescription = strings.videoAgentPickVideo,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            }
        }
        }
    }

    if (showSessionsSheet) {
        VideoAgentSessionsSheet(
            conversations = conversations,
            currentConversationId = currentConversation?.id,
            onSelectConversation = onSelectConversation,
            onCreateNewConversation = onCreateNewConversation,
            onDeleteConversation = onDeleteConversation,
            onDismiss = { showSessionsSheet = false }
        )
    }

    if (showAssetsSheet) {
        VideoAssetLibrarySheet(
            assets = offlineAssets,
            onImportAudio = { audioAssetLauncher.launch("audio/*") },
            onDeleteAsset = onDeleteOfflineAsset,
            onUseAssetInPrompt = { asset ->
                val ref = "[Asset ID: ${asset.id}, title: \"${asset.title}\"]"
                inputText = if (inputText.isBlank()) ref else "$inputText $ref"
                showAssetsSheet = false
            },
            onDismiss = { showAssetsSheet = false }
        )
    }

    val previewPath = workspaceSummary.latestPreviewFramePath
    if (showPreviewDialog && !previewPath.isNullOrBlank()) {
        VideoPreviewFrameDialog(
            imagePath = previewPath,
            onDismiss = { showPreviewDialog = false }
        )
    }

    textSelectionTarget?.let { selectedText ->
        SelectUserMessageTextSheet(
            selectedText = selectedText,
            onCopyAll = { text ->
                if (copyPlainTextToClipboard(context, text)) {
                    onShowSnackbar(strings.copied)
                }
            },
            onDismiss = { textSelectionTarget = null }
        )
    }

    if (showProviderPicker) {
        ProviderModelPickerSheet(
            connections = connections,
            selectedConnectionId = activeConnection?.id.orEmpty(),
            selectedModelId = activeModelId,
            onSelect = { connId, modelId ->
                val errId = pendingErrorSwitchMessageId
                pendingErrorSwitchMessageId = null
                if (errId != null) {
                    onSwitchModelAndResume(connId, modelId, errId)
                } else {
                    onSelectProviderModel(connId, modelId)
                }
            },
            onDismiss = {
                pendingErrorSwitchMessageId = null
                showProviderPicker = false
            }
        )
    }

    if (showApiKeyDialog && activeConnection != null) {
        AddEditProviderDialog(
            initialConnection = activeConnection,
            onSave = onSaveProvider,
            onDismiss = { showApiKeyDialog = false }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoAgentMessageCard(
    message: MessageEntity,
    fallbackModelId: String,
    animationsEnabled: Boolean,
    onRetryFailedMessage: () -> Unit,
    onSwitchProviderModel: () -> Unit,
    onOpenSettings: () -> Unit,
    onCopyUserMessage: (String) -> Unit,
    onShareUserMessage: (String) -> Unit,
    onSelectUserMessageText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val toolCards = remember(message.toolCallsJson) { parseVideoAgentToolCards(message.toolCallsJson) }

    val isError = message.role == "error" ||
        (message.role == "assistant" && message.content.startsWith("**Error:**"))

    when {
        isError -> {
            val friendly = remember(message.id, message.thinkingSummary, message.content, strings) {
                FriendlyAgentError.fromJsonOrNull(message.thinkingSummary)
                    ?: AgentErrorMapper.classifyThrowable(
                        throwable = null,
                        rawMessage = message.content.removePrefix("**Error:**").trim(),
                        strings = strings,
                        isRtl = isRtl
                    )
            }
            AgentErrorCard(
                error = friendly,
                onRetry = onRetryFailedMessage,
                onOpenSettings = onOpenSettings,
                onSwitchProviderModel = onSwitchProviderModel,
                isAutoResumeEnabled = true,
                modifier = modifier.fillMaxWidth()
            )
        }

        message.role == "user" -> {
            val haptic = LocalHapticFeedback.current
            var showUserMenu by remember(message.id) { mutableStateOf(false) }
            val bubbleShape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = 20.dp,
                bottomEnd = 6.dp
            )

            Box(
                modifier = modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd
            ) {
                Box {
                    Surface(
                        shape = bubbleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .clip(bubbleShape)
                            .combinedClickable(
                                onClick = {},
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showUserMenu = true
                                }
                            )
                            .testTag("video_user_message_bubble_${message.id}")
                    ) {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }

                    UserMessageActionsDropdown(
                        expanded = showUserMenu,
                        onDismiss = { showUserMenu = false },
                        onSelectText = { onSelectUserMessageText(message.content) },
                        onCopy = { onCopyUserMessage(message.content) },
                        onShare = { onShareUserMessage(message.content) }
                    )
                }
            }
        }

        else -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (toolCards.isNotEmpty()) {
                    CompletedToolsSummarySection(
                        toolCards = toolCards,
                        animationsEnabled = animationsEnabled
                    )
                }
                if (message.content.isNotBlank()) {
                    Text(
                        text = message.modelId?.takeIf { it.isNotBlank() } ?: fallbackModelId,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    MarkdownRenderer(
                        markdown = message.content,
                        textColor = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (message.tokenInput > 0 || message.tokenOutput > 0) {
                    val tokSummary = BidiUtils.isolateLtrToken("${message.tokenInput}+${message.tokenOutput} tok", isRtl)
                    Text(
                        text = tokSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

private fun parseVideoAgentToolCards(json: String?): List<ToolCardUi> {
    if (json.isNullOrBlank()) return emptyList()
    val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        ToolCardUi(
            callId = o.optString("callId"),
            toolId = o.optString("toolId"),
            category = o.optString("category"),
            description = o.optString("description"),
            status = o.optString("status"),
            durationMs = o.optLong("durationMs"),
            summary = o.optString("summary"),
            verificationStatus = o.optString("verificationStatus"),
            argumentsPreview = o.optString("argumentsPreview"),
            outputPreview = o.optString("outputPreview"),
            evidenceSummary = o.optString("evidenceSummary")
        )
    }
}
