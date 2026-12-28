package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.accessibility.AgentOverlayMode
import com.example.localization.LocalAppStrings
import com.example.settings.AgentSettingsState
import com.example.settings.SettingsPreferencesRepository
import com.example.ui.theme.LocalAgentColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScreenAgentSettingsSubpage(
    settings: AgentSettingsState,
    isAccessibilityEnabled: Boolean,
    isAccessibilityConnected: Boolean,
    overlayMode: AgentOverlayMode,
    onBuildAccessibilitySettingsIntent: () -> Intent,
    onBuildAppDetailsSettingsIntent: () -> Intent,
    onRefreshCapabilities: () -> Unit,
    onSetLimits: (Int, Int, Int) -> Unit,
    onSetTokenLimits: (Int, Int) -> Unit,
    onSetBehavior: (Long, Boolean, Boolean, String) -> Unit
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current
    val context = LocalContext.current

    val settingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshCapabilities()
    }

    val isReady = isAccessibilityEnabled && isAccessibilityConnected
    val isOverlayRunning = overlayMode == AgentOverlayMode.ACTIVE_EXPANDED ||
        overlayMode == AgentOverlayMode.ACTIVE_MINIMIZED

    var inputTokensText by remember(settings.screenAgentMaxInputTokens) {
        mutableStateOf(settings.screenAgentMaxInputTokens.toString())
    }
    var outputTokensText by remember(settings.screenAgentMaxOutputTokens) {
        mutableStateOf(settings.screenAgentMaxOutputTokens.toString())
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Hero Header Card with real Screen Agent artwork
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                SettingsImageIconBadge(
                    drawableResId = R.drawable.img_agent_screen_1797370006755,
                    contentDescription = strings.settingsScreenAgentTitle,
                    accent = MaterialTheme.colorScheme.secondary,
                    sizeDp = 44.dp,
                    cornerDp = 12.dp
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = strings.settingsScreenAgentTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.screenAgentSettingsDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Accessibility Service Status & Quick Actions
        SettingsGroupContainer(title = strings.screenAgentServiceStatusTitle) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val badgeTint = when {
                    isOverlayRunning || isReady -> agentColors.verified
                    else -> agentColors.warning
                }
                val badgeLabel = when {
                    isOverlayRunning -> strings.agentOverlayRunningBadge
                    isReady -> strings.agentPermissionStatusReady
                    else -> strings.agentPermissionStatusMissing
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SettingsIconBadge(
                        icon = if (isReady || isOverlayRunning) Icons.Default.CheckCircle else Icons.Default.AccessibilityNew,
                        tint = badgeTint
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeTint
                        )
                        Text(
                            text = strings.agentPrivacyNoteDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val intent = onBuildAccessibilitySettingsIntent()
                            runCatching { settingsLauncher.launch(intent) }
                                .onFailure { runCatching { context.startActivity(intent) } }
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("screen_agent_settings_open_accessibility")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.agentOpenAccessibilitySettings)
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = onBuildAppDetailsSettingsIntent()
                            runCatching { settingsLauncher.launch(intent) }
                                .onFailure { runCatching { context.startActivity(intent) } }
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("screen_agent_settings_open_app_info")
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.agentOpenAppInfo)
                    }
                }
            }
        }

        // Execution & UI Tree Limits
        SettingsGroupContainer(title = strings.screenAgentExecutionLimitsTitle) {
            AppAgentStepperRow(
                icon = Icons.Default.FormatListNumbered,
                accent = MaterialTheme.colorScheme.secondary,
                title = strings.screenAgentMaxStepsLabel,
                valueText = "${settings.screenAgentMaxSteps}",
                canDecrement = settings.screenAgentMaxSteps > SettingsPreferencesRepository.MIN_SCREEN_AGENT_STEPS,
                canIncrement = settings.screenAgentMaxSteps < SettingsPreferencesRepository.MAX_SCREEN_AGENT_STEPS,
                onDecrement = {
                    onSetLimits(
                        (settings.screenAgentMaxSteps - 2).coerceAtLeast(SettingsPreferencesRepository.MIN_SCREEN_AGENT_STEPS),
                        settings.screenAgentMaxRetries,
                        settings.screenAgentMaxNodes
                    )
                },
                onIncrement = {
                    onSetLimits(
                        (settings.screenAgentMaxSteps + 2).coerceAtMost(SettingsPreferencesRepository.MAX_SCREEN_AGENT_STEPS),
                        settings.screenAgentMaxRetries,
                        settings.screenAgentMaxNodes
                    )
                },
                testTagPrefix = "screen_agent_steps"
            )
            HorizontalDivider(
                modifier = Modifier.padding(start = 64.dp),
                color = agentColors.cardBorder.copy(alpha = 0.5f)
            )
            AppAgentStepperRow(
                icon = Icons.Default.Refresh,
                accent = agentColors.info,
                title = strings.screenAgentMaxRetriesLabel,
                valueText = "${settings.screenAgentMaxRetries}",
                canDecrement = settings.screenAgentMaxRetries > 1,
                canIncrement = settings.screenAgentMaxRetries < 10,
                onDecrement = {
                    onSetLimits(
                        settings.screenAgentMaxSteps,
                        (settings.screenAgentMaxRetries - 1).coerceAtLeast(1),
                        settings.screenAgentMaxNodes
                    )
                },
                onIncrement = {
                    onSetLimits(
                        settings.screenAgentMaxSteps,
                        (settings.screenAgentMaxRetries + 1).coerceAtMost(10),
                        settings.screenAgentMaxNodes
                    )
                },
                testTagPrefix = "screen_agent_retries"
            )
            HorizontalDivider(
                modifier = Modifier.padding(start = 64.dp),
                color = agentColors.cardBorder.copy(alpha = 0.5f)
            )
            AppAgentStepperRow(
                icon = Icons.Default.AccountTree,
                accent = MaterialTheme.colorScheme.primary,
                title = strings.screenAgentMaxNodesLabel,
                valueText = "${settings.screenAgentMaxNodes}",
                canDecrement = settings.screenAgentMaxNodes > SettingsPreferencesRepository.MIN_SCREEN_AGENT_NODES,
                canIncrement = settings.screenAgentMaxNodes < SettingsPreferencesRepository.MAX_SCREEN_AGENT_NODES,
                onDecrement = {
                    onSetLimits(
                        settings.screenAgentMaxSteps,
                        settings.screenAgentMaxRetries,
                        (settings.screenAgentMaxNodes - 10).coerceAtLeast(SettingsPreferencesRepository.MIN_SCREEN_AGENT_NODES)
                    )
                },
                onIncrement = {
                    onSetLimits(
                        settings.screenAgentMaxSteps,
                        settings.screenAgentMaxRetries,
                        (settings.screenAgentMaxNodes + 10).coerceAtMost(SettingsPreferencesRepository.MAX_SCREEN_AGENT_NODES)
                    )
                },
                testTagPrefix = "screen_agent_max_nodes"
            )
        }

        // Dedicated Screen Agent Token Limits
        SettingsGroupContainer(title = strings.screenAgentTokenLimitsTitle) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = inputTokensText,
                        onValueChange = { inputTokensText = it.filter { ch -> ch.isDigit() } },
                        label = { Text(strings.maxInputTokens) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("screen_agent_input_tokens_field")
                    )
                    OutlinedTextField(
                        value = outputTokensText,
                        onValueChange = { outputTokensText = it.filter { ch -> ch.isDigit() } },
                        label = { Text(strings.maxOutputTokens) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("screen_agent_output_tokens_field")
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(16_000 to 8_192, 32_768 to 16_384, 65_536 to 16_384).forEach { (inVal, outVal) ->
                        FilterChip(
                            selected = settings.screenAgentMaxInputTokens == inVal && settings.screenAgentMaxOutputTokens == outVal,
                            onClick = {
                                inputTokensText = inVal.toString()
                                outputTokensText = outVal.toString()
                                onSetTokenLimits(inVal, outVal)
                            },
                            label = { Text("${inVal / 1000}K / ${outVal / 1000}K") },
                            modifier = Modifier.testTag("screen_agent_token_preset_${inVal}_${outVal}")
                        )
                    }
                }
                Button(
                    onClick = {
                        val inTok = inputTokensText.toIntOrNull()?.coerceIn(8_000, 128_000)
                            ?: settings.screenAgentMaxInputTokens
                        val outTok = outputTokensText.toIntOrNull()?.coerceIn(2_048, 32_768)
                            ?: settings.screenAgentMaxOutputTokens
                        inputTokensText = inTok.toString()
                        outputTokensText = outTok.toString()
                        onSetTokenLimits(inTok, outTok)
                    },
                    modifier = Modifier
                        .align(Alignment.End)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("screen_agent_save_tokens_button")
                ) {
                    Text(strings.save)
                }
            }
        }

        // Cursor & Overlay Behavior
        SettingsGroupContainer(title = strings.screenAgentAutomationTitle) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsIconBadge(icon = Icons.Default.Timer, tint = agentColors.info)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${strings.screenAgentSettleDelayLabel} (${settings.screenAgentActionSettleMs}ms)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = strings.screenAgentSettleDelayDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(150L, 260L, 450L, 700L).forEach { delayMs ->
                        FilterChip(
                            selected = settings.screenAgentActionSettleMs == delayMs,
                            onClick = {
                                onSetBehavior(
                                    delayMs,
                                    settings.screenAgentAutoMinimizeOverlay,
                                    settings.screenAgentShowCursorOverlay,
                                    settings.screenAgentCursorMotionSpeed
                                )
                            },
                            label = { Text("${delayMs}ms") },
                            modifier = Modifier.testTag("screen_agent_settle_preset_$delayMs")
                        )
                    }
                }

                HorizontalDivider(color = agentColors.cardBorder.copy(alpha = 0.5f))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsIconBadge(icon = Icons.Default.Speed, tint = MaterialTheme.colorScheme.secondary)
                    Text(
                        text = strings.screenAgentCursorSpeedLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "FAST" to strings.screenAgentSpeedFast,
                        "NORMAL" to strings.screenAgentSpeedNormal,
                        "SMOOTH" to strings.screenAgentSpeedSmooth
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = settings.screenAgentCursorMotionSpeed == key,
                            onClick = {
                                onSetBehavior(
                                    settings.screenAgentActionSettleMs,
                                    settings.screenAgentAutoMinimizeOverlay,
                                    settings.screenAgentShowCursorOverlay,
                                    key
                                )
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("screen_agent_speed_${key.lowercase()}")
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(start = 64.dp),
                color = agentColors.cardBorder.copy(alpha = 0.5f)
            )
            SettingsPreferenceSwitchRow(
                title = strings.screenAgentAutoMinimizeTitle,
                subtitle = strings.screenAgentAutoMinimizeDesc,
                checked = settings.screenAgentAutoMinimizeOverlay,
                onCheckedChange = { enabled ->
                    onSetBehavior(
                        settings.screenAgentActionSettleMs,
                        enabled,
                        settings.screenAgentShowCursorOverlay,
                        settings.screenAgentCursorMotionSpeed
                    )
                },
                icon = Icons.Default.PictureInPictureAlt,
                accent = MaterialTheme.colorScheme.primary,
                switchTestTag = "screen_agent_auto_minimize_switch"
            )
            HorizontalDivider(
                modifier = Modifier.padding(start = 64.dp),
                color = agentColors.cardBorder.copy(alpha = 0.5f)
            )
            SettingsPreferenceSwitchRow(
                title = strings.screenAgentShowCursorTitle,
                subtitle = strings.screenAgentShowCursorDesc,
                checked = settings.screenAgentShowCursorOverlay,
                onCheckedChange = { enabled ->
                    onSetBehavior(
                        settings.screenAgentActionSettleMs,
                        settings.screenAgentAutoMinimizeOverlay,
                        enabled,
                        settings.screenAgentCursorMotionSpeed
                    )
                },
                icon = Icons.Default.Mouse,
                accent = MaterialTheme.colorScheme.secondary,
                switchTestTag = "screen_agent_show_cursor_switch"
            )
        }
    }
}
