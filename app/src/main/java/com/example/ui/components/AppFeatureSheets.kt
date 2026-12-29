package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.localization.LocalAppStrings
import com.example.ui.theme.LocalAgentColors
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/**
 * Master toggle keeping App Builder Agent visibly listed while temporarily gated behind the
 * Coming Soon sheet. Flip to `false` when releasing the upgraded App Builder Agent.
 */
const val APP_BUILDER_COMING_SOON: Boolean = true

@Composable
fun ComingSoonBadge(
    label: String,
    accentColor: Color = LocalAgentColors.current.warning,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accentColor.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Schedule,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppBuilderComingSoonBottomSheet(
    animationsEnabled: Boolean = true,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current
    val accent = agentColors.warning
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var contentVisible by remember { mutableStateOf(!animationsEnabled) }

    LaunchedEffect(Unit) {
        if (animationsEnabled) contentVisible = true
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f))
            )
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Hero illustration with overlaid badge and soft bottom fade
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.2.dp, accent.copy(alpha = 0.4f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_app_builder_coming_soon_1797665657987),
                            contentDescription = strings.appBuilderComingSoonTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.Transparent,
                                            0.55f to Color.Transparent,
                                            1.0f to Color.Black.copy(alpha = 0.58f)
                                        )
                                    )
                                )
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.62f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.72f)),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = strings.comingSoonBadge,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = contentVisible,
                    enter = if (animationsEnabled) {
                        fadeIn(tween(260)) + slideInVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            initialOffsetY = { it / 5 }
                        )
                    } else fadeIn(tween(0))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = accent.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = strings.appBuilderComingSoonPill,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accent
                                )
                            }
                        }

                        Text(
                            text = strings.appBuilderComingSoonTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Text(
                            text = strings.appBuilderComingSoonBody,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                        ) {
                            FeatureHighlightPill(
                                icon = Icons.Default.Code,
                                label = strings.appBuilderComingSoonHighlight1,
                                accent = accent
                            )
                            FeatureHighlightPill(
                                icon = Icons.Default.Android,
                                label = strings.appBuilderComingSoonHighlight2,
                                accent = accent
                            )
                            FeatureHighlightPill(
                                icon = Icons.Default.AutoFixHigh,
                                label = strings.appBuilderComingSoonHighlight3,
                                accent = accent
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        Button(
                            onClick = {
                                scope.launch {
                                    sheetState.hide()
                                    onDismiss()
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = Color(0xFF1A1405)
                            ),
                            contentPadding = PaddingValues(vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("app_builder_coming_soon_dismiss")
                        ) {
                            Text(
                                text = strings.appBuilderComingSoonButton,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class WelcomeSlideData(
    val imageRes: Int,
    val badge: String,
    val badgeIcon: ImageVector,
    val title: String,
    val body: String,
    val chips: List<Pair<ImageVector, String>>,
    val accent: Color
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WelcomeShowcaseBottomSheet(
    animationsEnabled: Boolean = true,
    onFinish: () -> Unit
) {
    val strings = LocalAppStrings.current
    val agentColors = LocalAgentColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    val primaryAccent = MaterialTheme.colorScheme.primary
    val videoAccent = MaterialTheme.colorScheme.tertiary
    val assistantAccent = MaterialTheme.colorScheme.secondary
    val studyAccent = agentColors.info

    val slides = remember(strings, primaryAccent, videoAccent, assistantAccent, studyAccent) {
        listOf(
            WelcomeSlideData(
                imageRes = R.drawable.img_welcome_hero_1797665659562,
                badge = strings.welcomeSlide1Badge,
                badgeIcon = Icons.Default.AutoAwesome,
                title = strings.welcomeSlide1Title,
                body = strings.welcomeSlide1Body,
                chips = listOf(
                    Icons.Default.AutoAwesome to strings.welcomeSlide1Chip1,
                    Icons.Default.Psychology to strings.welcomeSlide1Chip2,
                    Icons.Default.Security to strings.welcomeSlide1Chip3
                ),
                accent = primaryAccent
            ),
            WelcomeSlideData(
                imageRes = R.drawable.img_welcome_video_agent_1797665659368,
                badge = strings.welcomeSlide2Badge,
                badgeIcon = Icons.Default.MovieCreation,
                title = strings.welcomeSlide2Title,
                body = strings.welcomeSlide2Body,
                chips = listOf(
                    Icons.Default.Subtitles to strings.welcomeSlide2Chip1,
                    Icons.Default.GraphicEq to strings.welcomeSlide2Chip2,
                    Icons.Default.MovieCreation to strings.welcomeSlide2Chip3
                ),
                accent = videoAccent
            ),
            WelcomeSlideData(
                imageRes = R.drawable.img_welcome_smart_assistant_1797665659779,
                badge = strings.welcomeSlide3Badge,
                badgeIcon = Icons.Default.TouchApp,
                title = strings.welcomeSlide3Title,
                body = strings.welcomeSlide3Body,
                chips = listOf(
                    Icons.Default.TouchApp to strings.welcomeSlide3Chip1,
                    Icons.Default.TravelExplore to strings.welcomeSlide3Chip2,
                    Icons.Default.Schedule to strings.welcomeSlide3Chip3
                ),
                accent = assistantAccent
            ),
            WelcomeSlideData(
                imageRes = R.drawable.img_welcome_study_agent_1798541467862,
                badge = strings.welcomeSlide4Badge,
                badgeIcon = Icons.Default.School,
                title = strings.welcomeSlide4Title,
                body = strings.welcomeSlide4Body,
                chips = listOf(
                    Icons.Default.PictureAsPdf to strings.welcomeSlide4Chip1,
                    Icons.Default.Style to strings.welcomeSlide4Chip2,
                    Icons.Default.Quiz to strings.welcomeSlide4Chip3
                ),
                accent = studyAccent
            )
        )
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { slides.size })
    val activeSlide = slides[pagerState.currentPage]
    val animatedAccent by animateColorAsState(
        targetValue = activeSlide.accent,
        animationSpec = tween(if (animationsEnabled) 280 else 0),
        label = "welcome_accent"
    )
    val isLastSlide = pagerState.currentPage == slides.lastIndex

    val dismissWithSave: () -> Unit = {
        scope.launch {
            sheetState.hide()
            onFinish()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onFinish,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 10.dp,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .size(width = 42.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(animatedAccent.copy(alpha = 0.45f))
            )
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top header row: slide counter pill + Skip button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = animatedAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, animatedAccent.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = activeSlide.badgeIcon,
                                contentDescription = null,
                                tint = animatedAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = activeSlide.badge,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = animatedAccent
                            )
                        }
                    }

                    if (!isLastSlide) {
                        TextButton(
                            onClick = dismissWithSave,
                            modifier = Modifier.testTag("welcome_skip_button")
                        ) {
                            Text(
                                text = strings.welcomeSkip,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Spacer(Modifier.height(48.dp))
                    }
                }

                // Swipeable Hero Art Pager with subtle parallax zoom
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    pageSpacing = 14.dp,
                    modifier = Modifier.fillMaxWidth()
                ) { pageIndex ->
                    val slide = slides[pageIndex]
                    val pageOffset = (
                        (pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction
                        ).absoluteValue.coerceIn(0f, 1f)
                    val scale = if (animationsEnabled) 1f - (pageOffset * 0.06f) else 1f
                    val alpha = if (animationsEnabled) 1f - (pageOffset * 0.25f) else 1f

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.2.dp, slide.accent.copy(alpha = 0.4f)),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                this.alpha = alpha
                            }
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            val previewPainter = if (LocalInspectionMode.current) {
                                painterResource(id = slide.imageRes)
                            } else {
                                null
                            }
                            AsyncImage(
                                model = slide.imageRes,
                                contentDescription = slide.title,
                                placeholder = previewPainter,
                                error = previewPainter,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color.Transparent,
                                                0.62f to Color.Transparent,
                                                1.0f to Color.Black.copy(alpha = 0.45f)
                                            )
                                        )
                                    )
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Animated title, body copy, and highlight chips
                AnimatedContent(
                    targetState = pagerState.currentPage,
                    transitionSpec = {
                        if (animationsEnabled) {
                            (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                slideInVertically(tween(240)) { it / 6 }) togetherWith
                                fadeOut(tween(150))
                        } else {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        }
                    },
                    label = "welcome_copy_content",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                ) { idx ->
                    val slide = slides[idx]
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = slide.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = slide.body,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                        ) {
                            slide.chips.forEach { (icon, label) ->
                                FeatureHighlightPill(
                                    icon = icon,
                                    label = label,
                                    accent = slide.accent
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                // Expanding dot indicators
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(slides.size) { index ->
                        val isSelected = pagerState.currentPage == index
                        val width by animateDpAsState(
                            targetValue = if (isSelected) 26.dp else 8.dp,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "dot_width_$index"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (isSelected) animatedAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                            animationSpec = tween(220),
                            label = "dot_color_$index"
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(width)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                // Action buttons row (Back + Next / Get Started)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (pagerState.currentPage > 0) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("welcome_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = strings.welcomeBack,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = strings.welcomeBack,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (isLastSlide) {
                                dismissWithSave()
                            } else {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = animatedAccent,
                            contentColor = Color(0xFF061614)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag(if (isLastSlide) "welcome_get_started_button" else "welcome_next_button")
                    ) {
                        Text(
                            text = if (isLastSlide) strings.welcomeGetStarted else strings.welcomeNext,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = if (isLastSlide) Icons.Default.RocketLaunch else Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureHighlightPill(
    icon: ImageVector,
    label: String,
    accent: Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
