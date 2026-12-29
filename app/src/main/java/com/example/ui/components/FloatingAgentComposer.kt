package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.localization.LocalAppStrings
import com.example.ui.theme.LocalAgentColors

/**
 * Smooth cubic-eased top edge fade that dissolves scrolled chat content
 * seamlessly beneath the top toolbar without intercepting touch events.
 * Animates to transparent when the list is resting at the very top.
 */
@Composable
fun ChatTopEdgeFade(
    visible: Boolean,
    modifier: Modifier = Modifier,
    fadeColor: Color = MaterialTheme.colorScheme.background,
    height: Dp = 36.dp
) {
    val fadeAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "chat_top_edge_fade_alpha"
    )
    if (fadeAlpha <= 0.005f) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to fadeColor.copy(alpha = fadeAlpha * 1.00f),
                        0.16f to fadeColor.copy(alpha = fadeAlpha * 0.88f),
                        0.36f to fadeColor.copy(alpha = fadeAlpha * 0.62f),
                        0.60f to fadeColor.copy(alpha = fadeAlpha * 0.30f),
                        0.82f to fadeColor.copy(alpha = fadeAlpha * 0.08f),
                        1.00f to Color.Transparent
                    )
                )
            )
    )
}

/**
 * Smooth cubic-eased bottom edge fade that dissolves scrolling chat content
 * seamlessly into the background above a composer bar without intercepting touches.
 */
@Composable
fun ChatBottomEdgeFade(
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    fadeColor: Color = MaterialTheme.colorScheme.background,
    height: Dp = 36.dp
) {
    val fadeAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "chat_bottom_edge_fade_alpha"
    )
    if (fadeAlpha <= 0.005f) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to Color.Transparent,
                        0.18f to fadeColor.copy(alpha = fadeAlpha * 0.08f),
                        0.40f to fadeColor.copy(alpha = fadeAlpha * 0.30f),
                        0.64f to fadeColor.copy(alpha = fadeAlpha * 0.62f),
                        0.84f to fadeColor.copy(alpha = fadeAlpha * 0.88f),
                        1.00f to fadeColor.copy(alpha = fadeAlpha * 1.00f)
                    )
                )
            )
    )
}

/**
 * Shared floating composer host with a fixed-height cubic-eased fade zone
 * directly above the prompt pill card. Keeping the fade in its own fixed-height
 * header band prevents the gradient from stretching as multi-line input grows.
 */
@Composable
fun FloatingComposerOverlay(
    isCompactPhone: Boolean,
    onHeightMeasured: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fadeColor: Color = MaterialTheme.colorScheme.background,
    fadeHeight: Dp = 36.dp,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { onHeightMeasured(it.height) }
    ) {
        ChatBottomEdgeFade(
            visible = true,
            fadeColor = fadeColor,
            height = fadeHeight
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(fadeColor)
                .padding(
                    start = if (isCompactPhone) 8.dp else 12.dp,
                    end = if (isCompactPhone) 8.dp else 12.dp,
                    top = 4.dp,
                    bottom = 10.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

/**
 * Shared floating modern pill prompt composer matching ChatScreen's exact card
 * geometry, elevation, borderless TextField, bottom-end action strip, and
 * animated circular Send / Stop button across all agent chat screens.
 */
@Composable
fun FloatingAgentComposerCard(
    inputText: String,
    onInputChange: (String) -> Unit,
    placeholder: String,
    canSend: Boolean,
    isGenerating: Boolean,
    isCompactPhone: Boolean,
    inputTestTag: String,
    sendTestTag: String,
    stopTestTag: String,
    onSend: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    topContent: @Composable ColumnScope.() -> Unit = {},
    leadingActions: @Composable RowScope.() -> Unit = {},
    trailingActions: @Composable RowScope.() -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current
    val sendContainerColor by animateColorAsState(
        targetValue = when {
            isGenerating -> agentColors.destructive
            canSend -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(200),
        label = "floating_composer_send_bg"
    )

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, agentColors.cardBorder.copy(alpha = 0.75f)),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 760.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (isCompactPhone) 10.dp else 14.dp,
                    end = if (isCompactPhone) 10.dp else 14.dp,
                    top = 6.dp,
                    bottom = 6.dp
                )
        ) {
            topContent()

            TextField(
                value = inputText,
                onValueChange = onInputChange,
                placeholder = {
                    Text(
                        text = placeholder,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                },
                minLines = 1,
                maxLines = 5,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(inputTestTag)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                leadingActions()
                Spacer(Modifier.weight(1f))
                trailingActions()
                Spacer(Modifier.width(4.dp))

                if (isGenerating) {
                    FilledIconButton(
                        onClick = onStop,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = sendContainerColor,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag(stopTestTag)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = strings.stop,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    FilledIconButton(
                        onClick = onSend,
                        enabled = canSend,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = sendContainerColor,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.testTag(sendTestTag)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = strings.send,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
