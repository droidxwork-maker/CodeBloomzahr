package com.example.videoagent

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 5 new dual-frame transitions extending TransitionType from 20 to 25:
 * TORN_PAPER_RIP, SHUTTER_BLINDS, GLITCH_SLICE, WHIP_ZOOM_SPIN, LUMA_INK_WIPE
 */
object VideoDualFrameTransitionStudio {

    fun drawStudioDualTransition(
        canvas: Canvas,
        type: TransitionType,
        w: Float,
        h: Float,
        outBmp: Bitmap,
        inBmp: Bitmap,
        accent: Int,
        p: Float
    ): Boolean {
        val eased = DualFrameTransitionMath.easeInOutCubic(p)
        val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val full = RectF(0f, 0f, w, h)

        when (type) {
            TransitionType.TORN_PAPER_RIP -> {
                // Scene B underneath, Scene A tears open from center with jagged paper edge
                canvas.drawBitmap(inBmp, null, full, bmpPaint)
                val split = eased * (w * 0.62f)
                val teeth = 16
                val stepY = h / teeth
                val leftHalf = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w * 0.5f - split, 0f)
                    for (i in 1..teeth) {
                        val jag = if (i % 2 == 0) -w * 0.025f else w * 0.028f
                        lineTo(w * 0.5f - split + jag, i * stepY)
                    }
                    lineTo(0f, h)
                    close()
                }
                val rightHalf = Path().apply {
                    moveTo(w, 0f)
                    lineTo(w * 0.5f + split, 0f)
                    for (i in 1..teeth) {
                        val jag = if (i % 2 == 0) w * 0.025f else -w * 0.028f
                        lineTo(w * 0.5f + split + jag, i * stepY)
                    }
                    lineTo(w, h)
                    close()
                }
                val paperEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(6f, w * 0.012f)
                    color = Color.rgb(246, 241, 229)
                }
                canvas.save(); canvas.clipPath(leftHalf); canvas.drawBitmap(outBmp, null, full, bmpPaint); canvas.restore()
                canvas.drawPath(leftHalf, paperEdge)
                canvas.save(); canvas.clipPath(rightHalf); canvas.drawBitmap(outBmp, null, full, bmpPaint); canvas.restore()
                canvas.drawPath(rightHalf, paperEdge)
                return true
            }

            TransitionType.SHUTTER_BLINDS -> {
                canvas.drawBitmap(outBmp, null, full, bmpPaint)
                val bands = 8
                val bandH = h / bands
                for (i in 0 until bands) {
                    val stagger = ((eased * 1.35f) - (i * 0.045f)).coerceIn(0f, 1f)
                    if (stagger <= 0.01f) continue
                    val top = i * bandH
                    val sliceH = bandH * stagger
                    val srcTop = (i * (inBmp.height / bands.toFloat())).roundToInt().coerceIn(0, inBmp.height - 1)
                    val srcBot = ((i + stagger) * (inBmp.height / bands.toFloat())).roundToInt().coerceIn(srcTop + 1, inBmp.height)
                    canvas.drawBitmap(
                        inBmp,
                        Rect(0, srcTop, inBmp.width, srcBot),
                        RectF(0f, top, w, top + sliceH),
                        bmpPaint
                    )
                    if (stagger < 0.98f) {
                        canvas.drawRect(0f, top + sliceH - 2f, w, top + sliceH + 2f, Paint().apply {
                            color = Color.argb(180, Color.red(accent), Color.green(accent), Color.blue(accent))
                        })
                    }
                }
                return true
            }

            TransitionType.GLITCH_SLICE -> {
                val base = if (p < 0.5f) outBmp else inBmp
                val alt = if (p < 0.5f) inBmp else outBmp
                canvas.drawBitmap(base, null, full, bmpPaint)
                val slices = 12
                val sliceH = h / slices
                val bell = sin(p * Math.PI.toFloat()).coerceIn(0f, 1f)
                for (i in 0 until slices) {
                    if ((i + (p * 10).toInt()) % 2 == 0) continue
                    val top = i * sliceH
                    val offset = ((if (i % 3 == 0) 1f else -1f) * w * 0.14f * bell)
                    val srcTop = ((i.toFloat() / slices) * alt.height).roundToInt().coerceIn(0, alt.height - 1)
                    val srcBot = (((i + 1f) / slices) * alt.height).roundToInt().coerceIn(srcTop + 1, alt.height)
                    canvas.drawBitmap(
                        alt,
                        Rect(0, srcTop, alt.width, srcBot),
                        RectF(offset, top, offset + w, top + sliceH),
                        bmpPaint
                    )
                }
                return true
            }

            TransitionType.WHIP_ZOOM_SPIN -> {
                val bmp = if (p < 0.5f) outBmp else inBmp
                val local = if (p < 0.5f) p * 2f else (1f - p) * 2f
                val scale = 1f + 0.55f * local
                val rot = (if (p < 0.5f) 1f else -1f) * 26f * local
                canvas.save()
                canvas.translate(w * 0.5f, h * 0.5f)
                canvas.rotate(rot)
                canvas.scale(scale, scale)
                canvas.drawBitmap(bmp, null, RectF(-w * 0.5f, -h * 0.5f, w * 0.5f, h * 0.5f), bmpPaint)
                canvas.restore()
                val flashA = (sin(p * Math.PI.toFloat()) * 110f).roundToInt().coerceIn(0, 140)
                if (flashA > 4) {
                    canvas.drawColor(Color.argb(flashA, Color.red(accent), Color.green(accent), Color.blue(accent)))
                }
                return true
            }

            TransitionType.LUMA_INK_WIPE -> {
                canvas.drawBitmap(outBmp, null, full, bmpPaint)
                val r = max(w, h) * 1.45f * eased
                val blob = Path().apply {
                    addCircle(w * 0.12f, h * 0.18f, r * 0.85f, Path.Direction.CW)
                    addCircle(w * 0.52f, h * 0.48f, r * 0.92f, Path.Direction.CW)
                    addCircle(w * 0.88f, h * 0.82f, r * 0.78f, Path.Direction.CW)
                }
                canvas.save()
                canvas.clipPath(blob)
                canvas.drawBitmap(inBmp, null, full, bmpPaint)
                canvas.restore()
                return true
            }

            else -> return false
        }
    }
}
