package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.example.ui.components.APP_BUILDER_COMING_SOON
import com.example.ui.components.AgentTabItem
import com.example.ui.components.AgentTabRow
import com.example.ui.components.ComingSoonBadge
import com.example.videoagent.VIDEO_AGENT_VERSION
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.AgentDestination
import com.example.R
import com.example.accessibility.AgentOverlayMode
import com.example.appagent.model.AppProjectSummary
import com.example.localization.LocalAppStrings
import com.example.ui.theme.LocalAgentColors
import com.example.studyagent.STUDY_AGENT_VERSION
import com.example.studyagent.StudyAgentWorkspaceSummary
import com.example.videoagent.VideoWorkspaceSummary

@Composable
fun AgentsHubScreen(
    isAccessibilityEnabled: Boolean,
    isAccessibilityConnected: Boolean,
    overlayMode: AgentOverlayMode,
    activeAppProject: AppProjectSummary?,
    isAppBuilding: Boolean,
    hasConfiguredSttService: Boolean,
    videoWorkspaceSummary: VideoWorkspaceSummary,
    studyWorkspaceSummary: StudyAgentWorkspaceSummary = StudyAgentWorkspaceSummary(),
    onOpenAgent: (AgentDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current

    val screenReady = isAccessibilityEnabled && isAccessibilityConnected
    val screenActive = overlayMode == AgentOverlayMode.ACTIVE_EXPANDED ||
        overlayMode == AgentOverlayMode.ACTIVE_MINIMIZED

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.agentsHubTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.agentsHubSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            // 1. Screen Control Agent Card
            AgentStudioHubCard(
                title = strings.screenAgentName,
                subtitle = strings.agentScreenSubtitle,
                drawableResId = R.drawable.img_agent_screen_1797370006755,
                accentColor = MaterialTheme.colorScheme.secondary,
                statusText = when {
                    screenActive -> strings.agentsHubActiveBadge
                    screenReady -> strings.agentsHubReadyBadge
                    else -> strings.agentsHubNeedsSetupBadge
                },
                statusIsWarning = !screenReady && !screenActive,
                testTag = "hub_card_screen_agent",
                onClick = { onOpenAgent(AgentDestination.AGENT) }
            )

            // 2. App Builder Agent Card
            AgentStudioHubCard(
                title = strings.appBuilderAgentName,
                subtitle = strings.appBuilderEmptyDesc,
                drawableResId = R.drawable.img_agent_app_builder_1797370008179,
                accentColor = agentColors.warning,
                statusText = when {
                    APP_BUILDER_COMING_SOON -> strings.comingSoonBadge
                    isAppBuilding -> strings.appBuilderBuilding
                    activeAppProject != null -> activeAppProject.config.appName
                    else -> strings.agentsHubReadyBadge
                },
                statusIsWarning = APP_BUILDER_COMING_SOON,
                isComingSoon = APP_BUILDER_COMING_SOON,
                testTag = "hub_card_app_agent",
                onClick = { onOpenAgent(AgentDestination.APP_AGENT) }
            )

            // 3. Video Editing Agent Card
            AgentStudioHubCard(
                title = "${strings.videoAgentAgentName} $VIDEO_AGENT_VERSION",
                subtitle = strings.videoAgentEmptyDesc,
                drawableResId = R.drawable.img_agent_video_1797597612837,
                accentColor = MaterialTheme.colorScheme.primary,
                statusText = when {
                    !hasConfiguredSttService -> strings.agentsHubNeedsSetupBadge
                    videoWorkspaceSummary.hasSourceVideo -> videoWorkspaceSummary.sourceFileName.ifBlank { strings.agentsHubActiveBadge }
                    else -> strings.agentsHubReadyBadge
                },
                statusIsWarning = !hasConfiguredSttService,
                testTag = "hub_card_video_agent",
                onClick = { onOpenAgent(AgentDestination.VIDEO_AGENT) }
            )

            // 4. Study Agent Card
            AgentStudioHubCard(
                title = "${strings.studyAgentName} $STUDY_AGENT_VERSION",
                subtitle = strings.studyAgentEmptyDesc,
                drawableResId = R.drawable.img_agent_study_1798490141818,
                accentColor = agentColors.info,
                statusText = when {
                    studyWorkspaceSummary.assetCount > 0 -> "${studyWorkspaceSummary.assetCount} ${strings.studyFilesLabel}"
                    else -> strings.agentsHubReadyBadge
                },
                statusIsWarning = false,
                testTag = "hub_card_study_agent",
                onClick = { onOpenAgent(AgentDestination.STUDY_AGENT) }
            )
        }
    }
}

@Composable
private fun AgentStudioHubCard(
    title: String,
    subtitle: String,
    drawableResId: Int,
    accentColor: Color,
    statusText: String,
    statusIsWarning: Boolean,
    isComingSoon: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isComingSoon) 0.34f else 0.45f)
        ),
        border = BorderStroke(
            1.dp,
            if (isComingSoon) agentColors.warning.copy(alpha = 0.38f) else agentColors.cardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 96.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.5.dp, accentColor.copy(alpha = if (isComingSoon) 0.35f else 0.45f)),
                shadowElevation = if (isComingSoon) 2.dp else 4.dp,
                modifier = Modifier
                    .size(68.dp)
                    .alpha(if (isComingSoon) 0.85f else 1f)
            ) {
                Image(
                    painter = painterResource(id = drawableResId),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(18.dp))
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isComingSoon) {
                        ComingSoonBadge(
                            label = statusText,
                            accentColor = accentColor
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (statusIsWarning) {
                                agentColors.warning.copy(alpha = 0.16f)
                            } else {
                                accentColor.copy(alpha = 0.16f)
                            }
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (statusIsWarning) agentColors.warning else accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isComingSoon) strings.comingSoonBadge else strings.agentsHubOpenStudio,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor
                )
            }

            Icon(
                imageVector = if (isComingSoon) Icons.Default.Schedule else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = if (isComingSoon) strings.comingSoonBadge else strings.agentsHubOpenStudio,
                tint = if (isComingSoon) accentColor.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ActiveAgentSwitcherStrip(
    currentDestination: AgentDestination,
    onSelectDestination: (AgentDestination) -> Unit,
    onBackToHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onBackToHub,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("agent_switcher_back_to_hub")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.agentsHubBackToHub
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple(AgentDestination.AGENT, strings.navAgent, Icons.Default.TouchApp),
                        Triple(AgentDestination.APP_AGENT, strings.navAppAgent, Icons.Default.Android),
                        Triple(AgentDestination.VIDEO_AGENT, strings.navVideoAgent, Icons.Default.MovieCreation),
                        Triple(AgentDestination.STUDY_AGENT, strings.studyAgentName, Icons.Default.School)
                    ).forEach { (dest, label, icon) ->
                        val isComingSoonChip = dest == AgentDestination.APP_AGENT && APP_BUILDER_COMING_SOON
                        FilterChip(
                            selected = !isComingSoonChip && currentDestination == dest,
                            onClick = { onSelectDestination(dest) },
                            leadingIcon = {
                                Icon(
                                    if (isComingSoonChip) Icons.Default.Schedule else icon,
                                    contentDescription = null,
                                    tint = if (isComingSoonChip) agentColors.warning else androidx.compose.ui.graphics.Color.Unspecified,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .alpha(if (isComingSoonChip) 0.78f else 1f)
                                .testTag("agent_switcher_${dest.name.lowercase()}")
                        )
                    }
                }
            }
            HorizontalDivider(color = agentColors.cardBorder.copy(alpha = 0.5f))
        }
    }
}

enum class WorkspaceSubTab {
    TOOLS,
    TASKS,
    MEMORY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceHubScreen(
    selectedSubTab: WorkspaceSubTab,
    onSelectSubTab: (WorkspaceSubTab) -> Unit,
    incompleteTasksCount: Int,
    toolsContent: @Composable () -> Unit,
    tasksContent: @Composable () -> Unit,
    memoryContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val tabs: List<Triple<WorkspaceSubTab, String, ImageVector>> = listOf(
        Triple(WorkspaceSubTab.TOOLS, strings.navTools, Icons.Default.Build),
        Triple(WorkspaceSubTab.TASKS, strings.navTasks, Icons.Default.Checklist),
        Triple(WorkspaceSubTab.MEMORY, strings.navMemory, Icons.Default.Psychology)
    )
    val selectedIndex = tabs.indexOfFirst { it.first == selectedSubTab }.coerceAtLeast(0)

    Column(modifier = modifier.fillMaxSize()) {
        AgentTabRow(
            selectedTabIndex = selectedIndex,
            tabs = tabs.map { (tab, title, icon) ->
                AgentTabItem(
                    label = title,
                    testTag = "workspace_tab_${tab.name.lowercase()}",
                    icon = icon,
                    badgeCount = if (tab == WorkspaceSubTab.TASKS) incompleteTasksCount else 0
                )
            },
            onSelectTab = { idx ->
                tabs.getOrNull(idx)?.first?.let(onSelectSubTab)
            }
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (selectedSubTab) {
                WorkspaceSubTab.TOOLS -> toolsContent()
                WorkspaceSubTab.TASKS -> tasksContent()
                WorkspaceSubTab.MEMORY -> memoryContent()
            }
        }
    }
}
