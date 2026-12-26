package com.example.videoagent

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure JVM-testable geometry helper for distortion-free CENTER_CROP & FIT_CENTER image framing.
 */
data class NormalizedRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

object VideoImageFrameRenderer {

    /**
     * Computes exact pixel source crop rectangle inside (bmpW x bmpH) to fill (dstW x dstH)
     * without stretching (CENTER_CROP).
     */
    fun computeCenterCropSourceRect(
        bmpW: Int,
        bmpH: Int,
        dstW: Float,
        dstH: Float
    ): NormalizedRect {
        if (bmpW <= 0 || bmpH <= 0 || dstW <= 0f || dstH <= 0f) {
            return NormalizedRect(0f, 0f, bmpW.toFloat(), bmpH.toFloat())
        }
        val bmpAspect = bmpW.toFloat() / bmpH.toFloat()
        val dstAspect = dstW / dstH
        return if (bmpAspect > dstAspect) {
            // Source is wider than target frame -> crop left & right evenly
            val cropW = bmpH * dstAspect
            val left = (bmpW - cropW) * 0.5f
            NormalizedRect(left, 0f, left + cropW, bmpH.toFloat())
        } else {
            // Source is taller than target frame -> crop top & bottom evenly (slight upper bias for portraits)
            val cropH = bmpW / dstAspect
            val top = ((bmpH - cropH) * 0.35f).coerceIn(0f, max(0f, bmpH - cropH))
            NormalizedRect(0f, top, bmpW.toFloat(), top + cropH)
        }
    }

    /**
     * Computes exact target sub-rect to fit (bmpW x bmpH) entirely inside (innerLeft..innerRight, innerTop..innerBottom)
     * without cropping (FIT_CENTER — ideal for transparent brand logos inside rounded squircle badges).
     */
    fun computeFitCenterDestRect(
        bmpW: Int,
        bmpH: Int,
        innerLeft: Float,
        innerTop: Float,
        innerRight: Float,
        innerBottom: Float
    ): NormalizedRect {
        val availW = max(1f, innerRight - innerLeft)
        val availH = max(1f, innerBottom - innerTop)
        if (bmpW <= 0 || bmpH <= 0) {
            return NormalizedRect(innerLeft, innerTop, innerRight, innerBottom)
        }
        val scale = min(availW / bmpW.toFloat(), availH / bmpH.toFloat())
        val fitW = bmpW * scale
        val fitH = bmpH * scale
        val l = innerLeft + (availW - fitW) * 0.5f
        val t = innerTop + (availH - fitH) * 0.5f
        return NormalizedRect(l, t, l + fitW, t + fitH)
    }

    /**
     * Renders an ImageOverlayItem with full frame presets:
     * ORIGINAL, PORTRAIT_4_5, PORTRAIT_3_4, STORY_9_16, SQUARE_1_1, LANDSCAPE_16_9,
     * CIRCLE, ICON_BADGE (rounded squircle tile with padding & FIT_CENTER), and POLAROID (with caption).
     */
    fun drawFramedImage(
        canvas: Canvas,
        canvasW: Float,
        canvasH: Float,
        bmp: Bitmap,
        item: ImageOverlayItem,
        pose: InterpolatedOverlayPose,
        anim: VideoGraphicsRenderer.AnimTransform,
        progress01: Float,
        typeface: Typeface = Typeface.DEFAULT_BOLD
    ) {
        val framePreset = item.effectiveFramePreset
        val isCircle = framePreset == ImageFramePreset.CIRCLE
        val isPolaroid = framePreset == ImageFramePreset.POLAROID
        val isIconBadge = framePreset == ImageFramePreset.ICON_BADGE

        val targetW = canvasW * item.widthFraction
        val targetAspectHOverW = when (framePreset) {
            ImageFramePreset.ORIGINAL -> bmp.height.toFloat() / bmp.width.coerceAtLeast(1).toFloat()
            ImageFramePreset.POLAROID -> 1.18f
            else -> 1f / (framePreset.targetAspectRatio ?: 1f)
        }
        val targetH = targetW * targetAspectHOverW
        val cx = canvasW * pose.xFraction + anim.translateX * canvasW
        val cy = canvasH * pose.yFraction + anim.translateY * canvasH
        val drawW = targetW * anim.scale * pose.scale
        val drawH = targetH * anim.scale * pose.scale

        val alphaInt = (pose.opacity * anim.alpha * 255f).roundToInt().coerceIn(0, 255)
        if (alphaInt <= 2) return

        val outerRect = RectF(cx - drawW * 0.5f, cy - drawH * 0.5f, cx + drawW * 0.5f, cy + drawH * 0.5f)
        val radius = when {
            isCircle -> min(drawW, drawH) * 0.5f
            isPolaroid -> max(6f, min(drawW, drawH) * 0.032f)
            isIconBadge -> max(10f, min(drawW, drawH) * item.cornerRadiusFraction.coerceIn(0.14f, 0.36f))
            else -> max(0f, min(drawW, drawH) * item.cornerRadiusFraction)
        }

        val borderW = if (item.borderHex.isNotBlank() && item.borderWidthFraction > 0f) {
            max(2f, min(canvasW, canvasH) * item.borderWidthFraction)
        } else 0f
        val borderColor = if (borderW > 0f) {
            runCatching { Color.parseColor(item.borderHex.trim()) }.getOrDefault(Color.WHITE)
        } else Color.TRANSPARENT

        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = alphaInt
        }

        canvas.save()
        if (abs(pose.rotationDegrees) > 0.1f) canvas.rotate(pose.rotationDegrees, cx, cy)

        // 1. Soft shadow
        if (item.shadowEnabled) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alphaInt * 0.34f).roundToInt().coerceIn(0, 255), 0, 0, 0)
                maskFilter = BlurMaskFilter(max(6f, min(drawW, drawH) * 0.045f), BlurMaskFilter.Blur.NORMAL)
            }
            val offX = max(3f, drawW * 0.015f)
            val offY = max(6f, drawH * 0.025f)
            if (isCircle) {
                canvas.drawCircle(cx + offX, cy + offY, min(drawW, drawH) * 0.5f, shadowPaint)
            } else {
                canvas.drawRoundRect(
                    RectF(outerRect.left + offX, outerRect.top + offY, outerRect.right + offX, outerRect.bottom + offY),
                    radius, radius, shadowPaint
                )
            }
        }

        // 2. Frame backdrop for ICON_BADGE / POLAROID / explicit frameColorHex
        val defaultBg = when {
            isPolaroid -> Color.rgb(250, 248, 243)
            isIconBadge -> Color.WHITE
            else -> Color.TRANSPARENT
        }
        val parsedBg = if (item.frameColorHex.isNotBlank()) {
            runCatching { Color.parseColor(item.frameColorHex.trim()) }.getOrDefault(defaultBg)
        } else defaultBg

        if (Color.alpha(parsedBg) > 0) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(
                    (alphaInt * (Color.alpha(parsedBg) / 255f)).roundToInt(),
                    Color.red(parsedBg), Color.green(parsedBg), Color.blue(parsedBg)
                )
            }
            if (isCircle) {
                canvas.drawCircle(cx, cy, min(drawW, drawH) * 0.5f, bgPaint)
            } else {
                canvas.drawRoundRect(outerRect, radius, radius, bgPaint)
            }
        }

        // 3. Inner photo box (handles POLAROID bottom chin & ICON_BADGE inner breathing pad)
        val innerRect = when {
            isPolaroid -> {
                val pad = drawW * 0.06f
                val bottomChin = drawH * 0.18f
                RectF(outerRect.left + pad, outerRect.top + pad, outerRect.right - pad, outerRect.bottom - bottomChin)
            }
            item.paddingFraction > 0f -> {
                val pad = min(drawW, drawH) * item.paddingFraction.coerceIn(0f, 0.35f)
                RectF(outerRect.left + pad, outerRect.top + pad, outerRect.right - pad, outerRect.bottom - pad)
            }
            else -> outerRect
        }
        val innerRadius = if (isPolaroid) max(3f, radius * 0.55f) else max(0f, radius - min(drawW, drawH) * item.paddingFraction)

        // 4. Clip & draw bitmap using CENTER_CROP or FIT_CENTER (+ optional Ken Burns)
        canvas.save()
        if (isCircle) {
            canvas.clipPath(Path().apply { addCircle(cx, cy, min(innerRect.width(), innerRect.height()) * 0.5f, Path.Direction.CW) })
        } else if (innerRadius > 1f) {
            canvas.clipPath(Path().apply { addRoundRect(innerRect, innerRadius, innerRadius, Path.Direction.CW) })
        }

        if (item.fitMode == ImageFitMode.FIT_CENTER || isIconBadge) {
            val fit = computeFitCenterDestRect(
                bmpW = bmp.width,
                bmpH = bmp.height,
                innerLeft = innerRect.left,
                innerTop = innerRect.top,
                innerRight = innerRect.right,
                innerBottom = innerRect.bottom
            )
            canvas.drawBitmap(bmp, null, RectF(fit.left, fit.top, fit.right, fit.bottom), imgPaint)
        } else {
            val crop = computeCenterCropSourceRect(bmp.width, bmp.height, innerRect.width(), innerRect.height())
            val srcRect = Rect(
                crop.left.roundToInt().coerceIn(0, bmp.width - 1),
                crop.top.roundToInt().coerceIn(0, bmp.height - 1),
                crop.right.roundToInt().coerceIn(1, bmp.width),
                crop.bottom.roundToInt().coerceIn(1, bmp.height)
            )
            if (item.kenBurnsEnabled) {
                val kbScale = 1f + 0.09f * progress01
                val driftX = (progress01 - 0.5f) * innerRect.width() * 0.04f
                val kCx = innerRect.centerX() + driftX
                val kCy = innerRect.centerY()
                val kW = innerRect.width() * kbScale
                val kH = innerRect.height() * kbScale
                canvas.drawBitmap(bmp, srcRect, RectF(kCx - kW * 0.5f, kCy - kH * 0.5f, kCx + kW * 0.5f, kCy + kH * 0.5f), imgPaint)
            } else {
                canvas.drawBitmap(bmp, srcRect, innerRect, imgPaint)
            }
        }
        canvas.restore()

        // 5. Polaroid bottom caption label (if provided)
        if (isPolaroid && item.label.isNotBlank()) {
            val capPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(alphaInt, 28, 28, 32)
                textSize = max(16f, drawW * 0.082f)
                this.typeface = typeface
                textAlign = Paint.Align.CENTER
            }
            val chinCenterY = (innerRect.bottom + outerRect.bottom) * 0.5f
            val fm = capPaint.fontMetrics
            val safeLabel = if (item.label.length > 26) item.label.take(25) + "…" else item.label
            canvas.drawText(safeLabel, outerRect.centerX(), chinCenterY - (fm.ascent + fm.descent) * 0.5f, capPaint)
        }

        // 6. Crisp outer border ring
        if (borderW > 0f) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = borderW
                color = Color.argb(
                    (alphaInt * (Color.alpha(borderColor) / 255f)).roundToInt(),
                    Color.red(borderColor), Color.green(borderColor), Color.blue(borderColor)
                )
            }
            if (isCircle) {
                canvas.drawCircle(cx, cy, min(drawW, drawH) * 0.5f - borderW * 0.5f, borderPaint)
            } else {
                canvas.drawRoundRect(outerRect, radius, radius, borderPaint)
            }
        }

        canvas.restore()
    }
}
