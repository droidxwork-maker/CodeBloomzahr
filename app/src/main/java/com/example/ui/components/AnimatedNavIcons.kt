package com.example.ui.components

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.AgentDestination
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Devices at or below this total RAM (~3.2 GB) or CPU core count are treated as low-end
// so micro-animations are skipped automatically without penalizing older hardware.
private const val LOW_END_RAM_THRESHOLD_BYTES = 3_200_000_000L
private const val LOW_END_CPU_CORE_THRESHOLD = 2

/**
 * Evaluates once whether the physical device has sufficient hardware headroom for smooth
 * 60fps+ vector micro-animations.
 */
private fun isHardwareCapableForNavAnimations(context: Context): Boolean {
    return try {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am != null) {
            if (am.isLowRamDevice) return false
            val memInfo = ActivityManager.MemoryInfo()
            am.getMemoryInfo(memInfo)
            if (memInfo.totalMem in 1L..LOW_END_RAM_THRESHOLD_BYTES) return false
        }
        val cpuCores = Runtime.getRuntime().availableProcessors()
        if (cpuCores in 1..LOW_END_CPU_CORE_THRESHOLD) return false
        true
    } catch (_: Throwable) {
        true
    }
}

private fun isPowerSaveModeActive(context: Context): Boolean {
    return try {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isPowerSaveMode == true
    } catch (_: Throwable) {
        false
    }
}

private fun isSystemAnimatorEnabled(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale > 0f
    } catch (_: Throwable) {
        true
    }
}

/**
 * Lifecycle-aware decision helper that disables navigation bar micro-animations when:
 * - the user turned off animations inside app settings,
 * - the device is low-RAM / low-end (Android Go, <= ~3.2 GB RAM, or <= 2 CPU cores),
 * - Android Battery Saver is currently active, or
 * - system "Remove animations" (ANIMATOR_DURATION_SCALE == 0) is enabled.
 */
@Composable
fun rememberShouldAnimateNavIcons(userAnimationsEnabled: Boolean): Boolean {
    val isInspection = LocalInspectionMode.current
    if (isInspection || !userAnimationsEnabled) return false

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val hardwareCapable = remember(context) { isHardwareCapableForNavAnimations(context) }
    if (!hardwareCapable) return false

    var powerSaveActive by remember(context) { mutableStateOf(isPowerSaveModeActive(context)) }
    var systemAnimatorEnabled by remember(context) { mutableStateOf(isSystemAnimatorEnabled(context)) }

    DisposableEffect(context, lifecycleOwner) {
        val powerSaveReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                    powerSaveActive = isPowerSaveModeActive(context)
                }
            }
        }
        val animatorObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                systemAnimatorEnabled = isSystemAnimatorEnabled(context)
            }
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                powerSaveActive = isPowerSaveModeActive(context)
                systemAnimatorEnabled = isSystemAnimatorEnabled(context)
            }
        }

        try {
            context.registerReceiver(
                powerSaveReceiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            )
        } catch (_: Throwable) {
            // Safe fallback if broadcast registration is restricted on an OEM build.
        }
        try {
            context.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false,
                animatorObserver
            )
        } catch (_: Throwable) {
            // Safe fallback if settings observation is restricted.
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            try {
                context.unregisterReceiver(powerSaveReceiver)
            } catch (_: Throwable) {
            }
            try {
                context.contentResolver.unregisterContentObserver(animatorObserver)
            } catch (_: Throwable) {
            }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }

    return !powerSaveActive && systemAnimatorEnabled
}

/**
 * Renders an expressive, multi-part animated vector icon for the 4 primary navigation destinations.
 * Automatically degrades to crisp static outlined/filled Material-style icons when animations
 * are disabled by the user, battery saver, accessibility settings, or low-end hardware detection.
 */
@Composable
fun AnimatedNavBarIcon(
    destination: AgentDestination,
    selected: Boolean,
    tapTrigger: Int,
    animationsEnabled: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    val iconModifier = modifier
        .size(24.dp)
        .semantics {
            if (contentDescription != null) {
                this.contentDescription = contentDescription
            }
        }

    when (destination) {
        AgentDestination.CHAT -> AnimatedChatNavIcon(
            selected = selected,
            tapTrigger = tapTrigger,
            animationsEnabled = animationsEnabled,
            tint = tint,
            modifier = iconModifier
        )
        AgentDestination.AGENTS -> AnimatedAgentsNavIcon(
            selected = selected,
            tapTrigger = tapTrigger,
            animationsEnabled = animationsEnabled,
            tint = tint,
            modifier = iconModifier
        )
        AgentDestination.WORKSPACE -> AnimatedWorkspaceNavIcon(
            selected = selected,
            tapTrigger = tapTrigger,
            animationsEnabled = animationsEnabled,
            tint = tint,
            modifier = iconModifier
        )
        AgentDestination.SETTINGS -> AnimatedSettingsNavIcon(
            selected = selected,
            tapTrigger = tapTrigger,
            animationsEnabled = animationsEnabled,
            tint = tint,
            modifier = iconModifier
        )
        else -> AnimatedAgentsNavIcon(
            selected = selected,
            tapTrigger = tapTrigger,
            animationsEnabled = animationsEnabled,
            tint = tint,
            modifier = iconModifier
        )
    }
}

/**
 * Scales a standard 24x24 dp vector coordinate system cleanly to the actual DrawScope size.
 */
private inline fun DrawScope.withVector24Space(block: DrawScope.() -> Unit) {
    val sx = size.width / 24f
    val sy = size.height / 24f
    scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero, block = block)
}

/**
 * Speech bubble with directional tail (mirrored automatically in RTL) and 3 sequentially
 * bouncing dots inside, mimicking a live typing indicator on selection or re-tap.
 */
@Composable
private fun AnimatedChatNavIcon(
    selected: Boolean,
    tapTrigger: Int,
    animationsEnabled: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val fillProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (animationsEnabled) tween(220, easing = FastOutSlowInEasing) else tween(0),
        label = "chat_fill"
    )

    val bubbleScale = remember { Animatable(1f) }
    val bubbleTilt = remember { Animatable(0f) }
    val bubbleLift = remember { Animatable(0f) }
    val dot1Offset = remember { Animatable(0f) }
    val dot2Offset = remember { Animatable(0f) }
    val dot3Offset = remember { Animatable(0f) }
    val dot1Scale = remember { Animatable(1f) }
    val dot2Scale = remember { Animatable(1f) }
    val dot3Scale = remember { Animatable(1f) }

    var hasInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(selected, tapTrigger, animationsEnabled) {
        if (!hasInitialized) {
            hasInitialized = true
            return@LaunchedEffect
        }
        if (!animationsEnabled) {
            bubbleScale.snapTo(1f)
            bubbleTilt.snapTo(0f)
            bubbleLift.snapTo(0f)
            dot1Offset.snapTo(0f)
            dot2Offset.snapTo(0f)
            dot3Offset.snapTo(0f)
            dot1Scale.snapTo(1f)
            dot2Scale.snapTo(1f)
            dot3Scale.snapTo(1f)
            return@LaunchedEffect
        }
        if (!selected) return@LaunchedEffect

        val dir = if (isRtl) -1f else 1f
        coroutineScope {
            launch {
                bubbleScale.snapTo(1f)
                bubbleScale.animateTo(
                    targetValue = 1f,
                    animationSpec = keyframes {
                        durationMillis = 480
                        0.86f at 85 using FastOutSlowInEasing
                        1.09f at 230 using FastOutSlowInEasing
                        0.98f at 360 using FastOutSlowInEasing
                        1f at 480
                    }
                )
            }
            launch {
                bubbleTilt.snapTo(0f)
                bubbleTilt.animateTo(
                    targetValue = 0f,
                    animationSpec = keyframes {
                        durationMillis = 520
                        (-8f * dir) at 110 using FastOutSlowInEasing
                        (4.5f * dir) at 270 using FastOutSlowInEasing
                        (-1.5f * dir) at 400 using FastOutSlowInEasing
                        0f at 520
                    }
                )
            }
            launch {
                bubbleLift.snapTo(0f)
                bubbleLift.animateTo(
                    targetValue = 0f,
                    animationSpec = keyframes {
                        durationMillis = 440
                        (-1.3f) at 120 using FastOutSlowInEasing
                        0.3f at 290 using FastOutSlowInEasing
                        0f at 440
                    }
                )
            }
            val dots = listOf(dot1Offset to dot1Scale, dot2Offset to dot2Scale, dot3Offset to dot3Scale)
            dots.forEachIndexed { idx, (offsetAnim, scaleAnim) ->
                launch {
                    delay(idx * 75L + 40L)
                    launch {
                        offsetAnim.snapTo(0f)
                        offsetAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = keyframes {
                                durationMillis = 360
                                (-2.3f) at 120 using FastOutSlowInEasing
                                0.35f at 250 using FastOutSlowInEasing
                                0f at 360
                            }
                        )
                    }
                    launch {
                        scaleAnim.snapTo(1f)
                        scaleAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = keyframes {
                                durationMillis = 360
                                1.32f at 120 using FastOutSlowInEasing
                                0.92f at 250 using FastOutSlowInEasing
                                1f at 360
                            }
                        )
                    }
                }
            }
        }
    }

    val bubblePath = remember {
        Path().apply {
            moveTo(5.6f, 3.2f)
            lineTo(18.4f, 3.2f)
            cubicTo(20.1f, 3.2f, 21.3f, 4.4f, 21.3f, 6.1f)
            lineTo(21.3f, 14.3f)
            cubicTo(21.3f, 16.0f, 20.1f, 17.2f, 18.4f, 17.2f)
            lineTo(8.3f, 17.2f)
            cubicTo(7.7f, 17.2f, 7.2f, 17.4f, 6.7f, 17.8f)
            lineTo(3.9f, 20.5f)
            cubicTo(3.4f, 21.0f, 2.7f, 20.6f, 2.7f, 19.9f)
            lineTo(2.7f, 6.1f)
            cubicTo(2.7f, 4.4f, 3.9f, 3.2f, 5.6f, 3.2f)
            close()
        }
    }

    // Offscreen compositing keeps the inner dot cutouts cleanly transparent on any pill color
    // (NavigationBar, NavigationRail, dynamic color, or custom dark/light surfaces).
    Canvas(
        modifier = modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        withVector24Space {
            val pivot = Offset(12f, 11f)
            translate(left = 0f, top = bubbleLift.value) {
                rotate(degrees = bubbleTilt.value, pivot = pivot) {
                    scale(scale = bubbleScale.value, pivot = pivot) {
                        scale(scaleX = if (isRtl) -1f else 1f, scaleY = 1f, pivot = Offset(12f, 12f)) {
                            if (fillProgress > 0.01f) {
                                drawPath(
                                    path = bubblePath,
                                    color = tint.copy(alpha = fillProgress),
                                    style = Fill
                                )
                            }
                            if (fillProgress < 0.99f) {
                                drawPath(
                                    path = bubblePath,
                                    color = tint.copy(alpha = 1f - fillProgress * 0.85f),
                                    style = Stroke(width = 1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }

                        val dotXs = if (isRtl) listOf(16.2f, 12.0f, 7.8f) else listOf(7.8f, 12.0f, 16.2f)
                        val dotOffsets = listOf(dot1Offset.value, dot2Offset.value, dot3Offset.value)
                        val dotScales = listOf(dot1Scale.value, dot2Scale.value, dot3Scale.value)

                        for (i in 0..2) {
                            val center = Offset(dotXs[i], 10.25f + dotOffsets[i])
                            val r = 1.25f * dotScales[i]
                            if (fillProgress >= 0.45f) {
                                drawCircle(
                                    color = Color.Black,
                                    radius = r,
                                    center = center,
                                    blendMode = BlendMode.Clear
                                )
                            } else {
                                drawCircle(
                                    color = tint,
                                    radius = r * 0.92f,
                                    center = center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 3-star sparkle cluster matching Material AutoAwesome where each 4-point star spins,
 * pops, and twinkles in a staggered cascade.
 */
@Composable
private fun AnimatedAgentsNavIcon(
    selected: Boolean,
    tapTrigger: Int,
    animationsEnabled: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val fillProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (animationsEnabled) tween(240, easing = FastOutSlowInEasing) else tween(0),
        label = "agents_fill"
    )

    val mainRotation = remember { Animatable(0f) }
    val mainScale = remember { Animatable(1f) }
    val topRotation = remember { Animatable(0f) }
    val topScale = remember { Animatable(1f) }
    val topAlpha = remember { Animatable(1f) }
    val bottomRotation = remember { Animatable(0f) }
    val bottomScale = remember { Animatable(1f) }
    val bottomAlpha = remember { Animatable(1f) }

    var hasInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(selected, tapTrigger, animationsEnabled) {
        if (!hasInitialized) {
            hasInitialized = true
            return@LaunchedEffect
        }
        if (!animationsEnabled) {
            mainRotation.snapTo(0f)
            mainScale.snapTo(1f)
            topRotation.snapTo(0f)
            topScale.snapTo(1f)
            topAlpha.snapTo(1f)
            bottomRotation.snapTo(0f)
            bottomScale.snapTo(1f)
            bottomAlpha.snapTo(1f)
            return@LaunchedEffect
        }
        if (!selected) return@LaunchedEffect

        coroutineScope {
            // Large center-left star spins 90 deg (symmetric) and settles with a spring pop
            launch {
                mainRotation.snapTo(0f)
                mainRotation.animateTo(
                    targetValue = 90f,
                    animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
                )
                mainRotation.snapTo(0f)
            }
            launch {
                mainScale.snapTo(1f)
                mainScale.animateTo(
                    targetValue = 1f,
                    animationSpec = keyframes {
                        durationMillis = 540
                        0.82f at 95 using FastOutSlowInEasing
                        1.14f at 265 using FastOutSlowInEasing
                        0.97f at 405 using FastOutSlowInEasing
                        1f at 540
                    }
                )
            }
            // Top-right medium star counter-spins & twinkles slightly after the main star
            launch {
                delay(70L)
                launch {
                    topRotation.snapTo(0f)
                    topRotation.animateTo(
                        targetValue = -90f,
                        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
                    )
                    topRotation.snapTo(0f)
                }
                launch {
                    topScale.snapTo(0.25f)
                    topScale.animateTo(
                        targetValue = 1f,
                        animationSpec = keyframes {
                            durationMillis = 520
                            1.36f at 210 using FastOutSlowInEasing
                            0.90f at 360 using FastOutSlowInEasing
                            1f at 520
                        }
                    )
                }
                launch {
                    topAlpha.snapTo(0.3f)
                    topAlpha.animateTo(1f, animationSpec = tween(220))
                }
            }
            // Bottom-right small star twinkles last for a cascading shimmer
            launch {
                delay(145L)
                launch {
                    bottomRotation.snapTo(0f)
                    bottomRotation.animateTo(
                        targetValue = 180f,
                        animationSpec = tween(durationMillis = 540, easing = FastOutSlowInEasing)
                    )
                    bottomRotation.snapTo(0f)
                }
                launch {
                    bottomScale.snapTo(0.15f)
                    bottomScale.animateTo(
                        targetValue = 1f,
                        animationSpec = keyframes {
                            durationMillis = 520
                            1.42f at 200 using FastOutSlowInEasing
                            0.88f at 355 using FastOutSlowInEasing
                            1f at 520
                        }
                    )
                }
                launch {
                    bottomAlpha.snapTo(0.2f)
                    bottomAlpha.animateTo(1f, animationSpec = tween(240))
                }
            }
        }
    }

    val mainStarPath = remember { buildFourPointStarPath(Offset(10.2f, 13.0f), outerRadius = 7.4f, innerFactor = 0.27f) }
    val topStarPath = remember { buildFourPointStarPath(Offset(18.5f, 5.7f), outerRadius = 3.5f, innerFactor = 0.28f) }
    val bottomStarPath = remember { buildFourPointStarPath(Offset(18.8f, 17.6f), outerRadius = 2.4f, innerFactor = 0.30f) }

    Canvas(modifier = modifier) {
        withVector24Space {
            drawAnimatedStar(
                path = mainStarPath,
                center = Offset(10.2f, 13.0f),
                rotationDeg = mainRotation.value,
                scaleVal = mainScale.value,
                fillProgress = fillProgress,
                strokeWidth = 1.65f,
                alpha = 1f,
                tint = tint
            )
            drawAnimatedStar(
                path = topStarPath,
                center = Offset(18.5f, 5.7f),
                rotationDeg = topRotation.value,
                scaleVal = topScale.value,
                fillProgress = fillProgress,
                strokeWidth = 1.35f,
                alpha = topAlpha.value,
                tint = tint
            )
            drawAnimatedStar(
                path = bottomStarPath,
                center = Offset(18.8f, 17.6f),
                rotationDeg = bottomRotation.value,
                scaleVal = bottomScale.value,
                fillProgress = fillProgress,
                strokeWidth = 1.15f,
                alpha = bottomAlpha.value,
                tint = tint
            )
        }
    }
}

private fun DrawScope.drawAnimatedStar(
    path: Path,
    center: Offset,
    rotationDeg: Float,
    scaleVal: Float,
    fillProgress: Float,
    strokeWidth: Float,
    alpha: Float,
    tint: Color
) {
    rotate(degrees = rotationDeg, pivot = center) {
        scale(scale = scaleVal, pivot = center) {
            if (fillProgress > 0.01f) {
                drawPath(
                    path = path,
                    color = tint.copy(alpha = (fillProgress * alpha).coerceIn(0f, 1f)),
                    style = Fill
                )
            }
            if (fillProgress < 0.99f) {
                drawPath(
                    path = path,
                    color = tint.copy(alpha = ((1f - fillProgress * 0.85f) * alpha).coerceIn(0f, 1f)),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

private fun buildFourPointStarPath(center: Offset, outerRadius: Float, innerFactor: Float): Path {
    val cx = center.x
    val cy = center.y
    val r = outerRadius
    val k = outerRadius * innerFactor
    return Path().apply {
        moveTo(cx, cy - r)
        quadraticTo(cx + k * 0.45f, cy - k * 0.45f, cx + r, cy)
        quadraticTo(cx + k * 0.45f, cy + k * 0.45f, cx, cy + r)
        quadraticTo(cx - k * 0.45f, cy + k * 0.45f, cx - r, cy)
        quadraticTo(cx - k * 0.45f, cy - k * 0.45f, cx, cy - r)
        close()
    }
}

/**
 * Bento dashboard icon matching Material DashboardCustomize: 3 rounded tiles snap into
 * place in a staggered diagonal wave while the bottom-right '+' rotates 90 degrees with bounce.
 */
@Composable
private fun AnimatedWorkspaceNavIcon(
    selected: Boolean,
    tapTrigger: Int,
    animationsEnabled: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val fillProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (animationsEnabled) tween(220, easing = FastOutSlowInEasing) else tween(0),
        label = "workspace_fill"
    )

    val tile1Progress = remember { Animatable(0f) }
    val tile2Progress = remember { Animatable(0f) }
    val tile3Progress = remember { Animatable(0f) }
    val plusRotation = remember { Animatable(0f) }
    val plusScale = remember { Animatable(1f) }

    var hasInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(selected, tapTrigger, animationsEnabled) {
        if (!hasInitialized) {
            hasInitialized = true
            return@LaunchedEffect
        }
        if (!animationsEnabled) {
            tile1Progress.snapTo(0f)
            tile2Progress.snapTo(0f)
            tile3Progress.snapTo(0f)
            plusRotation.snapTo(0f)
            plusScale.snapTo(1f)
            return@LaunchedEffect
        }
        if (!selected) return@LaunchedEffect

        coroutineScope {
            val tiles = listOf(tile1Progress, tile2Progress, tile3Progress)
            tiles.forEachIndexed { idx, tileAnim ->
                launch {
                    delay(idx * 55L)
                    tileAnim.snapTo(0f)
                    tileAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = keyframes {
                            durationMillis = 390
                            1f at 115 using FastOutSlowInEasing
                            (-0.35f) at 255 using FastOutSlowInEasing
                            0f at 390
                        }
                    )
                }
            }
            launch {
                delay(90L)
                launch {
                    plusRotation.snapTo(0f)
                    plusRotation.animateTo(
                        targetValue = 90f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                    plusRotation.snapTo(0f)
                }
                launch {
                    plusScale.snapTo(1f)
                    plusScale.animateTo(
                        targetValue = 1f,
                        animationSpec = keyframes {
                            durationMillis = 440
                            0.72f at 80 using FastOutSlowInEasing
                            1.26f at 220 using FastOutSlowInEasing
                            0.96f at 340 using FastOutSlowInEasing
                            1f at 440
                        }
                    )
                }
            }
        }
    }

    Canvas(modifier = modifier) {
        withVector24Space {
            val tileSize = Size(7.4f, 7.4f)
            val corner = CornerRadius(1.7f, 1.7f)
            val stroke = Stroke(width = 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)

            val tileSpecs = listOf(
                Triple(Offset(3.3f, 3.3f), Offset(-1.1f, -1.1f), tile1Progress.value),
                Triple(Offset(13.3f, 3.3f), Offset(1.1f, -1.1f), tile2Progress.value),
                Triple(Offset(3.3f, 13.3f), Offset(-1.1f, 1.1f), tile3Progress.value)
            )

            tileSpecs.forEach { (origin, nudge, progress) ->
                val dx = nudge.x * progress
                val dy = nudge.y * progress
                val sc = 1f + progress * 0.12f
                val center = Offset(origin.x + tileSize.width / 2f + dx, origin.y + tileSize.height / 2f + dy)

                scale(scale = sc, pivot = center) {
                    val topLeft = Offset(origin.x + dx, origin.y + dy)
                    if (fillProgress > 0.01f) {
                        drawRoundRect(
                            color = tint.copy(alpha = fillProgress),
                            topLeft = topLeft,
                            size = tileSize,
                            cornerRadius = corner,
                            style = Fill
                        )
                    }
                    if (fillProgress < 0.99f) {
                        drawRoundRect(
                            color = tint.copy(alpha = 1f - fillProgress * 0.85f),
                            topLeft = topLeft,
                            size = tileSize,
                            cornerRadius = corner,
                            style = stroke
                        )
                    }
                }
            }

            // Bottom-right '+' action mark rotates 90 degrees with tactile bounce
            val plusCenter = Offset(17.0f, 17.0f)
            val arm = 3.55f
            val plusStroke = if (fillProgress > 0.5f) 2.25f else 1.85f
            rotate(degrees = plusRotation.value, pivot = plusCenter) {
                scale(scale = plusScale.value, pivot = plusCenter) {
                    drawLine(
                        color = tint,
                        start = Offset(plusCenter.x - arm, plusCenter.y),
                        end = Offset(plusCenter.x + arm, plusCenter.y),
                        strokeWidth = plusStroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = tint,
                        start = Offset(plusCenter.x, plusCenter.y - arm),
                        end = Offset(plusCenter.x, plusCenter.y + arm),
                        strokeWidth = plusStroke,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

/**
 * Precision 8-tooth gear matching Material Settings that rotates smoothly by 90 degrees
 * (two full tooth pitches) with a subtle radial pulse and breathing center aperture.
 */
@Composable
private fun AnimatedSettingsNavIcon(
    selected: Boolean,
    tapTrigger: Int,
    animationsEnabled: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val fillProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (animationsEnabled) tween(220, easing = FastOutSlowInEasing) else tween(0),
        label = "settings_fill"
    )

    val gearRotation = remember { Animatable(0f) }
    val gearScale = remember { Animatable(1f) }
    val holeScale = remember { Animatable(1f) }

    var hasInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(selected, tapTrigger, animationsEnabled) {
        if (!hasInitialized) {
            hasInitialized = true
            return@LaunchedEffect
        }
        if (!animationsEnabled) {
            gearRotation.snapTo(0f)
            gearScale.snapTo(1f)
            holeScale.snapTo(1f)
            return@LaunchedEffect
        }
        if (!selected) return@LaunchedEffect

        coroutineScope {
            // 8 teeth => 45 deg pitch; rotating 90 deg lands cleanly on exact original silhouette
            launch {
                gearRotation.snapTo(0f)
                gearRotation.animateTo(
                    targetValue = 90f,
                    animationSpec = spring(
                        dampingRatio = 0.62f,
                        stiffness = Spring.StiffnessLow
                    )
                )
                gearRotation.snapTo(0f)
            }
            launch {
                gearScale.snapTo(1f)
                gearScale.animateTo(
                    targetValue = 1f,
                    animationSpec = keyframes {
                        durationMillis = 520
                        0.91f at 90 using FastOutSlowInEasing
                        1.08f at 260 using FastOutSlowInEasing
                        0.98f at 400 using FastOutSlowInEasing
                        1f at 520
                    }
                )
            }
            launch {
                holeScale.snapTo(1f)
                holeScale.animateTo(
                    targetValue = 1f,
                    animationSpec = keyframes {
                        durationMillis = 520
                        0.82f at 110 using FastOutSlowInEasing
                        1.16f at 270 using FastOutSlowInEasing
                        1f at 520
                    }
                )
            }
        }
    }

    val gearPath = remember {
        buildGearPath(
            center = Offset(12f, 12f),
            teeth = 8,
            innerRadius = 7.05f,
            outerRadius = 9.55f
        )
    }

    Canvas(
        modifier = modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        withVector24Space {
            val center = Offset(12f, 12f)
            rotate(degrees = gearRotation.value, pivot = center) {
                scale(scale = gearScale.value, pivot = center) {
                    if (fillProgress > 0.01f) {
                        drawPath(
                            path = gearPath,
                            color = tint.copy(alpha = fillProgress),
                            style = Fill
                        )
                    }
                    if (fillProgress < 0.99f) {
                        drawPath(
                            path = gearPath,
                            color = tint.copy(alpha = 1f - fillProgress * 0.85f),
                            style = Stroke(width = 1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    val holeRadius = 3.35f * holeScale.value
                    if (fillProgress >= 0.45f) {
                        drawCircle(
                            color = Color.Black,
                            radius = holeRadius,
                            center = center,
                            blendMode = BlendMode.Clear
                        )
                    } else {
                        drawCircle(
                            color = tint,
                            radius = holeRadius,
                            center = center,
                            style = Stroke(width = 1.65f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Generates a crisp, symmetrical precision gear silhouette with rounded flat-top teeth.
 */
private fun buildGearPath(
    center: Offset,
    teeth: Int,
    innerRadius: Float,
    outerRadius: Float
): Path {
    val path = Path()
    val step = (2.0 * PI) / teeth
    for (i in 0 until teeth) {
        val base = i * step - PI / 2.0
        val a0 = base - step * 0.34
        val a1 = base - step * 0.21
        val a2 = base - step * 0.14
        val a3 = base + step * 0.14
        val a4 = base + step * 0.21
        val a5 = base + step * 0.34

        val p0 = polarOffset(center, innerRadius, a0)
        val p1 = polarOffset(center, innerRadius, a1)
        val p2 = polarOffset(center, outerRadius, a2)
        val p3 = polarOffset(center, outerRadius, a3)
        val p4 = polarOffset(center, innerRadius, a4)
        val p5 = polarOffset(center, innerRadius, a5)

        if (i == 0) {
            path.moveTo(p0.x, p0.y)
        } else {
            path.lineTo(p0.x, p0.y)
        }
        path.lineTo(p1.x, p1.y)
        path.lineTo(p2.x, p2.y)
        path.quadraticTo(
            polarOffset(center, outerRadius + 0.5f, base).x,
            polarOffset(center, outerRadius + 0.5f, base).y,
            p3.x,
            p3.y
        )
        path.lineTo(p4.x, p4.y)
        path.lineTo(p5.x, p5.y)
    }
    path.close()
    return path
}

private fun polarOffset(center: Offset, radius: Float, angleRad: Double): Offset {
    return Offset(
        x = center.x + (radius * cos(angleRad)).toFloat(),
        y = center.y + (radius * sin(angleRad)).toFloat()
    )
}
