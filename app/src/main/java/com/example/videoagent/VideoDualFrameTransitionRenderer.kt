package com.example.videoagent

import android.graphics.Bitmap
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

data class CarouselCardPose(
    val offsetXFrac: Float,
    val offsetYFrac: Float,
    val scale: Float,
    val rotationDeg: Float,
    val alpha: Float,
    val cornerRadiusFrac: Float
)

/**
 * Pure-Kotlin transition phase & orbital geometry math (unit-testable on JVM without Android).
 */
object DualFrameTransitionMath {

    fun easeInOutCubic(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return if (c < 0.5f) 4f * c * c * c else 1f - (-2f * c + 2f).pow(3) / 2f
    }

    fun easeOutBack(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        val c1 = 1.70158f
        val c3 = c1 + 1f
        return 1f + c3 * (c - 1f).pow(3) + c1 * (c - 1f).pow(2)
    }

    /**
     * Smooth 3-stage envelope for framed transitions:
     * 0.00..0.24 -> frame shrinks into studio card (cardWeight 0 -> 1)
     * 0.24..0.76 -> full card choreography (circle carousel / flip / cube / polaroid)
     * 0.76..1.00 -> incoming card expands smoothly back to fullscreen (cardWeight 1 -> 0)
     */
    fun cardShrinkWeight(progress01: Float): Float {
        val p = progress01.coerceIn(0f, 1f)
        return when {
            p < 0.24f -> easeInOutCubic(p / 0.24f)
            p > 0.76f -> 1f - easeInOutCubic((p - 0.76f) / 0.24f)
            else -> 1f
        }
    }

    /**
     * Computes exact orbital progress (0 -> 1) during the central wheel rotation window.
     */
    fun orbitRotationProgress(progress01: Float): Float {
        val p = progress01.coerceIn(0f, 1f)
        return easeInOutCubic(((p - 0.16f) / 0.68f).coerceIn(0f, 1f))
    }

    /**
     * Returns exact circular carousel pose for outgoing (slot = 0) and incoming (slot = 1) cards.
     * Both frames ride the SAME circular arc around a pivot positioned below/behind the viewport.
     */
    fun computeCarouselPose(
        progress01: Float,
        isIncoming: Boolean,
        directionSign: Float // -1f = rotate left (Scene B enters from right), +1f = rotate right
    ): CarouselCardPose {
        val shrinkW = cardShrinkWeight(progress01)
        val spin = orbitRotationProgress(progress01)
        val baseScale = 1f - shrinkW * 0.42f // shrinks from 1.0 -> 0.58 inside rounded card

        // Arc span: 68 degrees keeps both cards readable and side-by-side cleanly during mid-spin
        val maxAngleDeg = 68f
        val angleDeg = if (!isIncoming) {
            spin * maxAngleDeg * directionSign
        } else {
            (spin - 1f) * maxAngleDeg * directionSign
        }
        val rad = angleDeg * (PI.toFloat() / 180f)
        val orbitRadiusX = 1.08f
        val orbitRadiusY = 0.88f

        val offsetX = sin(rad) * orbitRadiusX * shrinkW
        val offsetY = (1f - cos(rad)) * orbitRadiusY * shrinkW
        val cardTilt = angleDeg * 0.34f * shrinkW
        val alpha = (1f - (abs(angleDeg) / 86f).coerceIn(0f, 1f)).pow(0.8f)

        return CarouselCardPose(
            offsetXFrac = offsetX,
            offsetYFrac = offsetY,
            scale = (baseScale * (1f - 0.10f * abs(sin(rad)) * shrinkW)).coerceIn(0.40f, 1.02f),
            rotationDeg = cardTilt,
            alpha = alpha.coerceIn(0f, 1f),
            cornerRadiusFrac = 0.065f * shrinkW
        )
    }

    fun irisRadiusFraction(progress01: Float): Float =
        easeInOutCubic(progress01.coerceIn(0f, 1f)) * 1.15f
}

/**
 * Hardware-independent CPU Canvas renderer for 10 dual-frame scene-morphing transitions
 * with mood-paired cinematic VFX (zero custom GLSL shaders, identical in Preview PNG & Media3 MP4).
 */
object VideoDualFrameTransitionRenderer {

    private val camera3d = Camera()
    private val matrix3d = Matrix()

    fun drawDualFrameTransition(
        canvas: Canvas,
        w: Float,
        h: Float,
        cue: TransitionCueItem,
        pair: TransitionFramePair?,
        timelineMs: Long,
        resolvedAtMs: Long
    ) {
        val half = max(120L, cue.durationMs.toLong() / 2L)
        val start = resolvedAtMs - half
        val end = resolvedAtMs + half
        if (timelineMs !in start..end) return

        val p = ((timelineMs - start).toFloat() / max(1L, end - start).toFloat()).coerceIn(0f, 1f)
        val accent = parseColorSafe(cue.colorHex, Color.rgb(0, 229, 163))
        val secondary = parseColorSafe(cue.secondaryColorHex, Color.rgb(255, 212, 59))

        val outBmp = pair?.outgoingFrame?.takeIf { !it.isRecycled }
        val inBmp = pair?.incomingFrame?.takeIf { !it.isRecycled }
        if (outBmp == null && inBmp == null) {
            // Safe graceful fallback if snapshot decoding failed
            VideoTransitionRenderer.drawTransition(
                canvas, w, h,
                cue.copy(type = TransitionType.SLIDE_WIPE_LEFT),
                timelineMs, resolvedAtMs
            )
            return
        }
        val safeOut = outBmp ?: inBmp!!
        val safeIn = inBmp ?: outBmp!!

        // 1. Studio Backdrop behind framed cards
        drawStudioBackdrop(canvas, w, h, cue, pair?.backdropFrame, accent, secondary, p)

        // 2. Render specific dual-frame choreography
        when (cue.type) {
            TransitionType.CIRCLE_CAROUSEL_LEFT -> drawCircleCarousel(canvas, w, h, safeOut, safeIn, accent, secondary, p, -1f)
            TransitionType.CIRCLE_CAROUSEL_RIGHT -> drawCircleCarousel(canvas, w, h, safeOut, safeIn, accent, secondary, p, 1f)
            TransitionType.CARD_FLIP_3D -> drawCardFlip3D(canvas, w, h, safeOut, safeIn, accent, secondary, p)
            TransitionType.CUBE_ROTATE -> drawCubeRotate(canvas, w, h, safeOut, safeIn, accent, p)
            TransitionType.FILMSTRIP_SLIDE -> drawFilmstripSlide(canvas, w, h, safeOut, safeIn, accent, p)
            TransitionType.SPLIT_CURTAIN -> drawSplitCurtain(canvas, w, h, safeOut, safeIn, accent, secondary, p)
            TransitionType.PORTAL_ZOOM_CARD -> drawPortalZoomCard(canvas, w, h, safeOut, safeIn, accent, secondary, p)
            TransitionType.POLAROID_SWIPE -> drawPolaroidSwipe(canvas, w, h, safeOut, safeIn, accent, p)
            TransitionType.IRIS_CIRCLE_REVEAL -> drawIrisCircleReveal(canvas, w, h, safeOut, safeIn, accent, secondary, p)
            TransitionType.STACK_DECK_SLIDE -> drawStackDeckSlide(canvas, w, h, safeOut, safeIn, accent, p)
            else -> VideoDualFrameTransitionStudio.drawStudioDualTransition(canvas, cue.type, w, h, safeOut, safeIn, accent, p)
        }

        // 3. Optional mood-paired transition VFX (epic shockwave, embers, tech HUD, warm flare, etc.)
        if (cue.pairedFx) {
            drawMoodPairedFx(canvas, w, h, cue.mood, accent, secondary, p)
        }
    }

    private fun drawStudioBackdrop(
        canvas: Canvas,
        w: Float,
        h: Float,
        cue: TransitionCueItem,
        backdropBmp: Bitmap?,
        accent: Int,
        secondary: Int,
        p: Float
    ) {
        val bell = sin(p * PI.toFloat()).coerceIn(0f, 1f)
        when (cue.backdropStyle) {
            TransitionBackdropStyle.DARK_BLUR -> {
                if (backdropBmp != null && !backdropBmp.isRecycled) {
                    canvas.drawBitmap(backdropBmp, null, RectF(0f, 0f, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
                } else {
                    canvas.drawColor(Color.rgb(10, 14, 24))
                }
                val glow = RadialGradient(
                    w * 0.5f, h * 0.5f, max(w, h) * 0.72f,
                    intArrayOf(
                        withAlpha(accent, (58f * bell).roundToInt()),
                        withAlpha(Color.BLACK, 130)
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = glow })
            }
            TransitionBackdropStyle.GRADIENT_GLOW -> {
                canvas.drawColor(Color.rgb(9, 11, 20))
                val grad = RadialGradient(
                    w * (0.35f + 0.30f * p), h * 0.48f, max(w, h) * 0.80f,
                    intArrayOf(
                        withAlpha(accent, (130f * bell).roundToInt()),
                        withAlpha(secondary, (64f * bell).roundToInt()),
                        Color.rgb(7, 9, 16)
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = grad })
            }
            TransitionBackdropStyle.SOLID_DARK -> {
                canvas.drawColor(Color.rgb(7, 9, 14))
            }
        }
    }

    private fun drawCircleCarousel(
        canvas: Canvas,
        w: Float,
        h: Float,
        outBmp: Bitmap,
        inBmp: Bitmap,
        accent: Int,
        secondary: Int,
        p: Float,
        directionSign: Float
    ) {
        val shrinkW = DualFrameTransitionMath.cardShrinkWeight(p)
        // Subtle luminous circular track wheel behind the orbiting cards
        if (shrinkW > 0.05f) {
            val orbitR = max(w, h) * 0.92f
            val pivotY = h * 0.5f + orbitR * 0.95f
            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(2f, min(w, h) * 0.0045f)
                color = withAlpha(accent, (115f * shrinkW).roundToInt())
                pathEffect = DashPathEffect(floatArrayOf(18f, 14f), p * 90f)
            }
            canvas.drawCircle(w * 0.5f, pivotY, orbitR, trackPaint)
            val innerTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1.5f, min(w, h) * 0.0025f)
                color = withAlpha(secondary, (65f * shrinkW).roundToInt())
            }
            canvas.drawCircle(w * 0.5f, pivotY, orbitR * 0.86f, innerTrackPaint)
        }

        val outPose = DualFrameTransitionMath.computeCarouselPose(p, isIncoming = false, directionSign = directionSign)
        val inPose = DualFrameTransitionMath.computeCarouselPose(p, isIncoming = true, directionSign = directionSign)

        // Draw whichever card is further from center first so the arriving/leading card sits cleanly on top
        if (outPose.scale < inPose.scale) {
            drawFramedCard(canvas, w, h, outBmp, outPose, accent)
            drawFramedCard(canvas, w, h, inBmp, inPose, accent)
        } else {
            drawFramedCard(canvas, w, h, inBmp, inPose, accent)
            drawFramedCard(canvas, w, h, outBmp, outPose, accent)
        }
    }

    private fun drawFramedCard(
        canvas: Canvas,
        w: Float,
        h: Float,
        bmp: Bitmap,
        pose: CarouselCardPose,
        accent: Int
    ) {
        if (pose.alpha <= 0.02f) return
        val cardW = w * pose.scale
        val cardH = h * pose.scale
        val cx = w * 0.5f + pose.offsetXFrac * w
        val cy = h * 0.5f + pose.offsetYFrac * h
        val rect = RectF(cx - cardW * 0.5f, cy - cardH * 0.5f, cx + cardW * 0.5f, cy + cardH * 0.5f)
        val radius = min(cardW, cardH) * pose.cornerRadiusFrac

        canvas.save()
        if (abs(pose.rotationDeg) > 0.1f) {
            canvas.rotate(pose.rotationDeg, cx, cy)
        }
        // Soft depth shadow
        if (pose.cornerRadiusFrac > 0.006f) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((120f * pose.alpha).roundToInt(), 0, 0, 0)
            }
            val off = max(6f, min(w, h) * 0.014f)
            canvas.drawRoundRect(
                RectF(rect.left + off * 0.5f, rect.top + off, rect.right + off * 0.5f, rect.bottom + off),
                radius, radius, shadowPaint
            )
        }

        // Clipped video frame
        val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawBitmap(
            bmp, null, rect,
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (pose.alpha * 255f).roundToInt().coerceIn(0, 255)
            }
        )
        canvas.restore()

        // Luminous glass rim around framed card
        if (pose.cornerRadiusFrac > 0.006f) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(2.5f, min(w, h) * 0.0055f)
                color = withAlpha(accent, (215f * pose.alpha).roundToInt())
            }
            canvas.drawRoundRect(rect, radius, radius, borderPaint)
            val innerRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1f, min(w, h) * 0.002f)
                color = Color.argb((150f * pose.alpha).roundToInt(), 255, 255, 255)
            }
            canvas.drawRoundRect(rect, radius, radius, innerRim)
        }
        canvas.restore()
    }

    private fun drawCardFlip3D(
        canvas: Canvas,
        w: Float,
        h: Float,
        outBmp: Bitmap,
        inBmp: Bitmap,
        accent: Int,
        secondary: Int,
        p: Float
    ) {
        val shrinkW = DualFrameTransitionMath.cardShrinkWeight(p)
        val spin = DualFrameTransitionMath.orbitRotationProgress(p)
        val showIncoming = spin >= 0.5f
        val bmp = if (showIncoming) inBmp else outBmp
        val angleDeg = if (!showIncoming) spin * 180f else (spin - 1f) * 180f
        val scale = 1f - shrinkW * 0.24f
        val cardW = w * scale
        val cardH = h * scale
        val cx = w * 0.5f
        val cy = h * 0.5f
        val rect = RectF(cx - cardW * 0.5f, cy - cardH * 0.5f, cx + cardW * 0.5f, cy + cardH * 0.5f)
        val radius = min(cardW, cardH) * (0.055f * shrinkW)

        canvas.save()
        camera3d.save()
        camera3d.setLocation(0f, 0f, -12f)
        camera3d.rotateY(angleDeg)
        camera3d.getMatrix(matrix3d)
        camera3d.restore()
        matrix3d.preTranslate(-cx, -cy)
        matrix3d.postTranslate(cx, cy)
        canvas.concat(matrix3d)

        val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawBitmap(bmp, null, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        // Subtle specular darkening as card faces edge-on
        val shadeAlpha = (abs(sin(angleDeg * PI.toFloat() / 180f)) * 135f).roundToInt().coerceIn(0, 180)
        canvas.drawColor(Color.argb(shadeAlpha, 0, 0, 0))
        canvas.restore()

        if (shrinkW > 0.05f) {
            canvas.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(3f, min(w, h) * 0.006f)
                color = withAlpha(if (showIncoming) accent else secondary, (220f * shrinkW).roundToInt())
            })
        }
        canvas.restore()
    }

    private fun drawCubeRotate(
        canvas: Canvas,
        w: Float,
        h: Float,
        outBmp: Bitmap,
        inBmp: Bitmap,
        accent: Int,
        p: Float
    ) {
        val e = DualFrameTransitionMath.easeInOutCubic(p)
        val shrink = sin(p * PI.toFloat()).coerceIn(0f, 1f) * 0.12f
        val drawH = h * (1f - shrink)
        val top = (h - drawH) * 0.5f
        val splitX = w * (1f - e)

        // Outgoing face compresses smoothly to the left edge
        if (splitX > 2f) {
            val outRect = RectF(0f, top, splitX, top + drawH)
            canvas.drawBitmap(outBmp, null, outRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.drawRect(outRect, Paint().apply { color = Color.argb((e * 170f).roundToInt(), 0, 0, 0) })
        }
        // Incoming face expands smoothly from right edge
        if (w - splitX > 2f) {
            val inRect = RectF(splitX, top, w, top + drawH)
            canvas.drawBitmap(inBmp, null, inRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.drawRect(inRect, Paint().apply { color = Color.argb(((1f - e) * 170f).roundToInt(), 0, 0, 0) })
        }
        // Crisp glowing vertical cube seam
        canvas.drawLine(splitX, top, splitX, top + drawH, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = max(3f, w * 0.006f)
            color = withAlpha(accent, (sin(p * PI.toFloat()) * 240f).roundToInt())
        })
    }

    private fun drawFilmstripSlide(
        canvas: Canvas,
        w: Float,
        h: Float,
        outBmp: Bitmap,
        inBmp: Bitmap,
        accent: Int,
        p: Float
    ) {
        val shrinkW = DualFrameTransitionMath.cardShrinkWeight(p)
        val slide = DualFrameTransitionMath.orbitRotationProgress(p)
        val filmH = h * (1f - shrinkW * 0.28f)
        val top = (h - filmH) * 0.5f
        val gap = w * 0.06f * shrinkW
        val cellW = w * (1f - shrinkW * 0.26f)
        val cellH = filmH * (1f - shrinkW * 0.20f)
        val cellTop = (h - cellH) * 0.5f

        val totalTravel = cellW + gap
        val baseOutX = (w - cellW) * 0.5f - slide * totalTravel
        val baseInX = baseOutX + totalTravel

        // Dark 35mm film strip ribbon
        canvas.drawRect(0f, top, w, top + filmH, Paint().apply { color = Color.rgb(12, 14, 18) })
        // Sprocket perforations along top & bottom edges
        val holeCount = 10
        val holeW = w * 0.042f
        val holeH = (filmH - cellH) * 0.30f
        if (holeH > 4f) {
            val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, (150f * shrinkW).roundToInt()) }
            val scroll = slide * w * 0.7f
            for (i in -2 until holeCount + 2) {
                val hx = (i * (w / holeCount) - (scroll % (w / holeCount)))
                canvas.drawRoundRect(RectF(hx, top + holeH * 0.5f, hx + holeW, top + holeH * 1.5f), 4f, 4f, holePaint)
                canvas.drawRoundRect(RectF(hx, top + filmH - holeH * 1.5f, hx + holeW, top + filmH - holeH * 0.5f), 4f, 4f, holePaint)
            }
        }

        val rad = min(cellW, cellH) * 0.03f * shrinkW
        listOf(baseOutX to outBmp, baseInX to inBmp).forEach { (lx, bmp) ->
            val r = RectF(lx, cellTop, lx + cellW, cellTop + cellH)
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) })
            canvas.drawBitmap(bmp, null, r, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
            canvas.drawRoundRect(r, rad, rad, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                color = withAlpha(Color.WHITE, (130f * shrinkW).roundToInt())
            })
        }
    }

    private fun drawSplitCurtain(
        canvas: Canvas,
        w: Float,
        h: Float,
        outBmp: Bitmap,
        inBmp: Bitmap,
        accent: Int,
        secondary: Int,
        p: Float
    ) {
        val e = DualFrameTransitionMath.easeInOutCubic(p)
        val inScale = 0.86f + 0.14f * e
        val inW = w * inScale
        val inH = h * inScale
        val inRect = RectF((w - inW) * 0.5f, (h - inH) * 0.5f, (w + inW) * 0.5f, (h + inH) * 0.5f)
        canvas.drawBitmap(inBmp, null, inRect, Paint(Paint.FILTER_BITMAP_FLAG))

        val offset = w * 0.52f * e
        // Left door half
        canvas.save()
        canvas.clipRect(0f, 0f, (w * 0.5f - offset).coerceAtLeast(0f), h)
        canvas.drawBitmap(outBmp, null, RectF(-offset, 0f, w - offset, h), Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
        // Right door half
        canvas.save()
        canvas.clipRect((w * 0.5f + offset).coerceAtMost(w), 0f, w, h)
        canvas.drawBitmap(outBmp, null, RectF(offset, 0f, w + offset, h), Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.restore()

        val seamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = max(3f, w * 0.005f)
            color = withAlpha(if (p < 0.5f) accent else secondary, ((1f - e * 0.7f) * 230f).roundToInt())
        }
        canvas.drawLine(w * 0.5f - offset, 0f, w * 0.5f - offset, h, seamPaint)
        canvas.drawLine(w * 0.5f + offset, 0f, w * 0.5f + offset, h, seamPaint)
    }

    private fun drawPortalZoomCard(
        canvas: Canvas,
        w: Float,
        h: Float,
        outBmp: Bitmap,
        inBmp: Bitmap,
        accent: Int,
        secondary: Int,
        p: Float
    ) {
        val e = DualFrameTransitionMath.easeInOutCubic(p)
        // Outgoing frame shrinks back & dims inside a rounded card
        val outScale = 1f - 0.36f * e
        drawFramedCard(
            canvas, w, h, outBmp,
            CarouselCardPose(0f, 0f, outScale, 0f, (1f - e * 0.85f).coerceIn(0f, 1f), 0.06f * e),
            secondary
        )
        // Incoming frame bursts out from center portal card
        val inScale = 0.24f + 0.76f * e
        drawFramedCard(
            canvas, w, h, inBmp,
            CarouselCardPose(0f, 0f, inScale, 0f, (e * 1.35f).coerceIn(0f, 1f), 0.09f * (1f - e)),
            accent
        )
    }

    private fun drawPolaroidSwipe(
        canvas: Canvas,
        w: Float,
        h: Float,
        outBmp: Bitmap,
        inBmp: Bitmap,
        accent: Int,
        p: Float
    ) {
        val e = DualFrameTransitionMath.easeInOutCubic(p)
        // Incoming settles smoothly from slight zoom
        val inScale = 0.90f + 0.10f * DualFrameTransitionMath.easeOutBack(p.coerceIn(0f, 1f))
        val inW = w * inScale
        val inH = h * inScale
        canvas.drawBitmap(
            inBmp, null,
            RectF((w - inW) * 0.5f, (h - inH) * 0.5f, (w + inW) * 0.5f, (h + inH) * 0.5f),
            Paint(Paint.FILTER_BITMAP_FLAG)
        )

        // Outgoing Polaroid card snaps, tilts, and tosses off upper-right
        val shrink = min(1f, p / 0.28f)
        val toss = ((p - 0.22f) / 0.78f).coerceIn(0f, 1f)
        val scale = 1f - shrink * 0.34f
        val cw = w * scale
        val ch = h * scale
        val pad = min(cw, ch) * 0.055f * shrink
        val bottomPad = pad * 2.4f
        val cx = w * 0.5f + toss * toss * w * 1.25f
        val cy = h * 0.5f - sin(toss * PI.toFloat()) * h * 0.14f
        val rot = -8f * shrink + 34f * toss

        canvas.save()
        canvas.rotate(rot, cx, cy)
        val frameRect = RectF(cx - cw * 0.5f - pad, cy - ch * 0.5f - pad, cx + cw * 0.5f + pad, cy + ch * 0.5f + bottomPad)
        canvas.drawRoundRect(
            RectF(frameRect.left + 8f, frameRect.top + 12f, frameRect.right + 8f, frameRect.bottom + 12f),
            10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(((1f - toss) * 145f).roundToInt(), 0, 0, 0) }
        )
        canvas.drawRoundRect(frameRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(248, 248, 250) })
        canvas.drawBitmap(outBmp, null, RectF(cx - cw * 0.5f, cy - ch * 0.5f, cx + cw * 0.5f, cy + ch * 0.5f), Paint(Paint.FILTER_BITMAP_FLAG))
        if (shrink > 0.15f) {
            canvas.drawLine(frameRect.left + pad, frameRect.bottom - bottomPad * 0.45f, frameRect.left + cw * 0.35f, frameRect.bottom - bottomPad * 0.45f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = 6f
                strokeCap = Paint.Cap.ROUND
                color = withAlpha(accent, (190f * shrink).roundToInt())
            })
        }
        canvas.restore()
    }

    private fun drawIrisCircleReveal(
        canvas: Canvas,
        w: Float,
        h: Float,
        outBmp: Bitmap,
        inBmp: Bitmap,
        accent: Int,
        secondary: Int,
        p: Float
    ) {
        canvas.drawBitmap(outBmp, null, RectF(0f, 0f, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        val cx = w * 0.5f
        val cy = h * 0.5f
        val maxR = kotlin.math.hypot(w.toDouble(), h.toDouble()).toFloat() * 0.52f
        val r = (DualFrameTransitionMath.irisRadiusFraction(p) * maxR).coerceAtLeast(2f)

        canvas.save()
        canvas.clipPath(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) })
        canvas.drawBitmap(inBmp, null, RectF(0f, 0f, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.restore()

        val haloAlpha = (sin(p * PI.toFloat()) * 235f).roundToInt()
        canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(4f, min(w, h) * 0.012f)
            color = withAlpha(accent, haloAlpha)
        })
        canvas.drawCircle(cx, cy, r + max(5f, min(w, h) * 0.012f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = withAlpha(secondary, (haloAlpha * 0.65f).roundToInt())
        })
    }

    private fun drawStackDeckSlide(
        canvas: Canvas,
        w: Float,
        h: Float,
        outBmp: Bitmap,
        inBmp: Bitmap,
        accent: Int,
        p: Float
    ) {
        val e = DualFrameTransitionMath.easeInOutCubic(p)
        // Outgoing shrinks slightly into deck behind incoming card
        val outScale = 1f - 0.16f * e
        val outAlpha = 1f - 0.48f * e
        drawFramedCard(canvas, w, h, outBmp, CarouselCardPose(-0.08f * e, 0f, outScale, -2.5f * e, outAlpha, 0.04f * e), Color.WHITE)
        // Incoming slides smoothly from right across the top
        val inX = (1f - e) * 1.05f
        val inScale = 0.92f + 0.08f * e
        drawFramedCard(canvas, w, h, inBmp, CarouselCardPose(inX, 0f, inScale, 0f, 1f, 0.045f * (1f - e)), accent)
    }

    private fun drawMoodPairedFx(
        canvas: Canvas,
        w: Float,
        h: Float,
        mood: TransitionMood,
        accent: Int,
        secondary: Int,
        p: Float
    ) {
        val bell = sin(p * PI.toFloat()).coerceIn(0f, 1f)
        val cx = w * 0.5f
        val cy = h * 0.5f
        when (mood) {
            TransitionMood.EPIC -> {
                // Expanding shockwave ring + subtle white flash crest + ember sparks
                val ringR = min(w, h) * (0.15f + p * 0.72f)
                canvas.drawCircle(cx, cy, ringR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(4f, min(w, h) * 0.020f * bell)
                    color = withAlpha(secondary, (bell * 215f).roundToInt())
                })
                val flash = (bell * bell * bell * 115f).roundToInt()
                if (flash > 4) canvas.drawColor(Color.argb(flash, 255, 244, 214))
            }
            TransitionMood.ENERGETIC -> {
                // Fast diagonal speed streaks around frame perimeter
                val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    strokeWidth = max(3f, min(w, h) * 0.008f)
                    strokeCap = Paint.Cap.ROUND
                    color = withAlpha(accent, (bell * 185f).roundToInt())
                }
                for (i in 0 until 10) {
                    val ang = i * (PI.toFloat() * 2f / 10f) + p * 0.8f
                    val r0 = min(w, h) * (0.42f + 0.08f * (i % 2))
                    val r1 = r0 + min(w, h) * (0.18f * bell)
                    canvas.drawLine(
                        cx + cos(ang) * r0, cy + sin(ang) * r0,
                        cx + cos(ang) * r1, cy + sin(ang) * r1,
                        streakPaint
                    )
                }
            }
            TransitionMood.TECH -> {
                // Crisp corner HUD brackets pulsing around viewport
                val m = min(w, h) * 0.06f
                val bl = min(w, h) * 0.08f
                val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(3f, min(w, h) * 0.006f)
                    color = withAlpha(accent, (bell * 230f).roundToInt())
                }
                canvas.drawLines(
                    floatArrayOf(
                        m, m, m + bl, m, m, m, m, m + bl,
                        w - m, m, w - m - bl, m, w - m, m, w - m, m + bl,
                        m, h - m, m + bl, h - m, m, h - m, m, h - m - bl,
                        w - m, h - m, w - m - bl, h - m, w - m, h - m, w - m, h - m - bl
                    ),
                    bp
                )
            }
            TransitionMood.CINEMATIC -> {
                // Warm anamorphic horizontal lens flare sweep
                val fy = h * 0.50f
                val flareH = h * 0.09f * bell
                if (flareH > 1f) {
                    val flareGrad = LinearGradient(
                        0f, fy, w, fy,
                        intArrayOf(
                            withAlpha(secondary, 0),
                            withAlpha(secondary, (bell * 125f).roundToInt()),
                            withAlpha(Color.WHITE, (bell * 145f).roundToInt()),
                            withAlpha(secondary, (bell * 125f).roundToInt()),
                            withAlpha(secondary, 0)
                        ),
                        floatArrayOf(0f, 0.35f, 0.5f, 0.65f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(0f, fy - flareH, w, fy + flareH, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = flareGrad })
                }
            }
            TransitionMood.COMEDY -> {
                val popR = min(w, h) * (0.28f + 0.14f * sin(p * PI.toFloat()))
                val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    strokeWidth = max(4f, min(w, h) * 0.011f)
                    strokeCap = Paint.Cap.ROUND
                    color = withAlpha(secondary, (bell * 210f).roundToInt())
                }
                for (i in 0 until 8) {
                    val ang = i * (PI.toFloat() * 0.25f) + 0.2f
                    canvas.drawLine(
                        cx + cos(ang) * popR, cy + sin(ang) * popR,
                        cx + cos(ang) * (popR + min(w, h) * 0.08f * bell), cy + sin(ang) * (popR + min(w, h) * 0.08f * bell),
                        tickPaint
                    )
                }
            }
            TransitionMood.CLEAN -> {
                // Restrained subtle luminous edge shimmer
                val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(3f, min(w, h) * 0.006f)
                    color = withAlpha(accent, (bell * 95f).roundToInt())
                }
                canvas.drawRect(2f, 2f, w - 2f, h - 2f, edge)
            }
        }
    }

    private fun parseColorSafe(hex: String, fallback: Int): Int =
        runCatching { Color.parseColor(hex.trim()) }.getOrDefault(fallback)

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
