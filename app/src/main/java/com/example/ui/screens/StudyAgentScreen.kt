package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.models.FriendlyAgentError
import com.example.data.db.ConversationEntity
import com.example.data.db.MessageEntity
import com.example.data.db.ProviderConnectionEntity
import com.example.data.db.TaskEntity
import com.example.localization.LocalAppStrings
import com.example.planning.AgentActivityUiState
import com.example.settings.AgentSettingsState
import com.example.studyagent.STUDY_AGENT_VERSION
import com.example.studyagent.StudyAgentWorkspaceSummary
import com.example.studyagent.StudyArtifactKind
import com.example.studyagent.StudyAssetItem
import com.example.studyagent.StudyOutputArtifact
import com.example.studyagent.StudyQuiz
import com.example.ui.components.AgentActivityCard
import com.example.ui.components.MarkdownRenderer
import com.example.ui.components.SelectUserMessageTextSheet
import com.example.ui.components.UserMessageActionsDropdown
import com.example.ui.components.copyPlainTextToClipboard
import com.example.ui.components.sharePlainTextIntent
import com.example.ui.theme.LocalAgentColors

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun StudyAgentScreen(
    conversations: List<ConversationEntity>,
    activeConversation: ConversationEntity?,
    messages: List<MessageEntity>,
    assets: List<StudyAssetItem>,
    artifacts: List<StudyOutputArtifact>,
    quizzes: List<StudyQuiz>,
    workspaceSummary: StudyAgentWorkspaceSummary,
    connections: List<ProviderConnectionEntity>,
    activity: AgentActivityUiState,
    isBusy: Boolean,
    settings: AgentSettingsState,
    recoveryTasks: List<TaskEntity>,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onNewConversation: () -> Unit,
    onDeleteConversation: (String) -> Unit,
    onChangeProviderModel: (String, String) -> Unit,
    onSendMessage: (String) -> Unit,
    onRetryError: (String) -> Unit,
    onResumeWithProviderModel: (String, String, String?) -> Unit,
    onStopGeneration: () -> Unit,
    onUploadAssetUri: (Uri) -> Unit,
    onDeleteAsset: (String) -> Unit,
    onSubmitQuizScore: (String, Int) -> Unit,
    onSaveArtifact: (StudyOutputArtifact) -> Unit,
    onBuildShareIntent: (List<String>, String) -> Intent?,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    var inputText by remember { mutableStateOf("") }
    var showSessionsSheet by remember { mutableStateOf(false) }
    var showAssetsSheet by remember { mutableStateOf(false) }
    var showOutputsSheet by remember { mutableStateOf(false) }
    var previewPdfArtifact by remember { mutableStateOf<StudyOutputArtifact?>(null) }
    var previewCardsArtifact by remember { mutableStateOf<StudyOutputArtifact?>(null) }
    var activeQuiz by remember { mutableStateOf<StudyQuiz?>(null) }
    var menuMessageId by remember { mutableStateOf<String?>(null) }
    var selectTextContent by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    val isRunningHere = isBusy && (activity.activeConversationId == null || activity.activeConversationId == activeConversation?.id)

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onUploadAssetUri(uri)
        }
    }

    LaunchedEffect(messages.size, isRunningHere) {
        val total = messages.size + (if (isRunningHere) 1 else 0)
        if (total > 0) {
            runCatching { listState.animateScrollToItem(total - 1) }
        }
    }

    val shareArtifact: (StudyOutputArtifact) -> Unit = { art ->
        val intent = onBuildShareIntent(art.filePaths, art.title)
        if (intent != null) {
            runCatching { context.startActivity(intent) }
        } else {
            onShowSnackbar(strings.studySaveFailedMsg)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Studio Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("study_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.welcomeBack)
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, agentColors.info.copy(alpha = 0.4f)),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_agent_study_1798490141818),
                            contentDescription = strings.studyAgentName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    Spacer(Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeConversation?.title?.takeIf { it.isNotBlank() } ?: "${strings.studyAgentName} $STUDY_AGENT_VERSION",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeConversation?.modelId ?: strings.studyIsolatedBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = agentColors.info,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { showAssetsSheet = true },
                        modifier = Modifier.testTag("study_assets_button")
                    ) {
                        if (workspaceSummary.assetCount > 0) {
                            BadgedBox(badge = { Badge { Text("${workspaceSummary.assetCount}") } }) {
                                Icon(Icons.Default.AttachFile, contentDescription = strings.studyAssetsTitle)
                            }
                        } else {
                            Icon(Icons.Default.AttachFile, contentDescription = strings.studyAssetsTitle)
                        }
                    }

                    IconButton(
                        onClick = { showOutputsSheet = true },
                        modifier = Modifier.testTag("study_outputs_button")
                    ) {
                        val outTotal = workspaceSummary.outputCount + workspaceSummary.quizCount
                        if (outTotal > 0) {
                            BadgedBox(badge = { Badge { Text("$outTotal") } }) {
                                Icon(Icons.Default.FolderOpen, contentDescription = strings.studyOutputsTitle)
                            }
                        } else {
                            Icon(Icons.Default.FolderOpen, contentDescription = strings.studyOutputsTitle)
                        }
                    }

                    IconButton(
                        onClick = { showSessionsSheet = true },
                        modifier = Modifier.testTag("study_history_button")
                    ) {
                        Icon(Icons.Default.History, contentDescription = strings.studyHistoryTitle)
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("study_settings_button")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = strings.navSettings)
                    }
                }
                HorizontalDivider(color = agentColors.cardBorder.copy(alpha = 0.45f))
            }
        }

        // Main Workspace / Messages Stream
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (messages.isEmpty() && !isRunningHere) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        border = BorderStroke(2.dp, agentColors.info.copy(alpha = 0.4f)),
                        shadowElevation = 6.dp,
                        modifier = Modifier.size(96.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_agent_study_1798490141818),
                            contentDescription = strings.studyAgentName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(26.dp))
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "${strings.studyAgentName} $STUDY_AGENT_VERSION",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = strings.studyAgentEmptyDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))

                    // Upload CTA Pill
                    Surface(
                        onClick = { documentPicker.launch(arrayOf("application/pdf", "text/plain")) },
                        shape = RoundedCornerShape(16.dp),
                        color = agentColors.info.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, agentColors.info.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("study_empty_upload_cta")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, tint = agentColors.info)
                            Text(
                                text = strings.studyEmptyUploadHint,
                                style = MaterialTheme.typography.labelLarge,
                                color = agentColors.info,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            strings.studyQuickPromptQuiz,
                            strings.studyQuickPromptPdf,
                            strings.studyQuickPromptCards
                        ).forEach { prompt ->
                            AssistChip(
                                onClick = { inputText = prompt },
                                label = { Text(prompt, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Quick workspace bar showing asset / output counts
                    if (assets.isNotEmpty() || artifacts.isNotEmpty() || quizzes.isNotEmpty()) {
                        item(key = "study_strip") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, agentColors.cardBorder.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "PDF/TXT: ${assets.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = agentColors.info,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "• ${strings.studyQuizzesLabel}: ${quizzes.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "• ${strings.studyFilesLabel}: ${artifacts.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { showOutputsSheet = true }) {
                                        Text(strings.studyOpenOutputsShort)
                                    }
                                }
                            }
                        }
                    }

                    // Inline latest interactive quiz & artifact cards
                    if (quizzes.isNotEmpty()) {
                        item(key = "study_latest_quiz_${quizzes.first().id}") {
                            val latestQuiz = quizzes.first()
                            Card(
                                onClick = { activeQuiz = latestQuiz },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.Quiz, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(latestQuiz.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        val sc = latestQuiz.lastScorePercent?.let { " • $it%" } ?: ""
                                        Text("${latestQuiz.questions.size} Q$sc", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(strings.studyStartQuizButton, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    if (artifacts.isNotEmpty()) {
                        item(key = "study_latest_art_${artifacts.first().id}") {
                            val latestArt = artifacts.first()
                            val isCards = latestArt.kind == StudyArtifactKind.GRAPHIC_CARDS
                            Card(
                                onClick = {
                                    if (isCards) previewCardsArtifact = latestArt
                                    else previewPdfArtifact = latestArt
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = agentColors.info.copy(alpha = 0.1f)),
                                border = BorderStroke(1.dp, agentColors.info.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isCards) Icons.Default.Image else Icons.Default.PictureAsPdf,
                                        contentDescription = null,
                                        tint = if (isCards) agentColors.info else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(latestArt.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${latestArt.themeId} • ${latestArt.pageCount} ${if (isCards) "cards" else "p"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(strings.studyPreviewButton, style = MaterialTheme.typography.labelLarge, color = agentColors.info, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    items(messages, key = { it.id }) { msg ->
                        when (msg.role) {
                            "user" -> {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = if (isRtl) Alignment.CenterStart else Alignment.CenterEnd
                                ) {
                                    Box {
                                        Surface(
                                            shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .widthIn(max = 310.dp)
                                                .clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                                                .combinedClickable(
                                                    onClick = {},
                                                    onLongClick = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        menuMessageId = msg.id
                                                    }
                                                )
                                                .testTag("study_user_message_${msg.id}")
                                        ) {
                                            Text(
                                                text = msg.content,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                            )
                                        }
                                        UserMessageActionsDropdown(
                                            expanded = menuMessageId == msg.id,
                                            onDismiss = { menuMessageId = null },
                                            onSelectText = { selectTextContent = msg.content },
                                            onCopy = {
                                                if (copyPlainTextToClipboard(context, msg.content)) {
                                                    onShowSnackbar(strings.copied)
                                                }
                                            },
                                            onShare = {
                                                sharePlainTextIntent(context, msg.content, strings.share)
                                            }
                                        )
                                    }
                                }
                            }

                            "error" -> {
                                val parsed = FriendlyAgentError.fromJsonOrNull(msg.thinkingSummary)
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = parsed?.message ?: msg.content,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(onClick = { onRetryError(msg.id) }) {
                                                Text(strings.retryTask)
                                            }
                                        }
                                    }
                                }
                            }

                            else -> {
                                Surface(
                                    shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, agentColors.cardBorder.copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(modifier = Modifier.padding(14.dp)) {
                                        MarkdownRenderer(markdown = msg.content)
                                    }
                                }
                            }
                        }
                    }

                    if (isRunningHere) {
                        item(key = "study_active_indicator") {
                            AgentActivityCard(
                                activity = activity,
                                animationsEnabled = settings.animationsEnabled
                            )
                        }
                    }
                }
            }
        }

        // Bottom Composer
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = { documentPicker.launch(arrayOf("application/pdf", "text/plain")) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("study_composer_upload_button")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = strings.studyUploadButton, tint = agentColors.info)
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text(strings.studyComposerPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = agentColors.cardBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("study_composer_input")
                )

                if (isRunningHere) {
                    IconButton(
                        onClick = onStopGeneration,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .testTag("study_stop_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = strings.stop, tint = MaterialTheme.colorScheme.error)
                    }
                } else {
                    IconButton(
                        onClick = {
                            val trimmed = inputText.trim()
                            if (trimmed.isNotEmpty()) {
                                onSendMessage(trimmed)
                                inputText = ""
                            }
                        },
                        enabled = inputText.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (inputText.isNotBlank()) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .testTag("study_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = strings.send,
                            tint = if (inputText.isNotBlank()) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showSessionsSheet) {
        StudySessionsSheet(
            conversations = conversations,
            activeConversationId = activeConversation?.id,
            onSelect = onSelectConversation,
            onCreateNew = onNewConversation,
            onDelete = onDeleteConversation,
            onDismiss = { showSessionsSheet = false }
        )
    }

    if (showAssetsSheet) {
        StudyAssetsSheet(
            assets = assets,
            onUploadClick = { documentPicker.launch(arrayOf("application/pdf", "text/plain")) },
            onDeleteAsset = onDeleteAsset,
            onDismiss = { showAssetsSheet = false }
        )
    }

    if (showOutputsSheet) {
        StudyOutputsSheet(
            artifacts = artifacts,
            quizzes = quizzes,
            onPreviewArtifact = { art ->
                showOutputsSheet = false
                if (art.kind == StudyArtifactKind.GRAPHIC_CARDS) previewCardsArtifact = art
                else previewPdfArtifact = art
            },
            onSaveArtifact = onSaveArtifact,
            onShareArtifact = shareArtifact,
            onOpenQuiz = { activeQuiz = it },
            onDismiss = { showOutputsSheet = false }
        )
    }

    previewPdfArtifact?.let { art ->
        StudyPdfPreviewDialog(
            artifact = art,
            onShare = { shareArtifact(art) },
            onSave = { onSaveArtifact(art) },
            onDismiss = { previewPdfArtifact = null }
        )
    }

    previewCardsArtifact?.let { art ->
        StudyGraphicCardsPreviewDialog(
            artifact = art,
            onShare = { shareArtifact(art) },
            onSave = { onSaveArtifact(art) },
            onDismiss = { previewCardsArtifact = null }
        )
    }

    activeQuiz?.let { quiz ->
        StudyQuizPlayerDialog(
            quiz = quiz,
            onQuizCompleted = { pct -> onSubmitQuizScore(quiz.id, pct) },
            onExportPdf = { q ->
                val path = q.pdfPath ?: return@StudyQuizPlayerDialog
                val art = artifacts.firstOrNull { it.quizId == q.id } ?: StudyOutputArtifact(
                    id = "quiz_pdf_${q.id}",
                    conversationId = q.conversationId,
                    kind = StudyArtifactKind.QUIZ_PDF,
                    title = q.title,
                    subtitle = q.subject,
                    themeId = q.themeId,
                    filePaths = listOf(path),
                    pageCount = 1,
                    createdAt = q.createdAt,
                    quizId = q.id
                )
                activeQuiz = null
                previewPdfArtifact = art
            },
            onDismiss = { activeQuiz = null }
        )
    }

    selectTextContent?.let { text ->
        SelectUserMessageTextSheet(
            selectedText = text,
            onCopyAll = {
                if (copyPlainTextToClipboard(context, it)) {
                    onShowSnackbar(strings.copied)
                }
            },
            onDismiss = { selectTextContent = null }
        )
    }
}
