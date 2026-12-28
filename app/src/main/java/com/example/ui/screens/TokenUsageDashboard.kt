package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.UsageLedgerEntity
import com.example.localization.AppStrings
import com.example.localization.BidiUtils
import com.example.localization.LocalAppStrings
import com.example.settings.AgentSettingsState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAgentColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class UsageRangeFilter(val daysBack: Int?) {
    TODAY(0),
    DAYS_7(7),
    DAYS_30(30),
    ALL(null)
}

private data class AgentUsageStats(
    val agentType: String,
    val label: String,
    val color: Color,
    val inputTokens: Long,
    val outputTokens: Long,
    val cachedTokens: Long,
    val totalTokens: Long,
    val requestCount: Int,
    val reportedCount: Int,
    val peakInput: Int,
    val peakOutput: Int,
    val maxInputLimit: Int,
    val maxOutputLimit: Int,
    val drawableRes: Int? = null
) {
    val avgPerRequest: Long get() = if (requestCount > 0) totalTokens / requestCount else 0L
    val isNearInputLimit: Boolean get() = maxInputLimit > 0 && peakInput >= (maxInputLimit * 0.85f).roundToInt()
    val isNearOutputLimit: Boolean get() = maxOutputLimit > 0 && peakOutput >= (maxOutputLimit * 0.85f).roundToInt()
}

private data class TrendBucket(
    val key: String,
    val label: String,
    val chatTokens: Long,
    val screenTokens: Long,
    val videoTokens: Long,
    val studyTokens: Long,
    val appTokens: Long
) {
    val totalTokens: Long get() = chatTokens + screenTokens + videoTokens + studyTokens + appTokens
}

private data class ModelUsageSummary(
    val modelId: String,
    val totalTokens: Long,
    val requestCount: Int
)

internal fun formatCompactTokens(value: Long): String {
    val absVal = if (value < 0L) 0L else value
    return when {
        absVal >= 1_000_000L -> String.format(Locale.US, "%.2fM", absVal / 1_000_000.0)
        absVal >= 10_000L -> String.format(Locale.US, "%.1fK", absVal / 1_000.0)
        absVal >= 1_000L -> String.format(Locale.US, "%.2fK", absVal / 1_000.0)
        else -> absVal.toString()
    }
}

private fun formatExactTokens(value: Long): String = String.format(Locale.US, "%,d", value)

private fun startOfDayMillis(daysAgo: Int): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    if (daysAgo > 0) {
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
    }
    return cal.timeInMillis
}

private fun agentShortLabel(agentType: String, strings: AppStrings): String = when (agentType) {
    UsageLedgerEntity.AGENT_TYPE_SCREEN_AGENT -> strings.usageAgentScreenLabel
    UsageLedgerEntity.AGENT_TYPE_VIDEO_AGENT -> strings.usageAgentVideoLabel
    UsageLedgerEntity.AGENT_TYPE_STUDY_AGENT -> strings.usageAgentStudyLabel
    UsageLedgerEntity.AGENT_TYPE_APP_AGENT -> strings.usageAgentAppLabel
    else -> strings.usageAgentChatLabel
}

private fun normalizeAgentType(raw: String): String = when (raw) {
    UsageLedgerEntity.AGENT_TYPE_SCREEN_AGENT,
    UsageLedgerEntity.AGENT_TYPE_VIDEO_AGENT,
    UsageLedgerEntity.AGENT_TYPE_STUDY_AGENT,
    UsageLedgerEntity.AGENT_TYPE_APP_AGENT -> raw
    else -> UsageLedgerEntity.AGENT_TYPE_CHAT
}

private fun entryTotalTokens(entry: UsageLedgerEntity): Long {
    val sumInOut = entry.inputTokens.toLong() + entry.outputTokens.toLong()
    return maxOf(entry.totalTokens.toLong(), sumInOut).coerceAtLeast(0L)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TokenUsageDashboardSection(
    usageLedger: List<UsageLedgerEntity>,
    settings: AgentSettingsState,
    onClearUsageLedger: () -> Unit
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val chatColor = MaterialTheme.colorScheme.primary
    val screenColor = agentColors.verified
    val videoColor = agentColors.warning
    val studyColor = agentColors.info
    val appColor = MaterialTheme.colorScheme.tertiary

    var selectedRange by remember { mutableStateOf(UsageRangeFilter.ALL) }
    var selectedAgentFilter by remember { mutableStateOf<String?>(null) }
    var selectedBucketIndex by remember(selectedRange) { mutableStateOf<Int?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filteredEntries = remember(usageLedger, selectedRange) {
        val cutoff = when (val days = selectedRange.daysBack) {
            null -> 0L
            0 -> startOfDayMillis(0)
            else -> startOfDayMillis(days - 1)
        }
        if (cutoff == 0L) usageLedger else usageLedger.filter { it.timestamp >= cutoff }
    }

    val totalIn = remember(filteredEntries) { filteredEntries.sumOf { it.inputTokens.toLong() } }
    val totalOut = remember(filteredEntries) { filteredEntries.sumOf { it.outputTokens.toLong() } }
    val totalCached = remember(filteredEntries) { filteredEntries.sumOf { it.cachedTokens.toLong() } }
    val grandTotal = remember(filteredEntries) { filteredEntries.sumOf { entryTotalTokens(it) } }
    val reportedCount = remember(filteredEntries) { filteredEntries.count { it.usageConfidence == "REPORTED" } }
    val reportedRatio = remember(filteredEntries, reportedCount) {
        if (filteredEntries.isEmpty()) 0 else ((reportedCount * 100f) / filteredEntries.size).roundToInt()
    }

    val agentStatsList = remember(filteredEntries, settings, strings, chatColor, screenColor, videoColor, studyColor, appColor) {
        val grouped = filteredEntries.groupBy { normalizeAgentType(it.agentType) }

        fun buildStat(
            type: String,
            label: String,
            color: Color,
            maxIn: Int,
            maxOut: Int,
            drawableRes: Int? = null
        ): AgentUsageStats {
            val rows = grouped[type].orEmpty()
            return AgentUsageStats(
                agentType = type,
                label = label,
                color = color,
                inputTokens = rows.sumOf { it.inputTokens.toLong() },
                outputTokens = rows.sumOf { it.outputTokens.toLong() },
                cachedTokens = rows.sumOf { it.cachedTokens.toLong() },
                totalTokens = rows.sumOf { entryTotalTokens(it) },
                requestCount = rows.size,
                reportedCount = rows.count { it.usageConfidence == "REPORTED" },
                peakInput = rows.maxOfOrNull { it.inputTokens } ?: 0,
                peakOutput = rows.maxOfOrNull { it.outputTokens } ?: 0,
                maxInputLimit = maxIn,
                maxOutputLimit = maxOut,
                drawableRes = drawableRes
            )
        }

        val core = listOf(
            buildStat(
                type = UsageLedgerEntity.AGENT_TYPE_CHAT,
                label = strings.usageAgentChatLabel,
                color = chatColor,
                maxIn = settings.maxInputTokens,
                maxOut = settings.maxOutputTokens
            ),
            buildStat(
                type = UsageLedgerEntity.AGENT_TYPE_SCREEN_AGENT,
                label = strings.usageAgentScreenLabel,
                color = screenColor,
                maxIn = settings.screenAgentMaxInputTokens,
                maxOut = settings.screenAgentMaxOutputTokens,
                drawableRes = R.drawable.img_agent_screen_1797370006755
            ),
            buildStat(
                type = UsageLedgerEntity.AGENT_TYPE_VIDEO_AGENT,
                label = strings.usageAgentVideoLabel,
                color = videoColor,
                maxIn = settings.videoAgentMaxInputTokens,
                maxOut = settings.videoAgentMaxOutputTokens,
                drawableRes = R.drawable.img_agent_video_1797597612837
            ),
            buildStat(
                type = UsageLedgerEntity.AGENT_TYPE_STUDY_AGENT,
                label = strings.usageAgentStudyLabel,
                color = studyColor,
                maxIn = settings.studyAgentMaxInputTokens,
                maxOut = settings.studyAgentMaxOutputTokens,
                drawableRes = R.drawable.img_agent_study_1798490141818
            )
        )
        val appRows = grouped[UsageLedgerEntity.AGENT_TYPE_APP_AGENT].orEmpty()
        if (appRows.isNotEmpty()) {
            core + buildStat(
                type = UsageLedgerEntity.AGENT_TYPE_APP_AGENT,
                label = strings.usageAgentAppLabel,
                color = appColor,
                maxIn = settings.appAgentMaxInputTokens,
                maxOut = settings.appAgentMaxOutputTokens,
                drawableRes = R.drawable.img_agent_app_builder_1797370008179
            )
        } else {
            core
        }
    }

    val trendBuckets = remember(filteredEntries, selectedRange) {
        buildTrendBuckets(filteredEntries, selectedRange)
    }

    val topModels = remember(filteredEntries) {
        filteredEntries
            .groupBy { it.modelId.ifBlank { "unknown" } }
            .map { (model, rows) ->
                ModelUsageSummary(
                    modelId = model,
                    totalTokens = rows.sumOf { entryTotalTokens(it) },
                    requestCount = rows.size
                )
            }
            .sortedByDescending { it.totalTokens }
            .take(5)
    }

    val ledgerEntries = remember(filteredEntries, selectedAgentFilter) {
        val base = if (selectedAgentFilter == null) {
            filteredEntries
        } else {
            filteredEntries.filter { normalizeAgentType(it.agentType) == selectedAgentFilter }
        }
        base.take(15)
    }

    val timeFormatter = remember { SimpleDateFormat("MMM d • HH:mm", Locale.US) }

    SettingsGroupContainer(title = strings.usageDashboardTitle) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header row + Reset action
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsIconBadge(icon = Icons.Default.Insights, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.usageDashboardTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.usageDashboardSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (usageLedger.isNotEmpty()) {
                    TextButton(
                        onClick = { showClearConfirm = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("usage_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = strings.usageClearAction,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(strings.usageClearAction, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Time range filter chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val rangeOptions = listOf(
                    UsageRangeFilter.TODAY to strings.usageRangeToday,
                    UsageRangeFilter.DAYS_7 to strings.usageRange7d,
                    UsageRangeFilter.DAYS_30 to strings.usageRange30d,
                    UsageRangeFilter.ALL to strings.usageRangeAll
                )
                rangeOptions.forEach { (range, label) ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { selectedRange = range },
                        label = { Text(label) },
                        modifier = Modifier.testTag("usage_range_${range.name.lowercase(Locale.US)}")
                    )
                }
            }

            if (filteredEntries.isEmpty()) {
                // Clean Empty State
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, agentColors.cardBorder.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.BarChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Text(
                            text = strings.usageNoDataTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = strings.usageNoDataDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                // Hero KPI Card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("usage_hero_summary")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = strings.totalTokensLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = BidiUtils.isolateLtrToken(formatCompactTokens(grandTotal), isRtl),
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = BidiUtils.isolateLtrToken("${formatExactTokens(grandTotal)} tok", isRtl),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (reportedRatio >= 70) {
                                    agentColors.verified.copy(alpha = 0.16f)
                                } else {
                                    agentColors.warning.copy(alpha = 0.16f)
                                }
                            ) {
                                Text(
                                    text = BidiUtils.isolateLtrToken("$reportedRatio%", isRtl) + " " + strings.usageAccuracyReportedRatio,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (reportedRatio >= 70) agentColors.verified else agentColors.warning,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DashboardMetricTile(
                                label = strings.inputTokensLabel,
                                value = formatCompactTokens(totalIn),
                                isRtl = isRtl,
                                modifier = Modifier.weight(1f)
                            )
                            DashboardMetricTile(
                                label = strings.outputTokensLabel,
                                value = formatCompactTokens(totalOut),
                                isRtl = isRtl,
                                modifier = Modifier.weight(1f)
                            )
                            DashboardMetricTile(
                                label = if (totalCached > 0L) strings.usageCachedTokensLabel else strings.usageRequestsLabel,
                                value = if (totalCached > 0L) formatCompactTokens(totalCached) else filteredEntries.size.toString(),
                                isRtl = isRtl,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (totalCached > 0L) {
                            Text(
                                text = "${strings.usageRequestsLabel}: ${BidiUtils.isolateLtrToken(filteredEntries.size.toString(), isRtl)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Donut Share Chart Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, agentColors.cardBorder.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = strings.usageShareChartTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        val activeStat = agentStatsList.firstOrNull { it.agentType == selectedAgentFilter }
                        val centerValue = activeStat?.totalTokens ?: grandTotal
                        val centerLabel = activeStat?.label ?: strings.totalTokensLabel

                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val sideBySide = maxWidth >= 380.dp
                            if (sideBySide) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                                ) {
                                    AgentShareDonutChart(
                                        stats = agentStatsList,
                                        grandTotal = grandTotal,
                                        selectedAgentType = selectedAgentFilter,
                                        centerValue = formatCompactTokens(centerValue),
                                        centerLabel = centerLabel,
                                        animationsEnabled = settings.animationsEnabled,
                                        isRtl = isRtl,
                                        modifier = Modifier.size(136.dp)
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        agentStatsList.forEach { stat ->
                                            val pct = if (grandTotal > 0L) (stat.totalTokens * 100f / grandTotal).roundToInt() else 0
                                            DonutLegendRow(
                                                stat = stat,
                                                percent = pct,
                                                isSelected = selectedAgentFilter == stat.agentType,
                                                isRtl = isRtl,
                                                onClick = {
                                                    selectedAgentFilter = if (selectedAgentFilter == stat.agentType) null else stat.agentType
                                                }
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    AgentShareDonutChart(
                                        stats = agentStatsList,
                                        grandTotal = grandTotal,
                                        selectedAgentType = selectedAgentFilter,
                                        centerValue = formatCompactTokens(centerValue),
                                        centerLabel = centerLabel,
                                        animationsEnabled = settings.animationsEnabled,
                                        isRtl = isRtl,
                                        modifier = Modifier.size(144.dp)
                                    )
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        agentStatsList.forEach { stat ->
                                            val pct = if (grandTotal > 0L) (stat.totalTokens * 100f / grandTotal).roundToInt() else 0
                                            DonutLegendRow(
                                                stat = stat,
                                                percent = pct,
                                                isSelected = selectedAgentFilter == stat.agentType,
                                                isRtl = isRtl,
                                                onClick = {
                                                    selectedAgentFilter = if (selectedAgentFilter == stat.agentType) null else stat.agentType
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Stacked Trend Bar Chart Card
                if (trendBuckets.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, agentColors.cardBorder.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.usageTrendChartTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = strings.usageTapBarHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            StackedUsageBarChart(
                                buckets = trendBuckets,
                                chatColor = chatColor,
                                screenColor = screenColor,
                                videoColor = videoColor,
                                studyColor = studyColor,
                                appColor = appColor,
                                selectedIndex = selectedBucketIndex,
                                animationsEnabled = settings.animationsEnabled,
                                isRtl = isRtl,
                                onSelectBucket = { idx ->
                                    selectedBucketIndex = if (selectedBucketIndex == idx) null else idx
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                            )

                            val inspected = selectedBucketIndex?.let { trendBuckets.getOrNull(it) }
                            AnimatedVisibility(visible = inspected != null) {
                                inspected?.let { bucket ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = BidiUtils.isolateLtrToken(bucket.label, isRtl),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = BidiUtils.isolateLtrToken("${formatExactTokens(bucket.totalTokens)} tok", isRtl),
                                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                BucketBreakdownPill(strings.usageAgentChatLabel, bucket.chatTokens, chatColor, isRtl)
                                                BucketBreakdownPill(strings.usageAgentScreenLabel, bucket.screenTokens, screenColor, isRtl)
                                                BucketBreakdownPill(strings.usageAgentVideoLabel, bucket.videoTokens, videoColor, isRtl)
                                                BucketBreakdownPill(strings.usageAgentStudyLabel, bucket.studyTokens, studyColor, isRtl)
                                                if (bucket.appTokens > 0L) {
                                                    BucketBreakdownPill(strings.usageAgentAppLabel, bucket.appTokens, appColor, isRtl)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Per-Agent Breakdown & Limit Comparison Cards
                Text(
                    text = strings.usageAgentBreakdownTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    agentStatsList.forEach { stat ->
                        val shareFraction = if (grandTotal > 0L) {
                            (stat.totalTokens.toFloat() / grandTotal.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        AgentUsageBreakdownCard(
                            stat = stat,
                            shareFraction = shareFraction,
                            isSelected = selectedAgentFilter == stat.agentType,
                            animationsEnabled = settings.animationsEnabled,
                            isRtl = isRtl,
                            onClick = {
                                selectedAgentFilter = if (selectedAgentFilter == stat.agentType) null else stat.agentType
                            }
                        )
                    }
                }

                // Top Models Breakdown
                if (topModels.isNotEmpty()) {
                    val topMax = topModels.maxOf { it.totalTokens }.coerceAtLeast(1L)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, agentColors.cardBorder.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = strings.usageTopModelsTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            topModels.forEach { model ->
                                val ratio = (model.totalTokens.toFloat() / topMax.toFloat()).coerceIn(0f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = BidiUtils.isolateLtrToken(model.modelId, isRtl),
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = BidiUtils.isolateLtrToken(
                                                "${formatCompactTokens(model.totalTokens)} • ${model.requestCount}",
                                                isRtl
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(ratio.coerceAtLeast(0.03f))
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Filterable Recent Requests Ledger
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, agentColors.cardBorder.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = strings.usageRecentRequestsTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = selectedAgentFilter == null,
                                onClick = { selectedAgentFilter = null },
                                label = { Text(strings.usageAllAgentsFilter) }
                            )
                            agentStatsList.forEach { stat ->
                                FilterChip(
                                    selected = selectedAgentFilter == stat.agentType,
                                    onClick = {
                                        selectedAgentFilter = if (selectedAgentFilter == stat.agentType) null else stat.agentType
                                    },
                                    label = { Text(stat.label) }
                                )
                            }
                        }

                        ledgerEntries.forEachIndexed { idx, entry ->
                            if (idx > 0) {
                                HorizontalDivider(color = agentColors.cardBorder.copy(alpha = 0.4f))
                            }
                            val normType = normalizeAgentType(entry.agentType)
                            val dotColor = when (normType) {
                                UsageLedgerEntity.AGENT_TYPE_SCREEN_AGENT -> screenColor
                                UsageLedgerEntity.AGENT_TYPE_VIDEO_AGENT -> videoColor
                                UsageLedgerEntity.AGENT_TYPE_STUDY_AGENT -> studyColor
                                UsageLedgerEntity.AGENT_TYPE_APP_AGENT -> appColor
                                else -> chatColor
                            }
                            val confBadge = if (entry.usageConfidence == "REPORTED") {
                                strings.realUsageBadge
                            } else {
                                strings.estimatedBadge
                            }
                            val timeLabel = remember(entry.timestamp) { timeFormatter.format(Date(entry.timestamp)) }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = BidiUtils.isolateLtrToken(entry.modelId, isRtl),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${agentShortLabel(normType, strings)} • ${BidiUtils.isolateLtrToken(timeLabel, isRtl)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = BidiUtils.isolateLtrToken("${entry.inputTokens}+${entry.outputTokens}", isRtl),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = confBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (entry.usageConfidence == "REPORTED") {
                                            agentColors.verified
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(strings.usageClearConfirmTitle) },
            text = { Text(strings.usageClearConfirmBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        selectedAgentFilter = null
                        selectedBucketIndex = null
                        onClearUsageLedger()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("usage_reset_confirm_button")
                ) {
                    Text(strings.usageClearAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun DashboardMetricTile(
    label: String,
    value: String,
    isRtl: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = BidiUtils.isolateLtrToken(value, isRtl),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AgentShareDonutChart(
    stats: List<AgentUsageStats>,
    grandTotal: Long,
    selectedAgentType: String?,
    centerValue: String,
    centerLabel: String,
    animationsEnabled: Boolean,
    isRtl: Boolean,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val sweepProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = if (animationsEnabled) tween(650, easing = FastOutSlowInEasing) else tween(0),
        label = "donut_sweep"
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 18.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Butt)
            )

            if (grandTotal > 0L) {
                var startAngle = -90f
                val nonZero = stats.filter { it.totalTokens > 0L }
                val gapAngle = if (nonZero.size > 1) 2.5f else 0f
                nonZero.forEach { stat ->
                    val rawSweep = (stat.totalTokens.toFloat() / grandTotal.toFloat()) * 360f * sweepProgress
                    val drawSweep = (rawSweep - gapAngle).coerceAtLeast(1f)
                    val isDimmed = selectedAgentType != null && selectedAgentType != stat.agentType
                    drawArc(
                        color = if (isDimmed) stat.color.copy(alpha = 0.25f) else stat.color,
                        startAngle = startAngle,
                        sweepAngle = drawSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(
                            width = if (selectedAgentType == stat.agentType) strokePx * 1.15f else strokePx,
                            cap = StrokeCap.Butt
                        )
                    )
                    startAngle += rawSweep
                }
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            Text(
                text = BidiUtils.isolateLtrToken(centerValue, isRtl),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DonutLegendRow(
    stat: AgentUsageStats,
    percent: Int,
    isSelected: Boolean,
    isRtl: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) stat.color.copy(alpha = 0.14f) else Color.Transparent,
        border = if (isSelected) BorderStroke(1.dp, stat.color.copy(alpha = 0.5f)) else null,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(stat.color)
            )
            Text(
                text = stat.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = BidiUtils.isolateLtrToken("${formatCompactTokens(stat.totalTokens)} ($percent%)", isRtl),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StackedUsageBarChart(
    buckets: List<TrendBucket>,
    chatColor: Color,
    screenColor: Color,
    videoColor: Color,
    studyColor: Color,
    appColor: Color,
    selectedIndex: Int?,
    animationsEnabled: Boolean,
    isRtl: Boolean,
    onSelectBucket: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val maxTotal = remember(buckets) { buckets.maxOfOrNull { it.totalTokens }?.coerceAtLeast(1L) ?: 1L }
    val growth by animateFloatAsState(
        targetValue = 1f,
        animationSpec = if (animationsEnabled) tween(550, easing = FastOutSlowInEasing) else tween(0),
        label = "bar_growth"
    )

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = BidiUtils.isolateLtrToken(formatCompactTokens(maxTotal), isRtl),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = labelColor
            )
            Text(
                text = BidiUtils.isolateLtrToken(formatCompactTokens(maxTotal / 2L), isRtl),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = labelColor.copy(alpha = 0.65f)
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(buckets) {
                    detectTapGestures { offset ->
                        if (buckets.isNotEmpty() && size.width > 0) {
                            val slotW = size.width.toFloat() / buckets.size
                            val idx = (offset.x / slotW).toInt().coerceIn(0, buckets.lastIndex)
                            onSelectBucket(idx)
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            // Horizontal gridlines
            listOf(0f, 0.5f, 1f).forEach { frac ->
                val y = h * frac
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (buckets.isEmpty()) return@Canvas
            val slotW = w / buckets.size
            val barW = (slotW * 0.58f).coerceIn(6.dp.toPx(), 32.dp.toPx())
            val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())

            buckets.forEachIndexed { idx, bucket ->
                val centerX = slotW * idx + slotW / 2f
                val left = centerX - barW / 2f
                if (selectedIndex == idx) {
                    drawRoundRect(
                        color = gridColor.copy(alpha = 0.35f),
                        topLeft = Offset(slotW * idx + 1.dp.toPx(), 0f),
                        size = Size((slotW - 2.dp.toPx()).coerceAtLeast(1f), h),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }

                var currentBottom = h
                val segments = listOf(
                    bucket.chatTokens to chatColor,
                    bucket.screenTokens to screenColor,
                    bucket.videoTokens to videoColor,
                    bucket.studyTokens to studyColor,
                    bucket.appTokens to appColor
                ).filter { it.first > 0L }

                segments.forEachIndexed { segIdx, (tokens, color) ->
                    val segH = ((tokens.toFloat() / maxTotal.toFloat()) * h * growth).coerceAtLeast(2.dp.toPx())
                    val top = (currentBottom - segH).coerceAtLeast(0f)
                    val isTopSeg = segIdx == segments.lastIndex
                    if (isTopSeg) {
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(left, top),
                            size = Size(barW, (currentBottom - top).coerceAtLeast(1f)),
                            cornerRadius = corner
                        )
                    } else {
                        drawRect(
                            color = color,
                            topLeft = Offset(left, top),
                            size = Size(barW, (currentBottom - top).coerceAtLeast(1f))
                        )
                    }
                    currentBottom = top
                }
            }
        }

        // X-axis labels (show up to 6 evenly spaced labels to prevent crowding)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val step = (buckets.size / 5).coerceAtLeast(1)
            buckets.forEachIndexed { idx, bucket ->
                val show = idx == 0 || idx == buckets.lastIndex || idx % step == 0
                if (show) {
                    Text(
                        text = BidiUtils.isolateLtrToken(bucket.label, isRtl),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selectedIndex == idx) MaterialTheme.colorScheme.primary else labelColor,
                        fontWeight = if (selectedIndex == idx) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun BucketBreakdownPill(
    label: String,
    tokens: Long,
    color: Color,
    isRtl: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = "$label: ${BidiUtils.isolateLtrToken(formatCompactTokens(tokens), isRtl)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgentUsageBreakdownCard(
    stat: AgentUsageStats,
    shareFraction: Float,
    isSelected: Boolean,
    animationsEnabled: Boolean,
    isRtl: Boolean,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current
    val animatedShare by animateFloatAsState(
        targetValue = shareFraction,
        animationSpec = if (animationsEnabled) tween(500, easing = FastOutSlowInEasing) else tween(0),
        label = "agent_share_bar"
    )
    val sharePct = (shareFraction * 100f).roundToInt()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) stat.color.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) stat.color.copy(alpha = 0.65f) else agentColors.cardBorder.copy(alpha = 0.65f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("usage_agent_card_${stat.agentType.lowercase(Locale.US)}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (stat.drawableRes != null) {
                    SettingsImageIconBadge(
                        drawableResId = stat.drawableRes,
                        contentDescription = stat.label,
                        accent = stat.color,
                        sizeDp = 38.dp,
                        cornerDp = 11.dp
                    )
                } else {
                    SettingsIconBadge(icon = Icons.Default.Forum, tint = stat.color)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stat.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (stat.isNearInputLimit || stat.isNearOutputLimit) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = agentColors.warning.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WarningAmber,
                                        contentDescription = strings.usageNearLimitBadge,
                                        tint = agentColors.warning,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = strings.usageNearLimitBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = agentColors.warning,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "${stat.requestCount} ${strings.usageRequestsLabel} • ${BidiUtils.isolateLtrToken("$sharePct%", isRtl)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = BidiUtils.isolateLtrToken(formatCompactTokens(stat.totalTokens), isRtl),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = stat.color
                )
            }

            // Share progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (animatedShare > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedShare.coerceAtLeast(0.02f))
                            .height(7.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(stat.color)
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${strings.inputTokensLabel}: ${BidiUtils.isolateLtrToken(formatCompactTokens(stat.inputTokens), isRtl)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${strings.outputTokensLabel}: ${BidiUtils.isolateLtrToken(formatCompactTokens(stat.outputTokens), isRtl)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${strings.usageAvgPerRequestLabel}: ${BidiUtils.isolateLtrToken(formatCompactTokens(stat.avgPerRequest), isRtl)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${strings.usagePeakRequestLabel}: ${BidiUtils.isolateLtrToken("${formatCompactTokens(stat.peakInput.toLong())}/${formatCompactTokens(stat.peakOutput.toLong())}", isRtl)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "${strings.usageBudgetLimitsPrefix}: ${BidiUtils.isolateLtrToken("${formatCompactTokens(stat.maxInputLimit.toLong())} in • ${formatCompactTokens(stat.maxOutputLimit.toLong())} out", isRtl)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
            )
        }
    }
}

private fun buildTrendBuckets(
    entries: List<UsageLedgerEntity>,
    range: UsageRangeFilter
): List<TrendBucket> {
    if (entries.isEmpty()) return emptyList()

    val dayFmt = SimpleDateFormat("M/d", Locale.US)

    return when (range) {
        UsageRangeFilter.TODAY -> {
            val startToday = startOfDayMillis(0)
            val blockMs = 4L * 60L * 60L * 1000L
            (0 until 6).map { block ->
                val from = startToday + block * blockMs
                val to = from + blockMs
                val slice = entries.filter { it.timestamp in from until to }
                val label = String.format(Locale.US, "%02d:00", block * 4)
                aggregateBucket("h$block", label, slice)
            }
        }

        UsageRangeFilter.DAYS_7 -> {
            (6 downTo 0).map { daysAgo ->
                val from = startOfDayMillis(daysAgo)
                val to = from + 24L * 60L * 60L * 1000L
                val slice = entries.filter { it.timestamp in from until to }
                aggregateBucket("d$daysAgo", dayFmt.format(Date(from)), slice)
            }
        }

        UsageRangeFilter.DAYS_30 -> {
            val dayMs = 24L * 60L * 60L * 1000L
            (9 downTo 0).map { bucket ->
                val startDaysAgo = bucket * 3 + 2
                val from = startOfDayMillis(startDaysAgo)
                val to = from + 3L * dayMs
                val slice = entries.filter { it.timestamp in from until to }
                aggregateBucket("b$bucket", dayFmt.format(Date(from)), slice)
            }
        }

        UsageRangeFilter.ALL -> {
            val dayKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val grouped = entries.groupBy { dayKeyFmt.format(Date(it.timestamp)) }
            val sortedKeys = grouped.keys.sorted()
            val recentKeys = sortedKeys.takeLast(14)
            recentKeys.map { key ->
                val slice = grouped[key].orEmpty()
                val label = slice.firstOrNull()?.timestamp?.let { dayFmt.format(Date(it)) } ?: key
                aggregateBucket(key, label, slice)
            }
        }
    }
}

private fun aggregateBucket(
    key: String,
    label: String,
    entries: List<UsageLedgerEntity>
): TrendBucket {
    var chat = 0L
    var screen = 0L
    var video = 0L
    var study = 0L
    var app = 0L
    entries.forEach { e ->
        val tok = entryTotalTokens(e)
        when (normalizeAgentType(e.agentType)) {
            UsageLedgerEntity.AGENT_TYPE_SCREEN_AGENT -> screen += tok
            UsageLedgerEntity.AGENT_TYPE_VIDEO_AGENT -> video += tok
            UsageLedgerEntity.AGENT_TYPE_STUDY_AGENT -> study += tok
            UsageLedgerEntity.AGENT_TYPE_APP_AGENT -> app += tok
            else -> chat += tok
        }
    }
    return TrendBucket(
        key = key,
        label = label,
        chatTokens = chat,
        screenTokens = screen,
        videoTokens = video,
        studyTokens = study,
        appTokens = app
    )
}
