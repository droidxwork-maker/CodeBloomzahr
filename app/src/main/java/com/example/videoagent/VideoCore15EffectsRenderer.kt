package com.example.videoagent

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure Android Canvas renderers introduced in Video Editing Agent v1.5 core:
 * - Liquid Glass Hero typography with animated diagonal specular shimmer sweep
 * - Torn Paper Cutout collage cards (seeded jagged edges, fiber grain, masking tape, tilted slap)
 * - Stop-Motion 3 fps editorial boil jitter
 * - Artifact-free EVEN_ODD Spotlight cutout dim mask for 2D screen-record tutorials
 * - Touch/Tap ripple rings & sweeping click cursor pointer shapes
 */
object VideoCore15EffectsRenderer {

    /**
     * Deterministic 3 fps stop-motion boil offset so paper/cutout cards feel genuinely handmade.
     */
    fun computeStopMotionBoilOffset(timelineMs: Long, seed: Int): Triple<Float, Float, Float> {
        val frameBucket = floor(timelineMs.coerceAtLeast(0L) / 333.0).toLong()
        val h1 = hashFloat(frameBucket * 31L + seed * 17L)
        val h2 = hashFloat(frameBucket * 47L + seed * 29L + 7L)
        val h3 = hashFloat(frameBucket * 61L + seed * 43L + 13L)
        val dx = (h1 - 0.5f) * 3.8f
        val dy = (h2 - 0.5f) * 3.2f
        val dRot = (h3 - 0.5f) * 1.4f
        return Triple(dx, dy, dRot)
    }

    /**
     * Builds a deterministic jagged torn-paper collage polygon around [rect].
     */
    fun buildTornPaperPath(rect: RectF, seed: Int, roughnessPx: Float): Path {
        val path = Path()
        val seg = max(10f, roughnessPx * 2.2f)
        val amp = roughnessPx.coerceIn(2f, 12f)

        val topSteps = max(4, (rect.width() / seg).roundToInt())
        val sideSteps = max(3, (rect.height() / seg).roundToInt())

        path.moveTo(rect.left, rect.top + (hashFloat(seed.toLong()) - 0.5f) * amp)
        // Top edge (left -> right)
        for (i in 1..topSteps) {
            val t = i.toFloat() / topSteps
            val x = rect.left + rect.width() * t
            val jitter = (hashFloat(seed * 101L + i * 13L) - 0.5f) * amp
            path.lineTo(x, rect.top + jitter)
        }
        // Right edge (top -> bottom)
        for (i in 1..sideSteps) {
            val t = i.toFloat() / sideSteps
            val y = rect.top + rect.height() * t
            val jitter = (hashFloat(seed * 193L + i * 17L) - 0.5f) * amp * 1.3f
            path.lineTo(rect.right + jitter, y)
        }
        // Bottom edge (right -> left)
        for (i in 1..topSteps) {
            val t = i.toFloat() / topSteps
            val x = rect.right - rect.width() * t
            val jitter = (hashFloat(seed * 271L + i * 23L) - 0.5f) * amp
            path.lineTo(x, rect.bottom + jitter)
        }
        // Left edge (bottom -> top)
        for (i in 1 until sideSteps) {
            val t = i.toFloat() / sideSteps
            val y = rect.bottom - rect.height() * t
            val jitter = (hashFloat(seed * 353L + i * 29L) - 0.5f) * amp * 1.3f
            path.lineTo(rect.left + jitter, y)
        }
        path.close()
        return path
    }

    /**
     * Renders torn paper shadow, warm paper fill, subtle horizontal fiber lines, and optional
     * translucent masking tape stickers on top corners.
     */
    fun drawTornPaperCardBackdrop(
        canvas: Canvas,
        rect: RectF,
        paperHex: String,
        accentColor: Int,
        tapeEnabled: Boolean,
        seed: Int,
        alphaInt: Int
    ) {
        val roughness = max(3.2f, min(rect.width(), rect.height()) * 0.032f)
        val path = buildTornPaperPath(rect, seed, roughness)
        val baseColor = runCatching { Color.parseColor(paperHex) }.getOrDefault(Color.rgb(246, 241, 229))

        // Depth drop shadow
        canvas.save()
        canvas.translate(5f, 9f)
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.38f).roundToInt(), 0, 0, 0)
            maskFilter = BlurMaskFilter(max(8f, roughness * 1.8f), BlurMaskFilter.Blur.NORMAL)
        })
        canvas.restore()

        // Main paper fill with subtle warm gradient
        val topTint = lighten(baseColor, 0.08f)
        val botTint = darken(baseColor, 0.07f)
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(withAlpha(topTint, alphaInt), withAlpha(botTint, alphaInt)),
                null, Shader.TileMode.CLAMP
            )
        })

        // Subtle paper fiber grain lines clipped to torn edge
        canvas.save()
        canvas.clipPath(path)
        val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.08f).roundToInt(), 70, 56, 38)
            strokeWidth = 1.4f
        }
        val fiberCount = 12
        for (i in 0 until fiberCount) {
            val fy = rect.top + rect.height() * (i + 0.5f) / fiberCount
            val jitter = (hashFloat(seed * 73L + i * 19L) - 0.5f) * 8f
            canvas.drawLine(rect.left + 4f, fy, rect.right - 4f, fy + jitter, grainPaint)
        }
        // Subtle torn-edge ink highlight
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.0f
            color = Color.argb((alphaInt * 0.25f).roundToInt(), 255, 255, 255)
        })
        canvas.restore()

        if (tapeEnabled) {
            drawMaskingTape(canvas, rect.left + rect.width() * 0.14f, rect.top - roughness * 0.2f, -22f, rect.height() * 0.22f, accentColor, alphaInt)
            drawMaskingTape(canvas, rect.right - rect.width() * 0.14f, rect.top - roughness * 0.15f, 20f, rect.height() * 0.22f, accentColor, alphaInt)
        }
    }

    private fun drawMaskingTape(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        angleDeg: Float,
        tapeH: Float,
        accentColor: Int,
        alphaInt: Int
    ) {
        val tw = max(36f, tapeH * 2.15f)
        val th = max(14f, tapeH * 0.72f)
        canvas.save()
        canvas.rotate(angleDeg, cx, cy)
        val tapeRect = RectF(cx - tw * 0.5f, cy - th * 0.5f, cx + tw * 0.5f, cy + th * 0.5f)
        val tapeColor = lerpColor(Color.rgb(248, 240, 210), accentColor, 0.16f)
        canvas.drawRoundRect(tapeRect, 3f, 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(tapeColor, (alphaInt * 0.68f).roundToInt())
        })
        canvas.drawRoundRect(tapeRect, 3f, 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            color = Color.argb((alphaInt * 0.30f).roundToInt(), 255, 255, 255)
        })
        canvas.restore()
    }

    /**
     * Liquid Glass card backdrop with translucent frosted fill, soft outer glow, Fresnel white rim,
     * and live sweeping diagonal specular shimmer.
     */
    fun drawLiquidGlassCardBackdrop(
        canvas: Canvas,
        rect: RectF,
        cornerRadius: Float,
        accentColor: Int,
        alphaInt: Int,
        timelineMs: Long
    ) {
        // Outer diffused glow
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accentColor, (alphaInt * 0.24f).roundToInt())
            maskFilter = BlurMaskFilter(max(12f, cornerRadius * 0.85f), BlurMaskFilter.Blur.NORMAL)
        })
        // Translucent dark-frosted core for readability
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(
                    Color.argb((alphaInt * 0.44f).roundToInt(), 255, 255, 255),
                    Color.argb((alphaInt * 0.18f).roundToInt(), 20, 28, 44),
                    Color.argb((alphaInt * 0.28f).roundToInt(), Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        })
        // Specular diagonal shimmer sweep
        val phase = ((timelineMs % 2400L) / 2400f).coerceIn(0f, 1f)
        val bandX = rect.left - rect.width() * 0.45f + phase * (rect.width() * 1.9f)
        val clip = Path().apply { addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawRect(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                bandX - rect.width() * 0.18f, rect.top,
                bandX + rect.width() * 0.18f, rect.bottom,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb((alphaInt * 0.46f).roundToInt(), 255, 255, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        })
        canvas.restore()
        // Crisp Fresnel rim
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(2.2f, cornerRadius * 0.12f)
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(
                    Color.argb((alphaInt * 0.88f).roundToInt(), 255, 255, 255),
                    Color.argb((alphaInt * 0.28f).roundToInt(), 255, 255, 255),
                    withAlpha(accentColor, (alphaInt * 0.65f).roundToInt())
                ),
                null,
                Shader.TileMode.CLAMP
            )
        })
    }

    /**
     * Hero Liquid-Glass Kinetic Title (ideal on BEHIND_SUBJECT depth layer: e.g., "GODZILLA").
     * Draws a massive frosted-glass translucent gradient fill, outer ambient glow, animated diagonal
     * specular light shimmer across the letterforms, and crisp white Fresnel rim stroke.
     */
    fun drawLiquidGlassHeroKineticText(
        canvas: Canvas,
        w: Float,
        h: Float,
        item: KineticTextItem,
        timelineMs: Long,
        resolvedStartMs: Long,
        resolvedEndMs: Long,
        typeface: Typeface
    ) {
        val dur = max(1L, resolvedEndMs - resolvedStartMs).toFloat()
        val elapsed = (timelineMs - resolvedStartMs).toFloat().coerceAtLeast(0f)
        val p = (elapsed / dur).coerceIn(0f, 1f)
        val enterDur = min(380f, dur * 0.26f).coerceAtLeast(80f)
        val exitDur = min(340f, dur * 0.24f).coerceAtLeast(80f)
        val enter = easeOutCubic((elapsed / enterDur).coerceIn(0f, 1f))
        val exit = easeOutCubic(((resolvedEndMs - timelineMs).toFloat() / exitDur).coerceIn(0f, 1f))
        val alphaF = min(enter, exit)
        if (alphaF <= 0.02f) return
        val alphaInt = (alphaF * 255f).roundToInt().coerceIn(0, 255)

        val cx = w * item.xFraction
        val cy = h * item.yFraction
        val text = item.text.trim()
        if (text.isEmpty()) return

        val accentCol = runCatching { Color.parseColor(item.accentColorHex) }.getOrDefault(Color.rgb(120, 220, 255))
        val baseCol = runCatching { Color.parseColor(item.primaryColorHex) }.getOrDefault(Color.WHITE)
        val isRtl = SubtitleTimingHelpers.containsRtlScript(text)
        val maxAllowedW = (w * item.maxWidthFraction.coerceIn(0.45f, 0.96f)).roundToInt().coerceAtLeast(160)

        // Size aggressively so hero title reads powerfully even partially behind a speaker's head/shoulders
        var fontSize = max(58f, min(w, h) * 0.165f) * item.fontScale
        val hasExplicitNewline = text.contains('\n')
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = fontSize
        }
        if (!hasExplicitNewline) {
            val singleW = tp.measureText(text).coerceAtLeast(1f)
            if (singleW > maxAllowedW) {
                // Only shrink down to 72% for slightly wide titles; otherwise let StaticLayout wrap cleanly
                val ratio = (maxAllowedW / singleW)
                fontSize *= ratio.coerceAtLeast(0.72f)
                tp.textSize = fontSize
            }
        }
        val layout = buildCenteredBidiLayout(text, tp, maxAllowedW, isRtl)
        val textW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) }?.coerceAtLeast(1f) ?: tp.measureText(text).coerceAtLeast(1f)
        val blockH = layout.height.toFloat().coerceAtLeast(fontSize)
        val scale = 0.88f + 0.12f * enter + (1f - exit) * 0.05f
        val driftY = (1f - enter) * fontSize * 0.22f
        val drawLeft = cx - maxAllowedW * 0.5f
        val drawTop = cy - blockH * 0.5f

        canvas.save()
        canvas.translate(0f, driftY)
        canvas.scale(scale, scale, cx, cy)
        if (abs(item.rotationDegrees) > 0.1f) canvas.rotate(item.rotationDegrees, cx, cy)

        fun drawLayoutWithPaint(paint: TextPaint, dy: Float = 0f) {
            val passLayout = buildCenteredBidiLayout(text, paint, maxAllowedW, isRtl)
            canvas.save()
            canvas.translate(drawLeft, drawTop + dy)
            passLayout.draw(canvas)
            canvas.restore()
        }

        // 1) Soft luminous halo
        drawLayoutWithPaint(TextPaint(tp).apply {
            color = withAlpha(accentCol, (alphaInt * 0.44f).roundToInt())
            maskFilter = BlurMaskFilter(max(12f, fontSize * 0.16f), BlurMaskFilter.Blur.NORMAL)
        })

        // 2) Deep frosted shadow for crisp depth separation from video background
        drawLayoutWithPaint(TextPaint(tp).apply {
            color = Color.argb((alphaInt * 0.46f).roundToInt(), 0, 0, 0)
            maskFilter = BlurMaskFilter(max(8f, fontSize * 0.10f), BlurMaskFilter.Blur.NORMAL)
        }, dy = fontSize * 0.045f)

        // 3) Translucent liquid-glass gradient body (local layout coordinates)
        drawLayoutWithPaint(TextPaint(tp).apply {
            shader = LinearGradient(
                0f, 0f, 0f, blockH,
                intArrayOf(
                    withAlpha(lighten(baseCol, 0.35f), (alphaInt * 0.88f).roundToInt()),
                    withAlpha(accentCol, (alphaInt * 0.52f).roundToInt()),
                    withAlpha(baseCol, (alphaInt * 0.72f).roundToInt())
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // 4) Diagonal moving specular shimmer sweep across the glass letters
        val localCx = maxAllowedW * 0.5f
        val sweepStart = localCx - textW * 0.7f + p * (textW * 1.4f)
        drawLayoutWithPaint(TextPaint(tp).apply {
            shader = LinearGradient(
                sweepStart - textW * 0.22f, 0f,
                sweepStart + textW * 0.22f, blockH,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb((alphaInt * 0.90f).roundToInt(), 255, 255, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // 5) Crisp Fresnel glass rim outline
        drawLayoutWithPaint(TextPaint(tp).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(2.2f, fontSize * 0.028f)
            color = Color.argb((alphaInt * 0.86f).roundToInt(), 255, 255, 255)
        })

        canvas.restore()
    }

    private fun buildCenteredBidiLayout(
        text: String,
        paint: TextPaint,
        maxWidth: Int,
        isRtl: Boolean
    ): StaticLayout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.coerceAtLeast(100))
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setTextDirection(if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR)
        .setLineSpacing(4f, 1.06f)
        .setIncludePad(false)
        .build()

    /**
     * Tilted Torn-Paper Cutout Collage card (exact editorial Vox / MagnatesMedia / Iman Gadzhi style).
     * Supports optional stop-motion 3 fps boil jitter and masking tape stickers.
     */
    fun drawTornPaperCutoutKineticText(
        canvas: Canvas,
        w: Float,
        h: Float,
        item: KineticTextItem,
        timelineMs: Long,
        resolvedStartMs: Long,
        resolvedEndMs: Long,
        typeface: Typeface
    ) {
        val dur = max(1L, resolvedEndMs - resolvedStartMs).toFloat()
        val elapsed = (timelineMs - resolvedStartMs).toFloat().coerceAtLeast(0f)
        val enterDur = min(220f, dur * 0.22f).coerceAtLeast(60f)
        val exitDur = min(240f, dur * 0.22f).coerceAtLeast(60f)
        val enterRaw = (elapsed / enterDur).coerceIn(0f, 1f)
        val exitRaw = ((resolvedEndMs - timelineMs).toFloat() / exitDur).coerceIn(0f, 1f)
        val alphaF = min(easeOutCubic(enterRaw), easeOutCubic(exitRaw))
        if (alphaF <= 0.02f) return
        val alphaInt = (alphaF * 255f).roundToInt().coerceIn(0, 255)

        val cx = w * item.xFraction
        val cy = h * item.yFraction
        val text = item.text.trim()
        if (text.isEmpty()) return
        val isRtl = SubtitleTimingHelpers.containsRtlScript(text)
        val accentCol = runCatching { Color.parseColor(item.accentColorHex) }.getOrDefault(Color.rgb(255, 82, 82))
        val paperLuma = VideoColorHarmony.computeLuminance01(item.paperColorHex)
        val paperIsLight = paperLuma > 0.55f
        val requestedPrimary = runCatching { Color.parseColor(item.primaryColorHex.trim()) }.getOrNull()
        val requestedLuma = if (requestedPrimary != null) VideoColorHarmony.computeLuminance01(item.primaryColorHex) else -1f
        // Honor caller's primaryColorHex when readable against paper; otherwise auto-pick ink with high contrast
        val textCol = if (requestedPrimary != null && abs(requestedLuma - paperLuma) >= 0.32f) {
            requestedPrimary
        } else if (paperIsLight) {
            Color.rgb(24, 22, 20)
        } else {
            Color.WHITE
        }

        val maxAllowedW = (w * item.maxWidthFraction.coerceIn(0.32f, 0.88f)).roundToInt().coerceAtLeast(140)
        var fontSize = max(32f, min(w, h) * 0.058f) * item.fontScale
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = fontSize
            color = withAlpha(textCol, alphaInt)
        }
        if (!text.contains('\n')) {
            val singleW = tp.measureText(text)
            if (singleW > maxAllowedW) {
                val ratio = (maxAllowedW / singleW.coerceAtLeast(1f))
                fontSize *= ratio.coerceAtLeast(0.76f)
                tp.textSize = fontSize
            }
        }
        val layout = buildCenteredBidiLayout(text, tp, maxAllowedW, isRtl)
        val blockW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) }?.coerceAtLeast(fontSize) ?: tp.measureText(text)
        val blockH = layout.height.toFloat().coerceAtLeast(fontSize)
        val padX = fontSize * 0.62f
        val padY = fontSize * 0.36f
        val rect = RectF(
            cx - blockW * 0.5f - padX,
            cy - blockH * 0.5f - padY,
            cx + blockW * 0.5f + padX,
            cy + blockH * 0.5f + padY
        )

        val seed = abs(item.id.hashCode() + text.hashCode())
        val (boilX, boilY, boilRot) = if (item.stopMotionBoil || item.mode == KineticTextMode.STOP_MOTION_BOIL) {
            computeStopMotionBoilOffset(timelineMs, seed)
        } else {
            Triple(0f, 0f, 0f)
        }
        // Crisp paper-slap snap scale on entry
        val slapScale = 1.24f - 0.24f * easeOutBack(enterRaw)
        val baseTilt = if (abs(item.rotationDegrees) > 0.1f) item.rotationDegrees else if (seed % 2 == 0) -4.2f else 3.8f

        canvas.save()
        canvas.translate(boilX, boilY)
        canvas.scale(slapScale, slapScale, cx, cy)
        canvas.rotate(baseTilt + boilRot, cx, cy)

        drawTornPaperCardBackdrop(canvas, rect, item.paperColorHex, accentCol, item.tapeEnabled, seed, alphaInt)

        // Accent marker stripe along bottom edge of card
        val stripeH = max(5f, fontSize * 0.14f)
        val stripeTop = rect.bottom - padY * 0.85f - stripeH * 0.5f
        val stripeRect = RectF(rect.left + padX * 0.55f, stripeTop, rect.right - padX * 0.55f, stripeTop + stripeH)
        canvas.drawRoundRect(stripeRect, stripeH * 0.4f, stripeH * 0.4f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accentCol, (alphaInt * 0.78f).roundToInt())
        })

        canvas.save()
        canvas.translate(cx - maxAllowedW * 0.5f, cy - blockH * 0.5f)
        layout.draw(canvas)
        canvas.restore()
        canvas.restore()
    }

    /**
     * Artifact-free EVEN_ODD spotlight cutout mask: dims the whole screen except a crisp rounded
     * window around [targetRect], optionally framed by a subtle pulsing highlight border.
     */
    fun drawSpotlightCutout(
        canvas: Canvas,
        w: Float,
        h: Float,
        targetRect: NormalizedFaceBox,
        dimAlpha: Float,
        cornerRadiusFraction: Float,
        pulseBorder: Boolean,
        borderHex: String,
        timelineMs: Long,
        startMs: Long,
        endMs: Long
    ) {
        val dur = max(1L, endMs - startMs).toFloat()
        val elapsed = (timelineMs - startMs).toFloat().coerceAtLeast(0f)
        val enter = easeOutCubic((elapsed / min(260f, dur * 0.28f).coerceAtLeast(60f)).coerceIn(0f, 1f))
        val exit = easeOutCubic(((endMs - timelineMs).toFloat() / min(260f, dur * 0.25f).coerceAtLeast(60f)).coerceIn(0f, 1f))
        val env = min(enter, exit)
        if (env <= 0.02f) return

        val pad = min(w, h) * 0.012f
        val hole = RectF(
            (targetRect.left * w - pad).coerceAtLeast(0f),
            (targetRect.top * h - pad).coerceAtLeast(0f),
            (targetRect.right * w + pad).coerceAtMost(w),
            (targetRect.bottom * h + pad).coerceAtMost(h)
        )
        val corner = max(10f, min(w, h) * cornerRadiusFraction.coerceIn(0.005f, 0.22f))

        val dimPath = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(0f, 0f, w, h, Path.Direction.CW)
            addRoundRect(hole, corner, corner, Path.Direction.CW)
        }
        val finalDimAlpha = (dimAlpha.coerceIn(0.15f, 0.85f) * env * 255f).roundToInt().coerceIn(0, 220)
        canvas.drawPath(dimPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(finalDimAlpha, 4, 8, 16)
        })

        if (pulseBorder) {
            val borderCol = runCatching { Color.parseColor(borderHex) }.getOrDefault(Color.rgb(255, 212, 59))
            val pulse = 0.65f + 0.35f * sin(elapsed * 0.009f)
            val strokeW = max(3.5f, min(w, h) * 0.0055f)
            canvas.drawRoundRect(hole, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW * 2.2f
                color = withAlpha(borderCol, (env * pulse * 115f).roundToInt())
                maskFilter = BlurMaskFilter(strokeW * 1.5f, BlurMaskFilter.Blur.NORMAL)
            })
            canvas.drawRoundRect(hole, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW
                color = withAlpha(borderCol, (env * 245f).roundToInt())
            })
        }
    }

    /**
     * Expanding concentric touch-target ripple for mobile screen-record tutorials.
     */
    fun drawTapRippleShape(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radiusBase: Float,
        color: Int,
        alphaInt: Int,
        elapsedMs: Long
    ) {
        val cycle = ((elapsedMs % 950L) / 950f).coerceIn(0f, 1f)
        for (ring in 0..1) {
            val t = (cycle + ring * 0.42f) % 1f
            val r = radiusBase * (0.28f + 0.92f * easeOutCubic(t))
            val ringAlpha = (alphaInt * (1f - t) * 0.92f).roundToInt().coerceIn(0, 255)
            if (ringAlpha <= 4) continue
            canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(3f, radiusBase * 0.11f * (1f - t * 0.55f))
                this.color = withAlpha(color, ringAlpha)
            })
        }
        val pressPulse = if (cycle < 0.25f) 0.78f + 0.22f * (cycle / 0.25f) else 1f
        canvas.drawCircle(cx, cy, radiusBase * 0.26f * pressPulse, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = withAlpha(color, (alphaInt * 0.36f).roundToInt())
        })
        canvas.drawCircle(cx, cy, radiusBase * 0.12f * pressPulse, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.argb((alphaInt * 0.92f).roundToInt(), 255, 255, 255)
        })
    }

    /**
     * Sweeping curved pointer line + crisp arrow/cursor head with click-tap bounce at target.
     */
    fun drawPointerClickArrowShape(
        canvas: Canvas,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        strokeWidth: Float,
        color: Int,
        glowPaint: Paint?,
        drawT: Float,
        elapsedMs: Long,
        alphaInt: Int
    ) {
        val midX = (startX + endX) * 0.5f - (endY - startY) * 0.22f
        val midY = (startY + endY) * 0.5f + (endX - startX) * 0.18f
        val path = Path().apply {
            moveTo(startX, startY)
            quadTo(midX, midY, endX, endY)
        }
        val pm = PathMeasure(path, false)
        val segLen = pm.length * drawT.coerceIn(0f, 1f)
        val seg = Path()
        pm.getSegment(0f, segLen, seg, true)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = Paint.Cap.ROUND
            this.color = withAlpha(color, alphaInt)
        }
        if (glowPaint != null) canvas.drawPath(seg, glowPaint)
        canvas.drawPath(seg, stroke)

        val pos = FloatArray(2)
        val tan = FloatArray(2)
        if (pm.getPosTan(segLen, pos, tan)) {
            val angleDeg = Math.toDegrees(atan2(tan[1].toDouble(), tan[0].toDouble())).toFloat()
            val headSize = max(20f, strokeWidth * 3.4f)
            canvas.save()
            canvas.translate(pos[0], pos[1])
            canvas.rotate(angleDeg)
            val head = Path().apply {
                moveTo(headSize * 0.2f, 0f)
                lineTo(-headSize * 0.9f, -headSize * 0.48f)
                lineTo(-headSize * 0.65f, 0f)
                lineTo(-headSize * 0.9f, headSize * 0.48f)
                close()
            }
            canvas.drawPath(head, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = withAlpha(color, alphaInt)
            })
            canvas.drawPath(head, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                this.strokeWidth = 2f
                this.color = Color.argb((alphaInt * 0.85f).roundToInt(), 255, 255, 255)
            })
            canvas.restore()

            if (drawT >= 0.92f) {
                val clickPhase = ((elapsedMs % 850L) / 850f).coerceIn(0f, 1f)
                val ringR = headSize * (0.45f + 1.05f * easeOutCubic(clickPhase))
                val ringAlpha = (alphaInt * (1f - clickPhase) * 0.9f).roundToInt()
                if (ringAlpha > 4) {
                    canvas.drawCircle(endX, endY, ringR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        this.strokeWidth = max(2.5f, strokeWidth * 0.6f)
                        this.color = withAlpha(color, ringAlpha)
                    })
                }
            }
        }
        // Subtle origin dot
        canvas.drawCircle(startX, startY, strokeWidth * 0.7f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = withAlpha(lighten(color, 0.3f), alphaInt)
        })
    }

    private fun hashFloat(n: Long): Float {
        var x = n xor (n shl 13)
        x = x xor (x shr 17)
        x = x xor (x shl 5)
        val masked = (x and 0xFFFFL).toFloat()
        return masked / 65535f
    }

    private fun easeOutCubic(t: Float): Float {
        val u = 1f - t.coerceIn(0f, 1f)
        return 1f - u * u * u
    }

    private fun easeOutBack(t: Float): Float {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val x = t.coerceIn(0f, 1f) - 1f
        return 1f + c3 * x * x * x + c1 * x * x
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun lerpColor(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * f).roundToInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * f).roundToInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).roundToInt()
        )
    }

    private fun lighten(c: Int, f: Float) = lerpColor(c, Color.WHITE, f)
    private fun darken(c: Int, f: Float) = lerpColor(c, Color.BLACK, f)
}
