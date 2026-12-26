package com.example.videoagent

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 6 studio Draw-On annotation shapes + 4 advanced Kinetic Text modes:
 * Shapes: SWIPE_GESTURE, DOUBLE_TAP_HEART, MAGNIFIER_LOUPE, HAND_DRAWN_STAR, STEP_CONNECTOR, BRACKET_CURLY
 * Kinetic: TYPEWRITER_CURSOR, TRACKING_EXPAND, GRADIENT_SWEEP, DUAL_LANG_STACK
 */
object VideoMotionShapesStudio {

    fun drawStudioShape(
        canvas: Canvas,
        type: DrawOnShapeType,
        cx: Float,
        cy: Float,
        halfW: Float,
        halfH: Float,
        targetX: Float,
        targetY: Float,
        strokePaint: Paint,
        glowPaint: Paint?,
        color: Int,
        drawT: Float,
        alphaInt: Int,
        elapsedMs: Long
    ): Boolean {
        when (type) {
            DrawOnShapeType.SWIPE_GESTURE -> {
                val p = Path().apply {
                    moveTo(cx - halfW * 0.85f, cy)
                    lineTo(cx + halfW * 0.85f, cy)
                }
                drawPartial(canvas, p, drawT, strokePaint, glowPaint)
                val tipX = (cx - halfW * 0.85f) + (halfW * 1.7f) * drawT
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    this.color = Color.argb((alphaInt * 0.88f).roundToInt(), 255, 255, 255)
                }
                canvas.drawCircle(tipX, cy, max(9f, min(halfW, halfH) * 0.22f), ring)
                canvas.drawCircle(tipX, cy, max(16f, min(halfW, halfH) * 0.36f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2.5f, strokePaint.strokeWidth * 0.55f)
                    this.color = withAlpha(color, (alphaInt * 0.72f).roundToInt())
                })
                return true
            }

            DrawOnShapeType.DOUBLE_TAP_HEART -> {
                val r = min(halfW, halfH) * 0.85f
                val pulse = 1f + 0.14f * kotlin.math.abs(sin(elapsedMs / 180f))
                val heart = Path().apply {
                    moveTo(cx, cy + r * 0.65f)
                    cubicTo(cx - r * 1.15f, cy - r * 0.05f, cx - r * 0.85f, cy - r * 0.95f, cx, cy - r * 0.28f)
                    cubicTo(cx + r * 0.85f, cy - r * 0.95f, cx + r * 1.15f, cy - r * 0.05f, cx, cy + r * 0.65f)
                    close()
                }
                canvas.save()
                canvas.scale(pulse, pulse, cx, cy)
                drawPartial(canvas, heart, drawT, strokePaint, glowPaint)
                if (drawT > 0.72f) {
                    canvas.drawPath(heart, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.color = withAlpha(color, (alphaInt * ((drawT - 0.72f) / 0.28f) * 0.78f).roundToInt())
                    })
                }
                canvas.restore()
                return true
            }

            DrawOnShapeType.MAGNIFIER_LOUPE -> {
                val r = min(halfW, halfH) * 0.62f
                val lcx = cx - r * 0.18f
                val lcy = cy - r * 0.18f
                val p = Path().apply {
                    addCircle(lcx, lcy, r, Path.Direction.CW)
                }
                val handle = Path().apply {
                    moveTo(lcx + r * 0.72f, lcy + r * 0.72f)
                    lineTo(lcx + r * 1.52f, lcy + r * 1.52f)
                }
                canvas.drawCircle(lcx, lcy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = Color.argb((alphaInt * 0.18f).roundToInt(), 255, 255, 255)
                })
                drawPartial(canvas, p, drawT, strokePaint, glowPaint)
                drawPartial(canvas, handle, (drawT * 1.2f - 0.2f).coerceIn(0f, 1f), strokePaint, glowPaint)
                // Lens glare arc
                canvas.drawArc(
                    RectF(lcx - r * 0.68f, lcy - r * 0.68f, lcx + r * 0.68f, lcy + r * 0.68f),
                    205f, 52f, false,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = max(2.5f, r * 0.09f)
                        strokeCap = Paint.Cap.ROUND
                        this.color = Color.argb((alphaInt * 0.68f).roundToInt(), 255, 255, 255)
                    }
                )
                return true
            }

            DrawOnShapeType.HAND_DRAWN_STAR -> {
                val outer = min(halfW, halfH) * 0.88f
                val inner = outer * 0.44f
                val star = Path()
                for (i in 0 until 10) {
                    val ang = Math.toRadians((i * 36.0) - 90.0)
                    val rr = if (i % 2 == 0) outer else inner
                    val x = cx + (cos(ang) * rr).toFloat()
                    val y = cy + (sin(ang) * rr).toFloat()
                    if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
                }
                star.close()
                drawPartial(canvas, star, drawT, strokePaint, glowPaint)
                return true
            }

            DrawOnShapeType.STEP_CONNECTOR -> {
                val ex = if (kotlin.math.abs(targetX - cx) > 6f || kotlin.math.abs(targetY - cy) > 6f) targetX else cx + halfW * 1.2f
                val ey = if (kotlin.math.abs(targetX - cx) > 6f || kotlin.math.abs(targetY - cy) > 6f) targetY else cy
                val midX = (cx + ex) * 0.5f
                val midY = (cy + ey) * 0.5f - max(halfH * 0.45f, 24f)
                val curve = Path().apply {
                    moveTo(cx, cy)
                    quadTo(midX, midY, ex, ey)
                }
                val dashed = Paint(strokePaint).apply {
                    pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
                }
                drawPartial(canvas, curve, drawT, dashed, null)
                val dotR = max(6f, strokePaint.strokeWidth * 1.2f)
                canvas.drawCircle(cx, cy, dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = withAlpha(color, alphaInt) })
                if (drawT > 0.85f) {
                    canvas.drawCircle(ex, ey, dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = withAlpha(color, alphaInt) })
                }
                return true
            }

            DrawOnShapeType.BRACKET_CURLY -> {
                val p = Path().apply {
                    moveTo(cx + halfW * 0.25f, cy - halfH)
                    cubicTo(cx - halfW * 0.15f, cy - halfH, cx, cy - halfH * 0.4f, cx - halfW * 0.42f, cy)
                    cubicTo(cx, cy + halfH * 0.4f, cx - halfW * 0.15f, cy + halfH, cx + halfW * 0.25f, cy + halfH)
                }
                drawPartial(canvas, p, drawT, strokePaint, glowPaint)
                return true
            }

            else -> return false
        }
    }

    fun drawStudioKineticText(
        canvas: Canvas,
        w: Float,
        h: Float,
        item: KineticTextItem,
        timelineMs: Long,
        resolvedStartMs: Long,
        resolvedEndMs: Long,
        typeface: Typeface
    ): Boolean {
        val dur = max(1L, resolvedEndMs - resolvedStartMs).toFloat()
        val p = ((timelineMs - resolvedStartMs).toFloat() / dur).coerceIn(0f, 1f)
        val exitFade = if (p > 0.84f) easeOutCubic(((1f - p) / 0.16f).coerceIn(0f, 1f)) else 1f
        val alphaInt = (exitFade * 255f).roundToInt().coerceIn(0, 255)
        if (alphaInt <= 2) return true

        val cx = w * item.xFraction
        val cy = h * item.yFraction
        val primaryCol = parseColor(item.primaryColorHex, Color.WHITE)
        val accentCol = parseColor(item.accentColorHex, Color.rgb(255, 212, 59))
        val baseSize = max(30f, min(w, h) * 0.058f) * item.fontScale

        when (item.mode) {
            KineticTextMode.TYPEWRITER_CURSOR -> {
                val charCount = max(1, (item.text.length * ((p / 0.72f).coerceIn(0f, 1f))).roundToInt())
                val shown = item.text.take(charCount)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = baseSize
                    textAlign = Paint.Align.CENTER
                    color = withAlpha(primaryCol, alphaInt)
                }
                val stroke = Paint(paint).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(5f, baseSize * 0.14f)
                    strokeJoin = Paint.Join.ROUND
                    color = Color.argb((alphaInt * 0.88f).roundToInt(), 0, 0, 0)
                }
                canvas.drawText(shown, cx, cy + baseSize * 0.3f, stroke)
                canvas.drawText(shown, cx, cy + baseSize * 0.3f, paint)
                if (((timelineMs / 320L) % 2L) == 0L) {
                    val isRtl = SubtitleTimingHelpers.containsRtlScript(item.text)
                    val tw = paint.measureText(shown)
                    val curX = if (isRtl) cx - tw * 0.5f - 8f else cx + tw * 0.5f + 8f
                    canvas.drawRect(
                        RectF(curX - 3f, cy - baseSize * 0.55f, curX + 3f, cy + baseSize * 0.42f),
                        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accentCol, alphaInt) }
                    )
                }
                return true
            }

            KineticTextMode.TRACKING_EXPAND -> {
                val enter = easeOutCubic((p / 0.65f).coerceIn(0f, 1f))
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = baseSize * 0.94f
                    textAlign = Paint.Align.CENTER
                    letterSpacing = (0.02f + 0.18f * enter)
                    color = withAlpha(primaryCol, (alphaInt * enter).roundToInt())
                }
                val stroke = Paint(paint).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(4f, baseSize * 0.12f)
                    color = Color.argb((alphaInt * enter * 0.85f).roundToInt(), 0, 0, 0)
                }
                canvas.drawText(item.text, cx, cy + baseSize * 0.28f, stroke)
                canvas.drawText(item.text, cx, cy + baseSize * 0.28f, paint)
                return true
            }

            KineticTextMode.GRADIENT_SWEEP -> {
                val sweepFrac = (p / 0.78f).coerceIn(0f, 1f)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = baseSize * 1.05f
                    textAlign = Paint.Align.CENTER
                }
                val tw = max(100f, paint.measureText(item.text))
                val isRtl = SubtitleTimingHelpers.containsRtlScript(item.text)
                val startX = if (isRtl) cx + tw * 0.5f else cx - tw * 0.5f
                val endX = if (isRtl) cx - tw * 0.5f else cx + tw * 0.5f
                paint.shader = LinearGradient(
                    startX, cy, endX, cy,
                    intArrayOf(accentCol, primaryCol, Color.argb(145, 255, 255, 255)),
                    floatArrayOf(0f, sweepFrac.coerceIn(0.02f, 0.96f), (sweepFrac + 0.08f).coerceAtMost(1f)),
                    Shader.TileMode.CLAMP
                )
                paint.alpha = alphaInt
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = baseSize * 1.05f
                    textAlign = Paint.Align.CENTER
                    style = Paint.Style.STROKE
                    strokeWidth = max(6f, baseSize * 0.15f)
                    strokeJoin = Paint.Join.ROUND
                    color = Color.argb((alphaInt * 0.90f).roundToInt(), 0, 0, 0)
                }
                canvas.drawText(item.text, cx, cy + baseSize * 0.30f, stroke)
                canvas.drawText(item.text, cx, cy + baseSize * 0.30f, paint)
                return true
            }

            KineticTextMode.DUAL_LANG_STACK -> {
                val parts = item.text.split('|').map { it.trim() }.filter { it.isNotEmpty() }
                val line1 = parts.firstOrNull() ?: item.text
                val line2 = parts.getOrNull(1).orEmpty()
                val enter = easeOutCubic((p / 0.25f).coerceIn(0f, 1f))
                val p1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = baseSize * 0.96f
                    textAlign = Paint.Align.CENTER
                    color = withAlpha(primaryCol, (alphaInt * enter).roundToInt())
                }
                val s1 = Paint(p1).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(5f, baseSize * 0.14f)
                    strokeJoin = Paint.Join.ROUND
                    color = Color.argb((alphaInt * enter * 0.90f).roundToInt(), 0, 0, 0)
                }
                canvas.drawText(line1, cx, cy - baseSize * 0.18f, s1)
                canvas.drawText(line1, cx, cy - baseSize * 0.18f, p1)
                if (line2.isNotEmpty()) {
                    val p2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.typeface = typeface
                        textSize = baseSize * 0.72f
                        textAlign = Paint.Align.CENTER
                        color = withAlpha(accentCol, (alphaInt * enter).roundToInt())
                    }
                    val s2 = Paint(p2).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = max(4f, baseSize * 0.11f)
                        strokeJoin = Paint.Join.ROUND
                        color = Color.argb((alphaInt * enter * 0.90f).roundToInt(), 0, 0, 0)
                    }
                    canvas.drawText(line2, cx, cy + baseSize * 0.72f, s2)
                    canvas.drawText(line2, cx, cy + baseSize * 0.72f, p2)
                }
                return true
            }

            else -> return false
        }
    }

    private fun drawPartial(canvas: Canvas, path: Path, progress: Float, stroke: Paint, glow: Paint?) {
        if (progress <= 0.01f) return
        val pm = PathMeasure(path, false)
        val out = Path()
        pm.getSegment(0f, pm.length * progress.coerceIn(0f, 1f), out, true)
        if (glow != null) canvas.drawPath(out, glow)
        canvas.drawPath(out, stroke)
    }

    private fun parseColor(hex: String, fallback: Int): Int =
        runCatching { Color.parseColor(hex.trim()) }.getOrDefault(fallback)

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun easeOutCubic(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }
}
