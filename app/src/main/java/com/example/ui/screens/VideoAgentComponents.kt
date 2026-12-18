package com.example.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.db.ConversationEntity
import com.example.localization.LocalAppStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAgentColors
import com.example.videoagent.OfflineAssetType
import com.example.videoagent.OfflineVideoAsset
import com.example.videoagent.VideoRenderState
import com.example.videoagent.VideoWorkspaceSummary
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoStudioDeckCard(
    summary: VideoWorkspaceSummary,
    renderState: VideoRenderState,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onPickVideo: () -> Unit,
    onRenderMp4: () -> Unit,
    onSaveToGallery: () -> Unit,
    onShareRendered: () -> Unit,
    onShowPreviewFrame: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current

    var showEdited by remember(summary.renderedOutputPath) {
        mutableStateOf(summary.renderedOutputPath != null)
    }

    val activePlayablePath = remember(
        summary.sourceFilePath,
        summary.renderedOutputPath,
        showEdited
    ) {
        if (showEdited && !summary.renderedOutputPath.isNullOrBlank()) {
            summary.renderedOutputPath
        } else {
            summary.sourceFilePath.takeIf { it.isNotBlank() }
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        border = BorderStroke(1.dp, agentColors.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("video_studio_deck")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Deck Summary Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MovieCreation,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (summary.hasSourceVideo) {
                            summary.sourceFileName.ifBlank { strings.videoAgentTitle }
                        } else {
                            strings.videoAgentUploadTitle
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (summary.hasSourceVideo) {
                            val sec = summary.outputDurationMs / 1000.0
                            String.format(
                                Locale.US,
                                "%dx%d • %.1fs • %s",
                                summary.sourceWidth,
                                summary.sourceHeight,
                                sec,
                                summary.colorPreset.label
                            )
                        } else {
                            strings.videoAgentUploadSubtitle
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!summary.hasSourceVideo) {
                    FilledTonalButton(
                        onClick = onPickVideo,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .testTag("video_pick_button_collapsed")
                    ) {
                        Icon(Icons.Default.VideoFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.videoAgentPickVideo)
                    }
                } else {
                    IconButton(
                        onClick = onToggleExpanded,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("video_deck_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = strings.videoAgentTitle
                        )
                    }
                }
            }

            // Render Progress Bar (always visible when rendering)
            if (renderState is VideoRenderState.Preparing || renderState is VideoRenderState.Rendering) {
                val (progress, label) = when (renderState) {
                    is VideoRenderState.Preparing -> 0.05f to renderState.stageLabel
                    is VideoRenderState.Rendering -> renderState.progress to renderState.stageLabel
                    else -> 0f to ""
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = label.ifBlank { strings.videoAgentRendering },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${(progress.coerceIn(0f, 1f) * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded && summary.hasSourceVideo,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Source vs Edited Switcher
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = !showEdited || summary.renderedOutputPath == null,
                            onClick = { showEdited = false },
                            label = { Text(strings.videoAgentSourceTab) },
                            modifier = Modifier.testTag("video_source_tab")
                        )
                        FilterChip(
                            selected = showEdited && summary.renderedOutputPath != null,
                            onClick = { if (summary.renderedOutputPath != null) showEdited = true },
                            enabled = summary.renderedOutputPath != null,
                            label = { Text(strings.videoAgentEditedTab) },
                            modifier = Modifier.testTag("video_edited_tab")
                        )
                        Spacer(Modifier.weight(1f))
                        if (!summary.latestPreviewFramePath.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = onShowPreviewFrame,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 40.dp)
                                    .testTag("video_preview_frame_button")
                            ) {
                                Icon(Icons.Default.Preview, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.videoAgentPreviewFrameAction)
                            }
                        }
                    }

                    // Media3 ExoPlayer Video Preview
                    if (!activePlayablePath.isNullOrBlank() && File(activePlayablePath).exists()) {
                        VideoExoPlayerPreview(
                            filePath = activePlayablePath,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 170.dp, max = 230.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }

                    // Timeline Metadata Pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TimelineStatChip(
                            label = strings.videoAgentStatDuration,
                            value = String.format(Locale.US, "%.1fs", summary.outputDurationMs / 1000.0)
                        )
                        TimelineStatChip(
                            label = strings.videoAgentStatCuts,
                            value = summary.cutsCount.toString()
                        )
                        TimelineStatChip(
                            label = strings.videoAgentStatSubs,
                            value = summary.subtitlesCount.toString()
                        )
                        TimelineStatChip(
                            label = strings.videoAgentStatOverlays,
                            value = (summary.imageOverlaysCount + summary.textCalloutsCount + summary.iconOverlaysCount).toString()
                        )
                        if (summary.musicTitle.isNotBlank()) {
                            TimelineStatChip(
                                label = strings.videoAgentStatMusic,
                                value = summary.musicTitle
                            )
                        }
                        if (summary.colorPreset.name != "NONE") {
                            TimelineStatChip(
                                label = strings.videoAgentStatGrade,
                                value = summary.colorPreset.label
                            )
                        }
                    }

                    // Action Buttons Row
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPickVideo,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("video_replace_button")
                        ) {
                            Icon(Icons.Default.VideoFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.videoAgentReplaceVideo)
                        }

                        val isRendering = renderState is VideoRenderState.Preparing || renderState is VideoRenderState.Rendering
                        Button(
                            onClick = onRenderMp4,
                            enabled = !isRendering,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("video_render_mp4_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isRendering) strings.videoAgentRendering else strings.videoAgentRenderMp4)
                        }

                        if (!summary.renderedOutputPath.isNullOrBlank()) {
                            FilledTonalButton(
                                onClick = onSaveToGallery,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("video_save_gallery_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.videoAgentSaveToGallery)
                            }
                            FilledTonalButton(
                                onClick = onShareRendered,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("video_share_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.videoAgentShare)
                            }
                        }
                    }

                    if (!summary.savedToGalleryPath.isNullOrBlank()) {
                        Text(
                            text = "${strings.videoAgentSavedGalleryPrefix} ${summary.savedToGalleryPath}",
                            style = MaterialTheme.typography.labelSmall,
                            color = agentColors.verified
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineStatChip(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VideoExoPlayerPreview(
    filePath: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = false
        }
    }

    LaunchedEffect(filePath) {
        val file = File(filePath)
        if (file.exists()) {
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            exoPlayer.prepare()
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.release()
        }
    }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.scrim),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("video_exo_player_view")
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoAssetLibrarySheet(
    assets: List<OfflineVideoAsset>,
    onImportAudio: () -> Unit,
    onDeleteAsset: (String) -> Unit,
    onUseAssetInPrompt: (OfflineVideoAsset) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current
    var filterType by remember { mutableStateOf<OfflineAssetType?>(null) }

    val filtered = remember(assets, filterType) {
        if (filterType == null) assets else assets.filter { it.type == filterType }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = strings.videoAgentAssetLibraryTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = onImportAudio,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("video_import_audio_asset_button")
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.videoAgentImportAudio)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = filterType == null,
                    onClick = { filterType = null },
                    label = { Text(strings.videoAgentAssetAll) }
                )
                FilterChip(
                    selected = filterType == OfflineAssetType.MUSIC,
                    onClick = { filterType = OfflineAssetType.MUSIC },
                    label = { Text(strings.videoAgentAssetMusic) }
                )
                FilterChip(
                    selected = filterType == OfflineAssetType.OVERLAY_IMAGE,
                    onClick = { filterType = OfflineAssetType.OVERLAY_IMAGE },
                    label = { Text(strings.videoAgentAssetOverlays) }
                )
            }

            if (filtered.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.videoAgentNoAssets,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filtered.forEach { asset ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, agentColors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (asset.type == OfflineAssetType.MUSIC) {
                                        Icons.Default.AudioFile
                                    } else {
                                        Icons.Default.Image
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = asset.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val metaText = buildString {
                                        append(asset.type.name)
                                        append(" • ${asset.sizeBytes / 1024} KB")
                                        if (asset.durationMs > 0L) append(" • ${asset.durationMs / 1000}s")
                                        if (asset.width > 0 && asset.height > 0) append(" • ${asset.width}x${asset.height}")
                                    }
                                    Text(
                                        text = metaText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = { onUseAssetInPrompt(asset) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text(strings.videoAgentAssetUseInPrompt)
                                }
                                IconButton(
                                    onClick = { onDeleteAsset(asset.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = strings.delete,
                                        tint = agentColors.destructive,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
internal fun VideoPreviewFrameDialog(
    imagePath: String,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val bitmap = remember(imagePath) {
        runCatching { BitmapFactory.decodeFile(imagePath)?.asImageBitmap() }.getOrNull()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.videoAgentPreviewFrameAction) },
        text = {
            if (bitmap != null) {
                val ratio = (bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f))
                    .coerceIn(0.4f, 2.2f)
                Image(
                    bitmap = bitmap,
                    contentDescription = strings.videoAgentPreviewFrameAction,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Text(strings.videoAgentNoAssets)
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(strings.close)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoAgentSessionsSheet(
    conversations: List<ConversationEntity>,
    currentConversationId: String?,
    onSelectConversation: (String) -> Unit,
    onCreateNewConversation: () -> Unit,
    onDeleteConversation: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.videoAgentHistory,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onCreateNewConversation()
                        onDismiss()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.videoAgentNewChat)
                }
            }

            if (conversations.isEmpty()) {
                Text(
                    text = strings.noChatsYet,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                HorizontalDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    conversations.forEach { conv ->
                        val isSelected = conv.id == currentConversationId
                        Surface(
                            onClick = {
                                onSelectConversation(conv.id)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = conv.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = conv.modelId,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteConversation(conv.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = strings.delete,
                                        tint = agentColors.destructive,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
