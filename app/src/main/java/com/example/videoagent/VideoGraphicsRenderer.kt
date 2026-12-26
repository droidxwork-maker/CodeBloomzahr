package com.example.videoagent

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import androidx.core.graphics.PathParser
import com.example.appagent.icons.LocalIconRepository
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * High-precision vector renderer for Video Agent overlays:
 * - 12 animated RTL/LTR subtitle styles with real word-level karaoke highlighting
 * - 12 pre-made modern graphic frame/callout templates
 * - 132 bundled offline vector icons (from LocalIconRepository + PathParser)
 * - Sleek animated video progress bar
 */
class VideoGraphicsRenderer(
    private val iconRepository: LocalIconRepository? = null
) {
    private val parsedPathCache = object : LinkedHashMap<String, CachedVectorPath>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedVectorPath>?): Boolean = size > 48
    }

    private data class CachedVectorPath(
        val path: Path,
        val viewportW: Float,
        val viewportH: Float
    )

    data class AnimTransform(
        val alpha: Float = 1f,
        val scale: Float = 1f,
        val translateX: Float = 0f,
        val translateY: Float = 0f,
        val revealFraction: Float = 1f,
        val rotationDegrees: Float = 0f
    )

    fun computeAnimationTransform(
        ms: Long,
        startMs: Long,
        endMs: Long,
        anim: AnimationPreset
    ): AnimTransform {
        if (anim == AnimationPreset.NONE) return AnimTransform()
        val dur = max(1L, endMs - startMs)
        val inWin = min(320L, dur / 3L).coerceAtLeast(50L)
        val outWin = min(220L, dur / 4L).coerceAtLeast(40L)
        val enterT = ((ms - startMs).toFloat() / inWin.toFloat()).coerceIn(0f, 1f)
        val exitT = ((endMs - ms).toFloat() / outWin.toFloat()).coerceIn(0f, 1f)
        val ease = min(easeOutCubic(enterT), easeOutCubic(exitT))

        return when (anim) {
            AnimationPreset.NONE -> AnimTransform()
            AnimationPreset.FADE -> AnimTransform(alpha = ease)
            AnimationPreset.POP -> AnimTransform(alpha = ease, scale = 0.74f + 0.26f * ease)
            AnimationPreset.SLIDE_UP -> AnimTransform(alpha = ease, translateY = (1f - ease) * 0.055f)
            AnimationPreset.SLIDE_DOWN -> AnimTransform(alpha = ease, translateY = -(1f - ease) * 0.055f)
            AnimationPreset.SLIDE_LEFT -> AnimTransform(alpha = ease, translateX = (1f - ease) * 0.08f)
            AnimationPreset.SLIDE_RIGHT -> AnimTransform(alpha = ease, translateX = -(1f - ease) * 0.08f)
            AnimationPreset.BOUNCE -> {
                val enterScale = easeOutBack(enterT)
                val exitFade = easeOutCubic(exitT)
                AnimTransform(
                    alpha = min(easeOutCubic(enterT), exitFade),
                    scale = if (exitT < 1f) 0.85f + 0.15f * exitFade else enterScale
                )
            }
            AnimationPreset.ZOOM_OUT -> {
                val settleScale = 1.28f - 0.28f * easeOutCubic(enterT)
                AnimTransform(
                    alpha = ease,
                    scale = if (exitT < 1f) 0.92f + 0.08f * easeOutCubic(exitT) else settleScale
                )
            }
            AnimationPreset.TYPEWRITER -> {
                val typeWindow = min(dur * 0.65f, max(350f, dur - 250f)).coerceAtLeast(180f)
                val typed = ((ms - startMs).toFloat() / typeWindow).coerceIn(0.05f, 1f)
                AnimTransform(alpha = easeOutCubic(exitT), revealFraction = typed)
            }
            AnimationPreset.BLUR_FADE -> AnimTransform(
                alpha = ease,
                scale = 0.90f + 0.10f * ease,
                translateY = (1f - ease) * 0.02f
            )
            AnimationPreset.WORD_POP -> AnimTransform(
                alpha = ease,
                scale = 0.94f + 0.06f * ease,
                revealFraction = ((ms - startMs).toFloat() / max(250f, min(dur * 0.72f, max(380f, dur - 240f)))).coerceIn(0.05f, 1f)
            )
            AnimationPreset.SNAP_IN -> {
                val fastIn = easeOutCubic(((ms - startMs).toFloat() / min(150L, dur / 4L).coerceAtLeast(40L)).coerceIn(0f, 1f))
                val a = min(fastIn, easeOutCubic(exitT))
                AnimTransform(alpha = a, scale = 0.86f + 0.14f * fastIn)
            }
            AnimationPreset.GLITCH_IN -> {
                val jitter = if (enterT < 0.85f) {
                    val step = ((ms / 35L) % 3L).toInt()
                    (step - 1) * 0.022f * (1f - enterT)
                } else 0f
                val flicker = if (enterT < 0.65f && ((ms / 40L) % 2L == 0L)) 0.55f else 1f
                AnimTransform(alpha = ease * flicker, translateX = jitter)
            }
            AnimationPreset.ROTATE_POP -> AnimTransform(
                alpha = ease,
                scale = 0.78f + 0.22f * easeOutBack(enterT),
                translateY = (1f - ease) * 0.03f,
                rotationDegrees = (1f - easeOutBack(enterT)) * -10f
            )
            AnimationPreset.ELASTIC_SLIDE -> AnimTransform(
                alpha = ease,
                translateX = (1f - easeOutBack(enterT)) * 0.09f
            )
            AnimationPreset.STAMP_SLAM -> {
                val slamScale = if (exitT < 1f) 0.92f + 0.08f * easeOutCubic(exitT) else (1.55f - 0.55f * easeOutCubic(enterT))
                AnimTransform(alpha = min(easeOutCubic((enterT * 1.4f).coerceIn(0f, 1f)), easeOutCubic(exitT)), scale = slamScale)
            }
            AnimationPreset.DRAW_ON -> {
                val drawWin = min(dur * 0.55f, max(320f, dur - 240f)).coerceAtLeast(180f)
                val reveal = easeOutCubic(((ms - startMs).toFloat() / drawWin).coerceIn(0f, 1f))
                AnimTransform(alpha = easeOutCubic(exitT), revealFraction = reveal)
            }
        }
    }

    fun isAnimatingAt(ms: Long, startMs: Long, endMs: Long, anim: AnimationPreset): Boolean {
        if (anim == AnimationPreset.NONE) return false
        if (anim == AnimationPreset.TYPEWRITER || anim == AnimationPreset.WORD_POP || anim == AnimationPreset.DRAW_ON) return true
        val dur = max(1L, endMs - startMs)
        val inWin = min(360L, dur / 3L)
        val outWin = min(260L, dur / 4L)
        return (ms - startMs) < inWin || (endMs - ms) < outWin
    }

    fun activeWordIndexAt(
        sub: SubtitleSegment,
        resolvedStartMs: Long,
        resolvedEndMs: Long,
        timelineMs: Long
    ): Int {
        if (sub.words.isNotEmpty()) {
            val srcSpan = max(1L, sub.endMs - sub.startMs).toFloat()
            val outSpan = max(1L, resolvedEndMs - resolvedStartMs).toFloat()
            val frac = ((timelineMs - resolvedStartMs).toFloat() / outSpan).coerceIn(0f, 1f)
            val estSourceMs = sub.startMs + (frac * srcSpan).toLong()
            val idx = sub.words.indexOfFirst { estSourceMs in it.startMs..it.endMs }
            if (idx >= 0) return idx
            return sub.words.indexOfLast { estSourceMs >= it.startMs }.coerceAtLeast(0)
        }
        val tokens = sub.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return -1
        val outSpan = max(1L, resolvedEndMs - resolvedStartMs).toFloat()
        val frac = ((timelineMs - resolvedStartMs).toFloat() / outSpan).coerceIn(0f, 0.999f)
        return (frac * tokens.size).toInt().coerceIn(0, tokens.lastIndex)
    }

    fun drawProgressBar(canvas: Canvas, w: Float, h: Float, config: ProgressBarConfig, progress: Float) {
        if (!config.enabled) return
        val clamped = progress.coerceIn(0f, 1f)
        val barH = max(4f, h * config.heightFraction)
        val top = if (config.position == "TOP") 0f else h - barH
        val accent = parseColorSafe(config.colorHex, Color.rgb(0, 229, 163))
        val chapters = config.segmentedChapters.let { if (it in 2..12) it else 0 }

        if (chapters >= 2) {
            val gap = max(4f, w * 0.008f)
            val segW = (w - gap * (chapters - 1)) / chapters
            val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(95, 255, 255, 255) }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            var activeIdx = 1
            for (i in 0 until chapters) {
                val segLeft = i * (segW + gap)
                val segRight = segLeft + segW
                val segStart = i.toFloat() / chapters
                val segEnd = (i + 1).toFloat() / chapters
                canvas.drawRoundRect(RectF(segLeft, top, segRight, top + barH), barH * 0.5f, barH * 0.5f, railPaint)
                val localFill = ((clamped - segStart) / (segEnd - segStart)).coerceIn(0f, 1f)
                if (localFill > 0f) {
                    activeIdx = i + 1
                    val fRight = segLeft + segW * localFill
                    fillPaint.shader = LinearGradient(
                        segLeft, top, fRight, top,
                        intArrayOf(accent, lightenColor(accent, 0.35f)),
                        null, Shader.TileMode.CLAMP
                    )
                    canvas.drawRoundRect(RectF(segLeft, top, fRight, top + barH), barH * 0.5f, barH * 0.5f, fillPaint)
                }
            }
            if (config.showStepLabel) {
                val labelText = "$activeIdx / $chapters"
                val labelSize = max(16f, min(w, h) * 0.022f)
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = labelSize
                    color = Color.WHITE
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val tw = textPaint.measureText(labelText)
                val pillW = tw + labelSize * 1.2f
                val pillH = labelSize * 1.45f
                val pillX = w - pillW - max(16f, w * 0.028f)
                val pillY = if (config.position == "TOP") top + barH + 12f else top - pillH - 12f
                val pillRect = RectF(pillX, pillY, pillX + pillW, pillY + pillH)
                canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(185, 12, 16, 26)
                })
                canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(1.8f, w * 0.0022f)
                    color = withAlpha(accent, 220)
                })
                canvas.drawText(labelText, pillRect.centerX(), pillRect.centerY() + labelSize * 0.34f, textPaint)
            }
            return
        }

        val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(90, 255, 255, 255)
        }
        canvas.drawRect(0f, top, w, top + barH, railPaint)

        val fillW = (w * clamped).coerceAtLeast(barH)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, top, fillW, top,
                intArrayOf(accent, lightenColor(accent, 0.35f)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(RectF(0f, top, fillW, top + barH), barH * 0.5f, barH * 0.5f, fillPaint)
    }

    fun drawIconOverlay(
        canvas: Canvas,
        w: Float,
        h: Float,
        item: IconOverlayItem,
        anim: AnimTransform
    ) {
        val baseSize = max(48f, min(w, h) * item.sizeFraction)
        val cx = w * item.xFraction + anim.translateX * w
        val cy = h * item.yFraction + anim.translateY * h
        val alphaInt = (item.opacity * anim.alpha * 255f).roundToInt().coerceIn(0, 255)
        if (alphaInt <= 2) return

        val accent = parseColorSafe(item.accentColorHex, Color.rgb(0, 229, 163))
        val iconColor = parseColorSafe(item.iconColorHex, Color.WHITE)
        val half = baseSize * 0.5f

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(item.rotationDegrees + anim.rotationDegrees)
        canvas.scale(anim.scale, anim.scale)

        val rect = RectF(-half, -half, half, half)
        when (item.backdropShape) {
            IconBackdropShape.CIRCLE -> {
                drawBackdropShadow(canvas, rect, half, alphaInt)
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        -half, -half, half, half,
                        intArrayOf(withAlpha(accent, alphaInt), withAlpha(darkenColor(accent, 0.25f), alphaInt)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(0f, 0f, half, fill)
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, baseSize * 0.045f)
                    color = Color.argb((alphaInt * 0.55f).roundToInt(), 255, 255, 255)
                }
                canvas.drawCircle(0f, 0f, half - ring.strokeWidth * 0.5f, ring)
            }
            IconBackdropShape.SQUIRCLE -> {
                val r = baseSize * 0.28f
                drawBackdropShadow(canvas, rect, r, alphaInt)
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        -half, -half, half, half,
                        intArrayOf(withAlpha(accent, alphaInt), withAlpha(darkenColor(accent, 0.28f), alphaInt)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(rect, r, r, fill)
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, baseSize * 0.04f)
                    color = Color.argb((alphaInt * 0.45f).roundToInt(), 255, 255, 255)
                }
                canvas.drawRoundRect(rect, r, r, border)
            }
            IconBackdropShape.HEXAGON -> {
                val hex = buildHexagonPath(half)
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        -half, -half, half, half,
                        intArrayOf(withAlpha(accent, alphaInt), withAlpha(darkenColor(accent, 0.30f), alphaInt)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.35f).roundToInt(), 0, 0, 0)
                }
                canvas.save()
                canvas.translate(0f, baseSize * 0.05f)
                canvas.drawPath(hex, shadow)
                canvas.restore()
                canvas.drawPath(hex, fill)
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, baseSize * 0.045f)
                    color = Color.argb((alphaInt * 0.55f).roundToInt(), 255, 255, 255)
                }
                canvas.drawPath(hex, stroke)
            }
            IconBackdropShape.GLOW -> {
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, (alphaInt * 0.45f).roundToInt())
                    maskFilter = BlurMaskFilter(max(8f, baseSize * 0.25f), BlurMaskFilter.Blur.NORMAL)
                }
                canvas.drawCircle(0f, 0f, half * 0.92f, glow)
                val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.85f).roundToInt(), 14, 18, 28)
                }
                canvas.drawCircle(0f, 0f, half * 0.82f, inner)
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(3f, baseSize * 0.05f)
                    color = withAlpha(accent, alphaInt)
                }
                canvas.drawCircle(0f, 0f, half * 0.82f, stroke)
            }
            IconBackdropShape.OUTLINE -> {
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.62f).roundToInt(), 10, 14, 22)
                }
                canvas.drawCircle(0f, 0f, half * 0.96f, bg)
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(3f, baseSize * 0.06f)
                    color = withAlpha(accent, alphaInt)
                }
                canvas.drawCircle(0f, 0f, half * 0.92f, ring)
            }
            IconBackdropShape.NONE -> {
                val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.5f).roundToInt(), 0, 0, 0)
                    maskFilter = BlurMaskFilter(max(4f, baseSize * 0.1f), BlurMaskFilter.Blur.NORMAL)
                }
                canvas.drawCircle(0f, baseSize * 0.04f, half * 0.55f, shadow)
            }
        }

        val iconDrawSize = if (item.backdropShape == IconBackdropShape.NONE) baseSize * 0.88f else baseSize * 0.54f
        drawVectorIconCentered(canvas, item.iconId, 0f, 0f, iconDrawSize, withAlpha(iconColor, alphaInt))
        canvas.restore()
    }

    fun drawTextCallout(
        canvas: Canvas,
        w: Float,
        h: Float,
        callout: TextCalloutItem,
        typeface: Typeface,
        anim: AnimTransform,
        timelineMs: Long = Long.MIN_VALUE
    ) {
        val stampDim = if (timelineMs != Long.MIN_VALUE) {
            VideoMotionGraphicsRenderer.computeStampDimFactor(callout, timelineMs)
        } else 1f
        val rawAlphaInt = (anim.alpha * 255f).roundToInt().coerceIn(0, 255)
        val alphaInt = (rawAlphaInt * stampDim).roundToInt().coerceIn(0, 255)
        if (rawAlphaInt <= 2) return
        val accent = parseColorSafe(callout.accentColorHex, Color.rgb(0, 200, 150))
        val iconColor = if (callout.iconColorHex.isNotBlank()) {
            parseColorSafe(callout.iconColorHex, Color.WHITE)
        } else Color.WHITE
        val style = callout.frameStyle
        val scaleMult = callout.scale.coerceIn(0.55f, 2.0f)

        val titleSize = max(24f, w * if (style == CalloutFrameStyle.STAT_KPI) 0.048f else 0.036f) * scaleMult
        val subSize = max(18f, titleSize * 0.68f)
        val hasSubtitle = callout.subtitle.isNotBlank()
        val hasIcon = callout.iconId.isNotBlank()
        val hasNumber = style == CalloutFrameStyle.NUMBER_STEP

        val isRtl = SubtitleTimingHelpers.containsRtlScript(callout.text) ||
            SubtitleTimingHelpers.containsRtlScript(callout.subtitle)

        val isLightCardStyle = when (style) {
            CalloutFrameStyle.SOCIAL_COMMENT,
            CalloutFrameStyle.SEARCH_BAR,
            CalloutFrameStyle.POLAROID_FRAME,
            CalloutFrameStyle.NEWSPAPER_CLIP,
            CalloutFrameStyle.TORN_PAPER_NOTE -> true
            CalloutFrameStyle.CHAT_BUBBLE_OUT -> {
                val luma = 0.2126f * Color.red(accent) + 0.7152f * Color.green(accent) + 0.0722f * Color.blue(accent)
                luma > 180f
            }
            else -> false
        }
        val titleColor = if (isLightCardStyle) Color.rgb(18, 22, 30) else Color.WHITE
        val subColor = if (isLightCardStyle) Color.rgb(55, 65, 81) else Color.rgb(225, 232, 245)
        val isMonoStyle = style == CalloutFrameStyle.CODE_WINDOW || style == CalloutFrameStyle.TERMINAL_CARD
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(titleColor, alphaInt)
            textSize = titleSize
            this.typeface = if (isMonoStyle) Typeface.MONOSPACE else typeface
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.88f).roundToInt(), Color.red(subColor), Color.green(subColor), Color.blue(subColor))
            textSize = subSize
            this.typeface = if (isMonoStyle) Typeface.MONOSPACE else typeface
        }

        val maxTextW = (w * 0.66f).roundToInt().coerceAtLeast(120)
        val displayTitle = when (callout.animation) {
            AnimationPreset.WORD_POP -> {
                val words = callout.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (words.size <= 1) callout.text
                else {
                    val count = (words.size * anim.revealFraction.coerceIn(0.05f, 1f)).roundToInt().coerceIn(1, words.size)
                    words.take(count).joinToString(" ")
                }
            }
            AnimationPreset.TYPEWRITER -> applyTypewriter(callout.text, anim.revealFraction)
            else -> callout.text
        }
        val align = when (style) {
            CalloutFrameStyle.LOWER_THIRD,
            CalloutFrameStyle.NUMBER_STEP,
            CalloutFrameStyle.QUOTE_FRAME,
            CalloutFrameStyle.CODE_WINDOW,
            CalloutFrameStyle.TERMINAL_CARD,
            CalloutFrameStyle.CHECKLIST_ITEM -> Layout.Alignment.ALIGN_NORMAL
            else -> Layout.Alignment.ALIGN_CENTER
        }
        val titleLayout = buildBidiLayout(displayTitle, titlePaint, maxTextW, align, isRtl)
        val subLayout = if (hasSubtitle) buildBidiLayout(callout.subtitle, subPaint, maxTextW, align, isRtl) else null

        val measuredTitleW = (0 until titleLayout.lineCount).maxOfOrNull { titleLayout.getLineWidth(it) } ?: titleSize * 2f
        val measuredSubW = subLayout?.let { sl -> (0 until sl.lineCount).maxOfOrNull { sl.getLineWidth(it) } } ?: 0f
        val contentTextW = max(measuredTitleW, measuredSubW)
        val contentTextH = titleLayout.height + (subLayout?.let { it.height + titleSize * 0.22f } ?: 0f)

        val iconBoxSize = when {
            hasNumber -> titleSize * 1.65f
            hasIcon -> titleSize * 1.25f
            else -> 0f
        }
        val iconGap = if (iconBoxSize > 0f) titleSize * 0.42f else 0f
        val padH = w * 0.034f * scaleMult
        val padV = h * 0.015f * scaleMult
        val accentBarW = if (style == CalloutFrameStyle.LOWER_THIRD || style == CalloutFrameStyle.QUOTE_FRAME) {
            max(8f, w * 0.012f * scaleMult)
        } else 0f

        val boxW = contentTextW + padH * 2f + iconBoxSize + iconGap + accentBarW
        val boxH = max(contentTextH, iconBoxSize) + padV * 2f

        val cx = w * callout.xFraction + anim.translateX * w
        val cy = h * callout.yFraction + anim.translateY * h
        val boxRect = RectF(cx - boxW * 0.5f, cy - boxH * 0.5f, cx + boxW * 0.5f, cy + boxH * 0.5f)
        val corner = when (style) {
            CalloutFrameStyle.GRADIENT_PILL,
            CalloutFrameStyle.SUBSCRIBE_CTA -> boxH * 0.5f
            CalloutFrameStyle.RIBBON_TAG -> max(6f, w * 0.008f)
            CalloutFrameStyle.LOWER_THIRD -> max(10f, w * 0.012f)
            else -> max(18f, w * 0.025f)
        }

        canvas.save()
        val animRot = anim.rotationDegrees
        if (callout.stopMotionBoil || style == CalloutFrameStyle.TORN_PAPER_NOTE) {
            val (bx, by, br) = VideoCore15EffectsRenderer.computeStopMotionBoilOffset(
                timelineMs,
                kotlin.math.abs(callout.id.hashCode())
            )
            canvas.translate(bx, by)
            val baseTilt = if (kotlin.math.abs(callout.rotationDegrees) > 0.1f) callout.rotationDegrees else if (style == CalloutFrameStyle.TORN_PAPER_NOTE) -2.8f else 0f
            if (kotlin.math.abs(baseTilt + br + animRot) > 0.05f) {
                canvas.rotate(baseTilt + br + animRot, cx, cy)
            }
        } else if (kotlin.math.abs(callout.rotationDegrees + animRot) > 0.1f) {
            canvas.rotate(callout.rotationDegrees + animRot, cx, cy)
        }
        canvas.scale(anim.scale, anim.scale, cx, cy)

        // Draw frame backdrop by template
        when (style) {
            CalloutFrameStyle.BADGE -> {
                drawBackdropShadow(canvas, boxRect, corner, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        boxRect.left, boxRect.top, boxRect.right, boxRect.bottom,
                        intArrayOf(
                            Color.argb((alphaInt * 0.90f).roundToInt(), 18, 22, 32),
                            Color.argb((alphaInt * 0.88f).roundToInt(), 28, 34, 48)
                        ), null, Shader.TileMode.CLAMP
                    )
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(3f, w * 0.0042f)
                    color = withAlpha(accent, alphaInt)
                }
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                canvas.drawRoundRect(boxRect, corner, corner, border)
            }
            CalloutFrameStyle.LOWER_THIRD -> {
                drawBackdropShadow(canvas, boxRect, corner, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.90f).roundToInt(), 14, 18, 28)
                }
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                val barRect = if (isRtl) {
                    RectF(boxRect.right - accentBarW, boxRect.top, boxRect.right, boxRect.bottom)
                } else {
                    RectF(boxRect.left, boxRect.top, boxRect.left + accentBarW, boxRect.bottom)
                }
                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        barRect.left, barRect.top, barRect.left, barRect.bottom,
                        intArrayOf(withAlpha(lightenColor(accent, 0.25f), alphaInt), withAlpha(accent, alphaInt)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(barRect, corner * 0.5f, corner * 0.5f, barPaint)
            }
            CalloutFrameStyle.GLASS_CARD -> {
                drawBackdropShadow(canvas, boxRect, corner, (alphaInt * 0.7f).roundToInt())
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        boxRect.left, boxRect.top, boxRect.left, boxRect.bottom,
                        intArrayOf(
                            Color.argb((alphaInt * 0.34f).roundToInt(), 255, 255, 255),
                            Color.argb((alphaInt * 0.16f).roundToInt(), 220, 232, 255)
                        ), null, Shader.TileMode.CLAMP
                    )
                }
                val darkBacking = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.42f).roundToInt(), 10, 14, 24)
                }
                val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2.5f, w * 0.003f)
                    color = Color.argb((alphaInt * 0.65f).roundToInt(), 255, 255, 255)
                }
                canvas.drawRoundRect(boxRect, corner, corner, darkBacking)
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                canvas.drawRoundRect(boxRect, corner, corner, rim)
            }
            CalloutFrameStyle.NEON_FRAME -> {
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(10f, w * 0.015f)
                    color = withAlpha(accent, (alphaInt * 0.52f).roundToInt())
                    maskFilter = BlurMaskFilter(max(10f, w * 0.016f), BlurMaskFilter.Blur.NORMAL)
                }
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.88f).roundToInt(), 8, 12, 20)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(3.5f, w * 0.0045f)
                    color = withAlpha(lightenColor(accent, 0.2f), alphaInt)
                }
                canvas.drawRoundRect(boxRect, corner, corner, glow)
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                canvas.drawRoundRect(boxRect, corner, corner, border)
            }
            CalloutFrameStyle.SPEECH_BUBBLE -> {
                val tailH = max(14f, boxH * 0.22f)
                val tailW = max(18f, tailH * 1.1f)
                val path = Path().apply {
                    addRoundRect(boxRect, corner, corner, Path.Direction.CW)
                    val tx = boxRect.centerX()
                    moveTo(tx - tailW * 0.5f, boxRect.bottom - 2f)
                    lineTo(tx, boxRect.bottom + tailH)
                    lineTo(tx + tailW * 0.5f, boxRect.bottom - 2f)
                    close()
                }
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.94f).roundToInt(), 20, 26, 38)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(3f, w * 0.004f)
                    color = withAlpha(accent, alphaInt)
                }
                canvas.drawPath(path, bg)
                canvas.drawPath(path, border)
            }
            CalloutFrameStyle.RIBBON_TAG -> {
                val notch = min(boxH * 0.36f, padH * 0.9f)
                val path = Path().apply {
                    moveTo(boxRect.left, boxRect.top)
                    lineTo(boxRect.right, boxRect.top)
                    lineTo(boxRect.right - notch, boxRect.centerY())
                    lineTo(boxRect.right, boxRect.bottom)
                    lineTo(boxRect.left, boxRect.bottom)
                    lineTo(boxRect.left + notch, boxRect.centerY())
                    close()
                }
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        boxRect.left, boxRect.top, boxRect.right, boxRect.bottom,
                        intArrayOf(withAlpha(accent, alphaInt), withAlpha(darkenColor(accent, 0.28f), alphaInt)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawPath(path, bg)
            }
            CalloutFrameStyle.NUMBER_STEP -> {
                drawBackdropShadow(canvas, boxRect, corner, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.92f).roundToInt(), 16, 20, 30)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2.5f, w * 0.003f)
                    color = Color.argb((alphaInt * 0.45f).roundToInt(), 255, 255, 255)
                }
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                canvas.drawRoundRect(boxRect, corner, corner, border)
            }
            CalloutFrameStyle.QUOTE_FRAME -> {
                drawBackdropShadow(canvas, boxRect, corner, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.88f).roundToInt(), 18, 22, 34)
                }
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                val qPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, (alphaInt * 0.65f).roundToInt())
                    textSize = titleSize * 2.1f
                    this.typeface = Typeface.SERIF
                }
                canvas.drawText("“", boxRect.left + padH * 0.55f, boxRect.top + titleSize * 1.45f, qPaint)
                val barRect = if (isRtl) {
                    RectF(boxRect.right - accentBarW, boxRect.top + corner * 0.4f, boxRect.right, boxRect.bottom - corner * 0.4f)
                } else {
                    RectF(boxRect.left, boxRect.top + corner * 0.4f, boxRect.left + accentBarW, boxRect.bottom - corner * 0.4f)
                }
                canvas.drawRoundRect(barRect, accentBarW * 0.5f, accentBarW * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, alphaInt)
                })
            }
            CalloutFrameStyle.STAT_KPI -> {
                drawBackdropShadow(canvas, boxRect, corner, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        boxRect.left, boxRect.top, boxRect.right, boxRect.bottom,
                        intArrayOf(
                            Color.argb((alphaInt * 0.94f).roundToInt(), 14, 20, 32),
                            Color.argb((alphaInt * 0.90f).roundToInt(), 22, 32, 48)
                        ), null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                val topStripe = RectF(boxRect.left + corner * 0.3f, boxRect.top, boxRect.right - corner * 0.3f, boxRect.top + max(6f, h * 0.006f))
                canvas.drawRoundRect(topStripe, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, alphaInt)
                })
                titlePaint.color = withAlpha(lightenColor(accent, 0.15f), alphaInt)
            }
            CalloutFrameStyle.POINTER_CALLOUT -> {
                drawBackdropShadow(canvas, boxRect, corner, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.92f).roundToInt(), 16, 20, 28)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(3.5f, w * 0.0045f)
                    color = withAlpha(accent, alphaInt)
                }
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                canvas.drawRoundRect(boxRect, corner, corner, border)
                // Draw directional pointer arrow outside frame
                val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, alphaInt) }
                val aLen = max(24f, boxH * 0.42f)
                val aHead = max(14f, aLen * 0.45f)
                val dir = callout.pointerDirection.uppercase()
                val arrowPath = Path()
                when (dir) {
                    "UP" -> {
                        val ax = boxRect.centerX()
                        arrowPath.moveTo(ax, boxRect.top - aLen)
                        arrowPath.lineTo(ax - aHead * 0.6f, boxRect.top - aLen * 0.25f)
                        arrowPath.lineTo(ax + aHead * 0.6f, boxRect.top - aLen * 0.25f)
                    }
                    "LEFT" -> {
                        val ay = boxRect.centerY()
                        arrowPath.moveTo(boxRect.left - aLen, ay)
                        arrowPath.lineTo(boxRect.left - aLen * 0.25f, ay - aHead * 0.6f)
                        arrowPath.lineTo(boxRect.left - aLen * 0.25f, ay + aHead * 0.6f)
                    }
                    "RIGHT" -> {
                        val ay = boxRect.centerY()
                        arrowPath.moveTo(boxRect.right + aLen, ay)
                        arrowPath.lineTo(boxRect.right + aLen * 0.25f, ay - aHead * 0.6f)
                        arrowPath.lineTo(boxRect.right + aLen * 0.25f, ay + aHead * 0.6f)
                    }
                    else -> {
                        val ax = boxRect.centerX()
                        arrowPath.moveTo(ax, boxRect.bottom + aLen)
                        arrowPath.lineTo(ax - aHead * 0.6f, boxRect.bottom + aLen * 0.25f)
                        arrowPath.lineTo(ax + aHead * 0.6f, boxRect.bottom + aLen * 0.25f)
                    }
                }
                arrowPath.close()
                canvas.drawPath(arrowPath, arrowPaint)
            }
            CalloutFrameStyle.SUBSCRIBE_CTA,
            CalloutFrameStyle.GRADIENT_PILL -> {
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, (alphaInt * 0.36f).roundToInt())
                    maskFilter = BlurMaskFilter(max(8f, w * 0.012f), BlurMaskFilter.Blur.NORMAL)
                }
                canvas.drawRoundRect(boxRect, corner, corner, glow)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        boxRect.left, boxRect.top, boxRect.right, boxRect.bottom,
                        intArrayOf(withAlpha(accent, alphaInt), withAlpha(shiftHue(accent, 28f), alphaInt)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(boxRect, corner, corner, bg)
            }
            else -> {
                VideoCalloutExtraFrames.drawExtraFrame(
                    canvas, style, boxRect, corner, w, h, accent, alphaInt, isRtl, titlePaint, timelineMs,
                    seed = kotlin.math.abs(callout.id.hashCode())
                )
            }
        }

        // Draw optional badge number / vector icon inside frame
        val leadStartX = if (isRtl) boxRect.right - padH - accentBarW - iconBoxSize else boxRect.left + padH + accentBarW
        if (hasNumber) {
            val badgeRect = RectF(leadStartX, cy - iconBoxSize * 0.5f, leadStartX + iconBoxSize, cy + iconBoxSize * 0.5f)
            canvas.drawCircle(badgeRect.centerX(), badgeRect.centerY(), iconBoxSize * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(accent, alphaInt)
            })
            val numText = callout.badgeNumber.ifBlank { "01" }.take(3)
            val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(Color.WHITE, alphaInt)
                textSize = titleSize * 0.82f
                this.typeface = typeface
                textAlign = Paint.Align.CENTER
            }
            val fm = numPaint.fontMetrics
            canvas.drawText(numText, badgeRect.centerX(), badgeRect.centerY() - (fm.ascent + fm.descent) * 0.5f, numPaint)
        } else if (hasIcon) {
            drawVectorIconCentered(
                canvas,
                callout.iconId,
                leadStartX + iconBoxSize * 0.5f,
                cy,
                iconBoxSize * 0.88f,
                withAlpha(iconColor, alphaInt)
            )
        }

        // Draw title + optional subtitle aligned nicely around icon/number
        val textCenterX = if (isRtl) {
            boxRect.centerX() - (iconBoxSize + iconGap + accentBarW) * 0.5f
        } else {
            boxRect.centerX() + (iconBoxSize + iconGap + accentBarW) * 0.5f
        }
        val textOriginX = when (align) {
            Layout.Alignment.ALIGN_CENTER -> textCenterX - maxTextW * 0.5f
            else -> if (isRtl) {
                boxRect.right - padH - accentBarW - iconBoxSize - iconGap - maxTextW
            } else {
                boxRect.left + padH + accentBarW + iconBoxSize + iconGap
            }
        }
        val textTopY = cy - contentTextH * 0.5f
        canvas.save()
        canvas.translate(textOriginX, textTopY)
        titleLayout.draw(canvas)
        if (subLayout != null) {
            canvas.translate(0f, titleLayout.height + titleSize * 0.22f)
            subLayout.draw(canvas)
        }
        canvas.restore()
        // Multi-stage choreographed stamp overlay (e.g., X cross-out / checkmark / strike after hold delay)
        if (timelineMs != Long.MIN_VALUE && callout.stampType != CalloutStateStamp.NONE) {
            VideoMotionGraphicsRenderer.drawCalloutStateStamp(canvas, boxRect, callout, timelineMs, rawAlphaInt)
        }
        canvas.restore()
    }

    fun drawSubtitle(
        canvas: Canvas,
        w: Float,
        h: Float,
        sub: SubtitleSegment,
        defaultStyle: SubtitleStylePreset,
        typeface: Typeface,
        timelineMs: Long,
        resolvedStartMs: Long,
        resolvedEndMs: Long
    ) {
        if (sub.text.isBlank()) return
        val style = sub.styleOverride ?: defaultStyle
        val anim = computeAnimationTransform(timelineMs, resolvedStartMs, resolvedEndMs, sub.animation)
        val alphaInt = (anim.alpha * 255f).roundToInt().coerceIn(0, 255)
        if (alphaInt <= 2) return

        val rawDisplayText = if (sub.animation == AnimationPreset.TYPEWRITER) {
            applyTypewriter(sub.text, anim.revealFraction)
        } else sub.text
        val bilingualPipeIdx = if (style == SubtitleStylePreset.BILINGUAL_STACK) rawDisplayText.indexOf('|') else -1
        val displayText = if (bilingualPipeIdx > 0) {
            rawDisplayText.substring(0, bilingualPipeIdx).trim() + "\n" + rawDisplayText.substring(bilingualPipeIdx + 1).trim()
        } else rawDisplayText

        val isRtl = SubtitleTimingHelpers.containsRtlScript(displayText)
        val accent = parseColorSafe(sub.accentColorHex, Color.rgb(0, 229, 163))
        val highlight = parseColorSafe(sub.highlightColorHex, Color.rgb(255, 212, 59))
        val activeIdx = activeWordIndexAt(sub, resolvedStartMs, resolvedEndMs, timelineMs)
        val activeRange = resolveActiveWordCharRange(displayText, sub.highlightWord, activeIdx)

        val baseSize = max(26f, w * when (style) {
            SubtitleStylePreset.REELS_BOLD -> 0.050f
            SubtitleStylePreset.KARAOKE_POP -> 0.047f
            else -> 0.043f
        }) * sub.fontScale

        val maxTextW = (w * 0.86f).roundToInt().coerceAtLeast(160)
        val baseColor = when (style) {
            SubtitleStylePreset.YELLOW_CINEMA -> Color.rgb(255, 224, 66)
            SubtitleStylePreset.TWO_TONE_DUO -> Color.rgb(245, 248, 255)
            else -> Color.WHITE
        }

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = baseSize
            this.typeface = typeface
            color = withAlpha(baseColor, alphaInt)
            if (style == SubtitleStylePreset.MINIMAL_SHADOW ||
                style == SubtitleStylePreset.YELLOW_CINEMA ||
                style == SubtitleStylePreset.REELS_BOLD ||
                style == SubtitleStylePreset.KARAOKE_POP ||
                style == SubtitleStylePreset.UNDERLINE_ACCENT ||
                style == SubtitleStylePreset.MARKER_HIGHLIGHT ||
                style == SubtitleStylePreset.TWO_TONE_DUO ||
                style == SubtitleStylePreset.KARAOKE_SWEEP ||
                style == SubtitleStylePreset.BILINGUAL_STACK
            ) {
                setShadowLayer(8f, 0f, 3f, Color.argb((alphaInt * 0.88f).roundToInt(), 0, 0, 0))
            }
        }

        // Build styled Spannable preserving full Persian/Arabic shaping & ligatures
        val spannable = SpannableString(displayText)
        if (style == SubtitleStylePreset.BILINGUAL_STACK) {
            val nl = displayText.indexOf('\n')
            if (nl in 1 until displayText.length - 1) {
                spannable.setSpan(RelativeSizeSpan(0.76f), nl + 1, displayText.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                spannable.setSpan(
                    ForegroundColorSpan(Color.argb((alphaInt * 0.90f).roundToInt(), 226, 232, 240)),
                    nl + 1, displayText.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
        if (activeRange != null && activeRange.first < activeRange.second && activeRange.second <= displayText.length) {
            when (style) {
                SubtitleStylePreset.KARAOKE_POP,
                SubtitleStylePreset.REELS_BOLD -> {
                    spannable.setSpan(
                        ForegroundColorSpan(withAlpha(highlight, alphaInt)),
                        activeRange.first, activeRange.second, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    if (sub.animation == AnimationPreset.WORD_POP || style == SubtitleStylePreset.KARAOKE_POP) {
                        spannable.setSpan(
                            RelativeSizeSpan(1.13f),
                            activeRange.first, activeRange.second, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                    }
                }
                SubtitleStylePreset.MARKER_HIGHLIGHT -> {
                    spannable.setSpan(
                        ForegroundColorSpan(withAlpha(Color.rgb(12, 16, 24), alphaInt)),
                        activeRange.first, activeRange.second, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                SubtitleStylePreset.NEON_GLOW -> {
                    spannable.setSpan(
                        ForegroundColorSpan(withAlpha(lightenColor(accent, 0.25f), alphaInt)),
                        activeRange.first, activeRange.second, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                SubtitleStylePreset.UNDERLINE_ACCENT -> {
                    spannable.setSpan(
                        ForegroundColorSpan(withAlpha(accent, alphaInt)),
                        activeRange.first, activeRange.second, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                SubtitleStylePreset.TWO_TONE_DUO -> {
                    spannable.setSpan(
                        ForegroundColorSpan(withAlpha(accent, alphaInt)),
                        activeRange.first, activeRange.second, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    spannable.setSpan(
                        RelativeSizeSpan(1.09f),
                        activeRange.first, activeRange.second, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                SubtitleStylePreset.KARAOKE_SWEEP -> {
                    spannable.setSpan(
                        ForegroundColorSpan(withAlpha(Color.rgb(12, 16, 24), alphaInt)),
                        activeRange.first, activeRange.second, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    spannable.setSpan(
                        RelativeSizeSpan(1.07f),
                        activeRange.first, activeRange.second, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                else -> {
                    if (sub.highlightWord.isNotBlank()) {
                        spannable.setSpan(
                            ForegroundColorSpan(withAlpha(highlight, alphaInt)),
                            activeRange.first, activeRange.second, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                    }
                }
            }
        }

        val layout = buildBidiLayout(spannable, textPaint, maxTextW, Layout.Alignment.ALIGN_CENTER, isRtl)
        val measuredW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: baseSize * 2f
        val padH = w * 0.042f
        val padV = h * 0.016f
        val speakerExtraH = if (sub.speakerLabel.isNotBlank() && style == SubtitleStylePreset.EDITORIAL_CARD) baseSize * 0.72f else 0f
        val boxW = measuredW + padH * 2f
        val boxH = layout.height + padV * 2f + speakerExtraH
        val cx = w * 0.5f + anim.translateX * w
        val cy = (h * sub.yFraction + anim.translateY * h).coerceIn(boxH * 0.6f, h - boxH * 0.6f)
        val boxRect = RectF(cx - boxW * 0.5f, cy - boxH * 0.5f, cx + boxW * 0.5f, cy + boxH * 0.5f)
        val textX = cx - maxTextW * 0.5f
        val textY = boxRect.top + padV + speakerExtraH

        canvas.save()
        canvas.scale(anim.scale, anim.scale, cx, cy)
        if (kotlin.math.abs(anim.rotationDegrees) > 0.05f) {
            canvas.rotate(anim.rotationDegrees, cx, cy)
        }

        // Draw backdrop box/card per preset
        when (style) {
            SubtitleStylePreset.VAZIRMATN_BOX -> {
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((alphaInt * 0.88f).roundToInt(), 12, 14, 20) }
                canvas.drawRoundRect(boxRect, max(16f, w * 0.022f), max(16f, w * 0.022f), bg)
            }
            SubtitleStylePreset.MODERN_CLEAN -> {
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((alphaInt * 0.68f).roundToInt(), 20, 26, 40) }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2f, w * 0.0028f)
                    color = Color.argb((alphaInt * 0.52f).roundToInt(), 255, 255, 255)
                }
                val r = max(24f, boxH * 0.45f)
                canvas.drawRoundRect(boxRect, r, r, bg)
                canvas.drawRoundRect(boxRect, r, r, border)
            }
            SubtitleStylePreset.GRADIENT_PILL -> {
                drawBackdropShadow(canvas, boxRect, boxH * 0.48f, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        boxRect.left, boxRect.top, boxRect.right, boxRect.bottom,
                        intArrayOf(
                            withAlpha(darkenColor(accent, 0.35f), (alphaInt * 0.92f).roundToInt()),
                            withAlpha(shiftHue(accent, 34f), (alphaInt * 0.90f).roundToInt())
                        ), null, Shader.TileMode.CLAMP
                    )
                }
                val r = max(26f, boxH * 0.48f)
                canvas.drawRoundRect(boxRect, r, r, bg)
            }
            SubtitleStylePreset.NEON_GLOW -> {
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(10f, w * 0.014f)
                    color = withAlpha(accent, (alphaInt * 0.50f).roundToInt())
                    maskFilter = BlurMaskFilter(max(12f, w * 0.018f), BlurMaskFilter.Blur.NORMAL)
                }
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.80f).roundToInt(), 8, 12, 22)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(3f, w * 0.004f)
                    color = withAlpha(accent, alphaInt)
                }
                val r = max(18f, w * 0.024f)
                canvas.drawRoundRect(boxRect, r, r, glow)
                canvas.drawRoundRect(boxRect, r, r, bg)
                canvas.drawRoundRect(boxRect, r, r, border)
            }
            SubtitleStylePreset.EDITORIAL_CARD -> {
                drawBackdropShadow(canvas, boxRect, max(16f, w * 0.02f), alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.90f).roundToInt(), 16, 18, 26)
                }
                val r = max(16f, w * 0.02f)
                canvas.drawRoundRect(boxRect, r, r, bg)
                val stripe = if (isRtl) {
                    RectF(boxRect.right - 9f, boxRect.top + 8f, boxRect.right, boxRect.bottom - 8f)
                } else {
                    RectF(boxRect.left, boxRect.top + 8f, boxRect.left + 9f, boxRect.bottom - 8f)
                }
                canvas.drawRoundRect(stripe, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, alphaInt)
                })
                if (sub.speakerLabel.isNotBlank()) {
                    val spPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = withAlpha(accent, alphaInt)
                        textSize = baseSize * 0.56f
                        this.typeface = typeface
                        textAlign = Paint.Align.CENTER
                    }
                    canvas.drawText(sub.speakerLabel, cx, boxRect.top + padV * 0.85f + baseSize * 0.42f, spPaint)
                }
            }
            SubtitleStylePreset.BROADCAST_LOWER -> {
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.90f).roundToInt(), 11, 16, 28)
                }
                val r = max(8f, w * 0.012f)
                canvas.drawRoundRect(boxRect, r, r, bg)
                val bar = RectF(boxRect.left, boxRect.bottom - max(4f, h * 0.0045f), boxRect.right, boxRect.bottom)
                canvas.drawRoundRect(bar, 2f, 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, alphaInt) })
            }
            SubtitleStylePreset.BILINGUAL_STACK -> {
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.78f).roundToInt(), 10, 14, 24)
                }
                val r = max(16f, w * 0.022f)
                canvas.drawRoundRect(boxRect, r, r, bg)
                canvas.drawRoundRect(boxRect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2f, w * 0.0022f)
                    color = withAlpha(accent, (alphaInt * 0.55f).roundToInt())
                })
            }
            SubtitleStylePreset.YELLOW_CINEMA,
            SubtitleStylePreset.MINIMAL_SHADOW,
            SubtitleStylePreset.KARAOKE_POP,
            SubtitleStylePreset.MARKER_HIGHLIGHT,
            SubtitleStylePreset.REELS_BOLD,
            SubtitleStylePreset.UNDERLINE_ACCENT,
            SubtitleStylePreset.TWO_TONE_DUO,
            SubtitleStylePreset.KARAOKE_SWEEP -> Unit
        }

        // Draw active-word marker pill, karaoke sweep glow pill, or kinetic underline behind/under exact RTL/LTR glyph bounds
        if (activeRange != null && (style == SubtitleStylePreset.MARKER_HIGHLIGHT || style == SubtitleStylePreset.UNDERLINE_ACCENT || style == SubtitleStylePreset.KARAOKE_SWEEP)) {
            val wordRect = computeWordBounds(layout, activeRange.first, activeRange.second)
            if (wordRect != null) {
                canvas.save()
                canvas.translate(textX, textY)
                if (style == SubtitleStylePreset.MARKER_HIGHLIGHT || style == SubtitleStylePreset.KARAOKE_SWEEP) {
                    val pill = RectF(
                        wordRect.left - baseSize * 0.24f,
                        wordRect.top - baseSize * 0.07f,
                        wordRect.right + baseSize * 0.24f,
                        wordRect.bottom + baseSize * 0.09f
                    )
                    val mPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = withAlpha(if (style == SubtitleStylePreset.KARAOKE_SWEEP) accent else highlight, alphaInt)
                    }
                    canvas.drawRoundRect(pill, baseSize * 0.24f, baseSize * 0.24f, mPaint)
                    if (style == SubtitleStylePreset.KARAOKE_SWEEP) {
                        canvas.drawRoundRect(pill, baseSize * 0.24f, baseSize * 0.24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            this.style = Paint.Style.STROKE
                            strokeWidth = max(2f, baseSize * 0.05f)
                            color = Color.argb((alphaInt * 0.85f).roundToInt(), 255, 255, 255)
                        })
                    }
                } else {
                    val barH = max(5f, baseSize * 0.13f)
                    val uRect = RectF(
                        wordRect.left - baseSize * 0.06f,
                        wordRect.bottom - barH * 0.2f,
                        wordRect.right + baseSize * 0.06f,
                        wordRect.bottom + barH * 0.8f
                    )
                    val uPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, alphaInt) }
                    canvas.drawRoundRect(uRect, barH * 0.5f, barH * 0.5f, uPaint)
                }
                canvas.restore()
            }
        }

        // Thick crisp outline stroke for frameless viral styles
        val needsStroke = style in setOf(
            SubtitleStylePreset.YELLOW_CINEMA,
            SubtitleStylePreset.MINIMAL_SHADOW,
            SubtitleStylePreset.KARAOKE_POP,
            SubtitleStylePreset.REELS_BOLD,
            SubtitleStylePreset.MARKER_HIGHLIGHT,
            SubtitleStylePreset.UNDERLINE_ACCENT,
            SubtitleStylePreset.TWO_TONE_DUO,
            SubtitleStylePreset.KARAOKE_SWEEP
        )
        if (needsStroke) {
            val strokePaint = TextPaint(textPaint).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = max(5f, baseSize * if (style == SubtitleStylePreset.REELS_BOLD) 0.20f else 0.15f)
                strokeJoin = Paint.Join.ROUND
                color = Color.argb((alphaInt * 0.92f).roundToInt(), 0, 0, 0)
            }
            val strokeLayout = buildBidiLayout(displayText, strokePaint, maxTextW, Layout.Alignment.ALIGN_CENTER, isRtl)
            canvas.save()
            canvas.translate(textX, textY)
            strokeLayout.draw(canvas)
            canvas.restore()
        }

        canvas.translate(textX, textY)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawVectorIconCentered(
        canvas: Canvas,
        iconId: String,
        cx: Float,
        cy: Float,
        drawSize: Float,
        tintColor: Int
    ) {
        val cached = getOrLoadVectorPath(iconId) ?: return
        val scale = min(drawSize / max(1f, cached.viewportW), drawSize / max(1f, cached.viewportH))
        val m = Matrix().apply {
            setTranslate(-cached.viewportW * 0.5f, -cached.viewportH * 0.5f)
            postScale(scale, scale)
            postTranslate(cx, cy)
        }
        val drawPath = Path()
        cached.path.transform(m, drawPath)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = tintColor
        }
        canvas.drawPath(drawPath, p)
    }

    private fun getOrLoadVectorPath(rawIconId: String): CachedVectorPath? {
        val key = rawIconId.trim().lowercase()
        if (key.isEmpty()) return null
        synchronized(parsedPathCache) {
            parsedPathCache[key]?.let { return it }
        }
        val repo = iconRepository ?: return null
        val entry = repo.findIcon(key) ?: return null
        val path = runCatching { PathParser.createPathFromPathData(entry.pathData) }.getOrNull() ?: return null
        val cached = CachedVectorPath(path, entry.viewportWidth.toFloat(), entry.viewportHeight.toFloat())
        synchronized(parsedPathCache) {
            parsedPathCache[key] = cached
        }
        return cached
    }

    private fun computeWordBounds(layout: StaticLayout, start: Int, end: Int): RectF? {
        if (start < 0 || end <= start || end > layout.text.length) return null
        val lineStart = layout.getLineForOffset(start)
        val lineEnd = layout.getLineForOffset((end - 1).coerceAtLeast(start))
        if (lineStart != lineEnd) return null // Keep pill clean on single line
        val x1 = layout.getPrimaryHorizontal(start)
        val x2 = layout.getPrimaryHorizontal(end)
        val left = min(x1, x2)
        val right = max(x1, x2)
        if (right - left < 4f) return null
        return RectF(
            left,
            layout.getLineTop(lineStart).toFloat(),
            right,
            layout.getLineBottom(lineStart).toFloat()
        )
    }

    private fun resolveActiveWordCharRange(text: String, explicitHighlight: String, activeWordIdx: Int): Pair<Int, Int>? {
        if (explicitHighlight.isNotBlank()) {
            val found = text.indexOf(explicitHighlight, ignoreCase = true)
            if (found >= 0) return found to (found + explicitHighlight.length)
        }
        if (activeWordIdx < 0) return null
        val regex = Regex("\\S+")
        val matches = regex.findAll(text).toList()
        if (matches.isEmpty()) return null
        val match = matches[activeWordIdx.coerceIn(0, matches.lastIndex)]
        return match.range.first to (match.range.last + 1)
    }

    private fun buildBidiLayout(
        text: CharSequence,
        paint: TextPaint,
        maxWidth: Int,
        align: Layout.Alignment,
        isRtl: Boolean
    ): StaticLayout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
        .setAlignment(align)
        .setTextDirection(if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR)
        .setLineSpacing(6f, 1.08f)
        .setIncludePad(false)
        .build()

    private fun applyTypewriter(text: String, revealFraction: Float): String {
        if (revealFraction >= 0.99f || text.isEmpty()) return text
        val count = max(1, (text.length * revealFraction).roundToInt()).coerceAtMost(text.length)
        return text.substring(0, count)
    }

    private fun drawBackdropShadow(canvas: Canvas, rect: RectF, radius: Float, alphaInt: Int) {
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.34f).roundToInt(), 0, 0, 0)
        }
        canvas.drawRoundRect(
            RectF(rect.left + 3f, rect.top + 6f, rect.right + 3f, rect.bottom + 6f),
            radius, radius, shadow
        )
    }

    private fun buildHexagonPath(radius: Float): Path = Path().apply {
        for (i in 0 until 6) {
            val angle = (PI / 3.0 * i) - (PI / 2.0)
            val x = (radius * cos(angle)).toFloat()
            val y = (radius * sin(angle)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    private fun easeOutCubic(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun easeOutBack(t: Float): Float {
        val c = t.coerceIn(0f, 1f) - 1f
        val c1 = 1.70158f
        val c3 = c1 + 1f
        return (1f + c3 * c * c * c + c1 * c * c).coerceIn(0.4f, 1.15f)
    }

    private fun parseColorSafe(hex: String?, fallback: Int): Int {
        if (hex.isNullOrBlank()) return fallback
        return runCatching { Color.parseColor(hex.trim()) }.getOrDefault(fallback)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun lightenColor(color: Int, amount: Float): Int {
        val a = amount.coerceIn(0f, 1f)
        val r = (Color.red(color) + (255 - Color.red(color)) * a).roundToInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * a).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * a).roundToInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), r, g, b)
    }

    private fun darkenColor(color: Int, amount: Float): Int {
        val factor = (1f - amount.coerceIn(0f, 1f))
        return Color.argb(
            Color.alpha(color),
            (Color.red(color) * factor).roundToInt().coerceIn(0, 255),
            (Color.green(color) * factor).roundToInt().coerceIn(0, 255),
            (Color.blue(color) * factor).roundToInt().coerceIn(0, 255)
        )
    }

    /**
     * Renders lightweight animated luminous VFX overlays (glow flash, sparkle glint,
     * diagonal light sweep, expanding focus ring, beat vignette pulse).
     */
    fun drawVfxOverlay(
        canvas: Canvas,
        w: Float,
        h: Float,
        vfx: VfxOverlayItem,
        timelineMs: Long,
        startMs: Long,
        endMs: Long
    ) {
        val dur = max(1L, endMs - startMs).toFloat()
        val p = ((timelineMs - startMs).toFloat() / dur).coerceIn(0f, 1f)
        val cx = w * vfx.xFraction
        val cy = h * vfx.yFraction
        val baseR = min(w, h) * vfx.radiusFraction
        val accent = parseColorSafe(vfx.colorHex, Color.rgb(255, 212, 59))
        val bell = sin(p * PI.toFloat()).coerceIn(0f, 1f)
        val intensity = vfx.intensity.coerceIn(0.1f, 1f)

        when (vfx.effectType) {
            VfxEffectType.GLOW_FLASH -> {
                val radius = max(12f, baseR * (0.55f + 0.65f * easeOutCubic(p)))
                val coreAlpha = (bell * intensity * 215f).roundToInt().coerceIn(0, 255)
                val midAlpha = (bell * intensity * 120f).roundToInt().coerceIn(0, 255)
                val grad = android.graphics.RadialGradient(
                    cx, cy, radius,
                    intArrayOf(
                        withAlpha(Color.WHITE, coreAlpha),
                        withAlpha(accent, midAlpha),
                        withAlpha(accent, 0)
                    ),
                    floatArrayOf(0f, 0.35f, 1f),
                    Shader.TileMode.CLAMP
                )
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = grad }
                canvas.drawCircle(cx, cy, radius, paint)
            }
            VfxEffectType.SPARKLE_BURST -> {
                val stars = listOf(
                    Triple(0f, 0f, 1.0f),
                    Triple(-0.55f, -0.35f, 0.52f),
                    Triple(0.58f, -0.28f, 0.48f),
                    Triple(0.28f, 0.46f, 0.38f),
                    Triple(-0.34f, 0.42f, 0.34f)
                )
                stars.forEachIndexed { idx, (ox, oy, relSize) ->
                    val localP = ((p - idx * 0.08f) / 0.72f).coerceIn(0f, 1f)
                    if (localP <= 0f || localP >= 1f) return@forEachIndexed
                    val starBell = sin(localP * PI.toFloat())
                    val r = baseR * 0.45f * relSize * (0.5f + 0.6f * starBell)
                    val sx = cx + ox * baseR * (0.65f + 0.45f * localP)
                    val sy = cy + oy * baseR * (0.65f + 0.45f * localP)
                    val path = Path().apply {
                        val inner = r * 0.22f
                        moveTo(sx, sy - r)
                        lineTo(sx + inner, sy - inner)
                        lineTo(sx + r, sy)
                        lineTo(sx + inner, sy + inner)
                        lineTo(sx, sy + r)
                        lineTo(sx - inner, sy + inner)
                        lineTo(sx - r, sy)
                        lineTo(sx - inner, sy - inner)
                        close()
                    }
                    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = withAlpha(accent, (starBell * intensity * 170f).roundToInt().coerceIn(0, 255))
                        maskFilter = BlurMaskFilter(max(2f, r * 0.28f), BlurMaskFilter.Blur.NORMAL)
                    }
                    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = withAlpha(Color.WHITE, (starBell * intensity * 255f).roundToInt().coerceIn(0, 255))
                    }
                    canvas.save()
                    canvas.rotate(localP * 35f + idx * 18f, sx, sy)
                    canvas.drawPath(path, glowPaint)
                    canvas.drawPath(path, corePaint)
                    canvas.restore()
                }
            }
            VfxEffectType.LIGHT_SWEEP -> {
                val bandW = max(24f, w * 0.22f)
                val xPos = -bandW + (w + bandW * 2f) * easeOutCubic(p)
                val a = (bell * intensity * 135f).roundToInt().coerceIn(0, 255)
                val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        xPos - bandW, 0f, xPos + bandW, h * 0.25f,
                        intArrayOf(
                            withAlpha(accent, 0),
                            withAlpha(Color.WHITE, a),
                            withAlpha(accent, (a * 0.55f).roundToInt()),
                            withAlpha(accent, 0)
                        ),
                        floatArrayOf(0f, 0.45f, 0.62f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.save()
                canvas.skew(-0.22f, 0f)
                canvas.drawRect(xPos - bandW, 0f, xPos + bandW, h, sweepPaint)
                canvas.restore()
            }
            VfxEffectType.FOCUS_RING -> {
                val eased = easeOutCubic(p)
                val r = max(14f, baseR * (0.35f + 0.95f * eased))
                val ringAlpha = ((1f - p) * intensity * 240f).roundToInt().coerceIn(0, 255)
                val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(3f, min(w, h) * 0.011f * (1f - p * 0.45f))
                    color = withAlpha(accent, ringAlpha)
                }
                canvas.drawCircle(cx, cy, r, ringPaint)
                if (p < 0.7f) {
                    val innerR = r * 0.72f
                    val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = max(2f, ringPaint.strokeWidth * 0.5f)
                        color = withAlpha(Color.WHITE, (ringAlpha * 0.7f).roundToInt())
                    }
                    canvas.drawCircle(cx, cy, innerR, innerPaint)
                }
            }
            VfxEffectType.VIGNETTE_PULSE -> {
                val outerR = max(w, h) * 0.72f
                val edgeAlpha = (bell * intensity * 145f).roundToInt().coerceIn(0, 255)
                val grad = android.graphics.RadialGradient(
                    w * 0.5f, h * 0.5f, outerR,
                    intArrayOf(
                        withAlpha(accent, 0),
                        withAlpha(accent, 0),
                        withAlpha(accent, edgeAlpha)
                    ),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = grad }
                canvas.drawRect(0f, 0f, w, h, paint)
            }
            else -> {
                VideoVfxRendererExtras.drawExtraVfx(canvas, w, h, vfx, p, bell, accent, intensity)
            }
        }
    }

    private fun shiftHue(color: Int, deltaDeg: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[0] = (hsv[0] + deltaDeg + 360f) % 360f
        return Color.HSVToColor(Color.alpha(color), hsv)
    }
}
