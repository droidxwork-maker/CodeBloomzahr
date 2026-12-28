package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.localization.LocalAppStrings
import com.example.settings.AgentSettingsState
import com.example.settings.SettingsPreferencesRepository
import com.example.studyagent.STUDY_AGENT_VERSION
import com.example.studyagent.StudyThemeStyle
import com.example.ui.theme.LocalAgentColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyAgentSettingsSubpage(
    settings: AgentSettingsState,
    onSetLimits: (Int, Int) -> Unit,
    onSetTokenLimits: (Int, Int) -> Unit,
    onSetDefaults: (Boolean, String, Int, Boolean) -> Unit,
    onSavedSnackbar: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current

    var maxSteps by remember(settings.studyAgentMaxSteps) { mutableIntStateOf(settings.studyAgentMaxSteps) }
    var maxRetries by remember(settings.studyAgentMaxRetries) { mutableIntStateOf(settings.studyAgentMaxRetries) }
    var maxInText by remember(settings.studyAgentMaxInputTokens) { mutableStateOf(settings.studyAgentMaxInputTokens.toString()) }
    var maxOutText by remember(settings.studyAgentMaxOutputTokens) { mutableStateOf(settings.studyAgentMaxOutputTokens.toString()) }
    var webSearchEnabled by remember(settings.studyAgentWebSearchEnabled) { mutableStateOf(settings.studyAgentWebSearchEnabled) }
    var selectedTheme by remember(settings.studyAgentDefaultTheme) { mutableStateOf(settings.studyAgentDefaultTheme) }
    var defaultQuizCount by remember(settings.studyAgentDefaultQuizCount) { mutableIntStateOf(settings.studyAgentDefaultQuizCount) }
    var autoSaveGallery by remember(settings.studyAgentAutoSaveGallery) { mutableStateOf(settings.studyAgentAutoSaveGallery) }

    LaunchedEffect(
        settings.studyAgentMaxSteps,
        settings.studyAgentMaxRetries,
        settings.studyAgentMaxInputTokens,
        settings.studyAgentMaxOutputTokens,
        settings.studyAgentWebSearchEnabled,
        settings.studyAgentDefaultTheme,
        settings.studyAgentDefaultQuizCount,
        settings.studyAgentAutoSaveGallery
    ) {
        maxSteps = settings.studyAgentMaxSteps
        maxRetries = settings.studyAgentMaxRetries
        maxInText = settings.studyAgentMaxInputTokens.toString()
        maxOutText = settings.studyAgentMaxOutputTokens.toString()
        webSearchEnabled = settings.studyAgentWebSearchEnabled
        selectedTheme = settings.studyAgentDefaultTheme
        defaultQuizCount = settings.studyAgentDefaultQuizCount
        autoSaveGallery = settings.studyAgentAutoSaveGallery
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Hero card with original Study Agent artwork
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
            border = BorderStroke(1.dp, agentColors.info.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, agentColors.info.copy(alpha = 0.45f)),
                    shadowElevation = 3.dp,
                    modifier = Modifier.size(62.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_agent_study_1798490141818),
                        contentDescription = strings.studyAgentName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(16.dp))
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "${strings.studyAgentName} $STUDY_AGENT_VERSION",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.studyAgentSettingsSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Execution Limits
        SettingsGroupContainer(title = strings.studySettingsLimitsTitle) {
            Column {
                AppAgentStepperRow(
                    icon = Icons.Default.Tune,
                    accent = agentColors.info,
                    title = strings.studySettingsMaxStepsTitle,
                    valueText = "$maxSteps",
                    canDecrement = maxSteps > SettingsPreferencesRepository.MIN_STUDY_AGENT_STEPS,
                    canIncrement = maxSteps < SettingsPreferencesRepository.MAX_STUDY_AGENT_STEPS,
                    onDecrement = {
                        val next = (maxSteps - 2).coerceIn(
                            SettingsPreferencesRepository.MIN_STUDY_AGENT_STEPS,
                            SettingsPreferencesRepository.MAX_STUDY_AGENT_STEPS
                        )
                        maxSteps = next
                        onSetLimits(next, maxRetries)
                    },
                    onIncrement = {
                        val next = (maxSteps + 2).coerceIn(
                            SettingsPreferencesRepository.MIN_STUDY_AGENT_STEPS,
                            SettingsPreferencesRepository.MAX_STUDY_AGENT_STEPS
                        )
                        maxSteps = next
                        onSetLimits(next, maxRetries)
                    },
                    testTagPrefix = "study_settings_max_steps"
                )
                HorizontalDivider(color = agentColors.cardBorder.copy(alpha = 0.4f))
                AppAgentStepperRow(
                    icon = Icons.Default.Refresh,
                    accent = agentColors.warning,
                    title = strings.studySettingsMaxRetriesTitle,
                    valueText = "$maxRetries",
                    canDecrement = maxRetries > 1,
                    canIncrement = maxRetries < 8,
                    onDecrement = {
                        val next = (maxRetries - 1).coerceIn(1, 8)
                        maxRetries = next
                        onSetLimits(maxSteps, next)
                    },
                    onIncrement = {
                        val next = (maxRetries + 1).coerceIn(1, 8)
                        maxRetries = next
                        onSetLimits(maxSteps, next)
                    },
                    testTagPrefix = "study_settings_max_retries"
                )
            }
        }

        // Dedicated Token Limits
        SettingsGroupContainer(title = strings.studySettingsTokenLimitsTitle) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = maxInText,
                        onValueChange = { raw -> maxInText = raw.filter { it.isDigit() } },
                        label = { Text(strings.inputTokensLabel) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("study_settings_max_input_tokens")
                    )
                    OutlinedTextField(
                        value = maxOutText,
                        onValueChange = { raw -> maxOutText = raw.filter { it.isDigit() } },
                        label = { Text(strings.outputTokensLabel) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("study_settings_max_output_tokens")
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "16K / 4K" to (16_000 to 4_096),
                        "24K / 8K" to (24_000 to 8_192),
                        "48K / 16K" to (48_000 to 16_384)
                    ).forEach { (label, pair) ->
                        OutlinedButton(
                            onClick = {
                                maxInText = pair.first.toString()
                                maxOutText = pair.second.toString()
                                onSetTokenLimits(pair.first, pair.second)
                                onSavedSnackbar(strings.settingsSaved)
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                Button(
                    onClick = {
                        val inVal = (maxInText.toIntOrNull() ?: 24_000).coerceIn(8_000, 128_000)
                        val outVal = (maxOutText.toIntOrNull() ?: 8_192).coerceIn(2_048, 32_768)
                        maxInText = inVal.toString()
                        maxOutText = outVal.toString()
                        onSetTokenLimits(inVal, outVal)
                        onSavedSnackbar(strings.settingsSaved)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("study_settings_save_tokens_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.save)
                }
            }
        }

        // Studio Defaults & Web Search Isolation
        SettingsGroupContainer(title = strings.studySettingsDefaultsTitle) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.studySettingsWebSearchTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = strings.studySettingsWebSearchDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = webSearchEnabled,
                        onCheckedChange = { checked ->
                            webSearchEnabled = checked
                            onSetDefaults(checked, selectedTheme, defaultQuizCount, autoSaveGallery)
                        },
                        modifier = Modifier.testTag("study_settings_web_search_switch")
                    )
                }

                HorizontalDivider(color = agentColors.cardBorder.copy(alpha = 0.4f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.studySettingsAutoSaveTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = strings.studySettingsAutoSaveDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoSaveGallery,
                        onCheckedChange = { checked ->
                            autoSaveGallery = checked
                            onSetDefaults(webSearchEnabled, selectedTheme, defaultQuizCount, checked)
                        },
                        modifier = Modifier.testTag("study_settings_auto_save_switch")
                    )
                }

                HorizontalDivider(color = agentColors.cardBorder.copy(alpha = 0.4f))

                AppAgentStepperRow(
                    icon = Icons.Default.Quiz,
                    accent = agentColors.info,
                    title = strings.studySettingsQuizCountTitle,
                    valueText = "$defaultQuizCount",
                    canDecrement = defaultQuizCount > SettingsPreferencesRepository.MIN_STUDY_AGENT_QUIZ_COUNT,
                    canIncrement = defaultQuizCount < SettingsPreferencesRepository.MAX_STUDY_AGENT_QUIZ_COUNT,
                    onDecrement = {
                        val next = (defaultQuizCount - 1).coerceIn(
                            SettingsPreferencesRepository.MIN_STUDY_AGENT_QUIZ_COUNT,
                            SettingsPreferencesRepository.MAX_STUDY_AGENT_QUIZ_COUNT
                        )
                        defaultQuizCount = next
                        onSetDefaults(webSearchEnabled, selectedTheme, next, autoSaveGallery)
                    },
                    onIncrement = {
                        val next = (defaultQuizCount + 1).coerceIn(
                            SettingsPreferencesRepository.MIN_STUDY_AGENT_QUIZ_COUNT,
                            SettingsPreferencesRepository.MAX_STUDY_AGENT_QUIZ_COUNT
                        )
                        defaultQuizCount = next
                        onSetDefaults(webSearchEnabled, selectedTheme, next, autoSaveGallery)
                    },
                    testTagPrefix = "study_settings_quiz_count"
                )

                HorizontalDivider(color = agentColors.cardBorder.copy(alpha = 0.4f))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.studySettingsThemeTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudyThemeStyle.entries.forEach { theme ->
                            val isSelected = selectedTheme.equals(theme.id, ignoreCase = true)
                            val primarySwatch = Color(theme.primaryHex)
                            val bgSwatch = Color(theme.bgHex)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else agentColors.cardBorder
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        selectedTheme = theme.id
                                        onSetDefaults(webSearchEnabled, theme.id, defaultQuizCount, autoSaveGallery)
                                    }
                                    .testTag("study_theme_chip_${theme.id.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(bgSwatch),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(11.dp)
                                                .clip(CircleShape)
                                                .background(primarySwatch)
                                        )
                                    }
                                    Text(
                                        text = theme.id,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
