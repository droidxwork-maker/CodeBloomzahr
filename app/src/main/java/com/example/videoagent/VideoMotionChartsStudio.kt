package com.example.videoagent

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 5 studio-grade animated chart renderers extending ChartType from 14 to 19:
 * - RADAR_SPIDER (skills/specs comparison polygon)
 * - DELTA_BADGE (big KPI + growth pill + mini sparkline)
 * - STOPWATCH_RING (countdown/workout/cooking timer ring)
 * - AUDIO_SPECTRUM (animated equalizer visualizer bars)
 * - HEAT_MATRIX (2x2 quadrant matrix with pulsing dot markers)
 */
object VideoMotionChartsStudio {

    fun drawRadarSpider(
        canvas: Canvas,
        plot: RectF,
        values: List<Double>,
        labels: List<String>,
        primaryColor: Int,
        drawProgress: Float,
        alphaInt: Int,
        typeface: Typeface
    ) {
        val safeVals = if (values.size >= 3) values.take(8) else listOf(82.0, 70.0, 91.0, 64.0, 88.0)
        val n = safeVals.size
        val cx = plot.centerX()
        val cy = plot.centerY()
        val r = min(plot.width(), plot.height()) * 0.38f
        val maxVal = safeVals.maxOrNull()?.coerceAtLeast(1.0) ?: 100.0
        val webPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1.2f, r * 0.015f)
            color = Color.argb((alphaInt * 0.24f).roundToInt(), 255, 255, 255)
        }
        for (ring in 1..3) {
            val rr = r * (ring / 3f)
            val wp = Path()
            for (i in 0 until n) {
                val ang = -PI / 2.0 + (2.0 * PI * i / n)
                val x = cx + (cos(ang) * rr).toFloat()
                val y = cy + (sin(ang) * rr).toFloat()
                if (i == 0) wp.moveTo(x, y) else wp.lineTo(x, y)
            }
            wp.close()
            canvas.drawPath(wp, webPaint)
        }
        val poly = Path()
        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = max(12f, r * 0.17f)
            textAlign = Paint.Align.CENTER
            color = Color.argb((alphaInt * 0.90f).roundToInt(), 241, 245, 249)
        }
        for (i in 0 until n) {
            val ang = -PI / 2.0 + (2.0 * PI * i / n)
            val axX = cx + (cos(ang) * r).toFloat()
            val axY = cy + (sin(ang) * r).toFloat()
            canvas.drawLine(cx, cy, axX, axY, webPaint)
            val frac = (safeVals[i] / maxVal).toFloat().coerceIn(0.08f, 1f) * easeOutCubic(drawProgress)
            val vx = cx + (cos(ang) * r * frac).toFloat()
            val vy = cy + (sin(ang) * r * frac).toFloat()
            if (i == 0) poly.moveTo(vx, vy) else poly.lineTo(vx, vy)
            canvas.drawCircle(vx, vy, max(3.5f, r * 0.048f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(primaryColor, alphaInt)
            })
            val label = labels.getOrNull(i).orEmpty()
            if (label.isNotBlank()) {
                val lx = cx + (cos(ang) * (r * 1.24f)).toFloat()
                val ly = cy + (sin(ang) * (r * 1.20f)).toFloat() + lblPaint.textSize * 0.3f
                canvas.drawText(label.take(10), lx, ly, lblPaint)
            }
        }
        poly.close()
        canvas.drawPath(poly, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(primaryColor, (alphaInt * 0.30f).roundToInt())
        })
        canvas.drawPath(poly, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(2.8f, r * 0.032f)
            color = withAlpha(primaryColor, alphaInt)
        })
    }

    fun drawDeltaBadge(
        canvas: Canvas,
        plot: RectF,
        values: List<Double>,
        labels: List<String>,
        primaryColor: Int,
        secondaryColor: Int,
        drawProgress: Float,
        alphaInt: Int,
        typeface: Typeface,
        unitPrefix: String,
        unitSuffix: String
    ) {
        val baseVal = values.firstOrNull() ?: 42.0
        val currentVal = baseVal * easeOutCubic(drawProgress)
        val delta = values.getOrNull(1) ?: 142.0
        val isPositive = delta >= 0.0
        val pillCol = if (isPositive) primaryColor else secondaryColor
        val bigText = "$unitPrefix${formatCompact(currentVal)}$unitSuffix"
        val bigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = max(26f, min(plot.width() * 0.24f, plot.height() * 0.44f))
            textAlign = Paint.Align.CENTER
            color = Color.argb(alphaInt, 255, 255, 255)
        }
        canvas.drawText(bigText, plot.centerX(), plot.centerY() - plot.height() * 0.02f, bigPaint)
        val sign = if (isPositive) "+" else ""
        val deltaStr = "$sign${formatCompact(delta * easeOutCubic(drawProgress))}%"
        val pillW = max(plot.width() * 0.44f, 84f)
        val pillH = max(24f, plot.height() * 0.24f)
        val pillRect = RectF(
            plot.centerX() - pillW * 0.5f,
            plot.centerY() + plot.height() * 0.14f,
            plot.centerX() + pillW * 0.5f,
            plot.centerY() + plot.height() * 0.14f + pillH
        )
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(pillCol, (alphaInt * 0.26f).roundToInt())
        })
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(2f, pillH * 0.07f)
            color = withAlpha(pillCol, alphaInt)
        })
        val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = max(14f, pillH * 0.56f)
            textAlign = Paint.Align.CENTER
            color = withAlpha(pillCol, alphaInt)
        }
        canvas.drawText(deltaStr, pillRect.centerX(), pillRect.centerY() + dp.textSize * 0.34f, dp)
        val cap = labels.firstOrNull().orEmpty()
        if (cap.isNotBlank()) {
            canvas.drawText(
                cap.take(18),
                plot.centerX(),
                plot.top + plot.height() * 0.18f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = max(12f, plot.height() * 0.12f)
                    textAlign = Paint.Align.CENTER
                    color = Color.argb((alphaInt * 0.72f).roundToInt(), 226, 232, 240)
                }
            )
        }
    }

    fun drawStopwatchRing(
        canvas: Canvas,
        plot: RectF,
        values: List<Double>,
        primaryColor: Int,
        secondaryColor: Int,
        drawProgress: Float,
        alphaInt: Int,
        typeface: Typeface,
        unitSuffix: String
    ) {
        val totalSeconds = (values.firstOrNull() ?: 30.0).coerceAtLeast(1.0)
        val remaining = (totalSeconds * (1.0 - drawProgress)).coerceAtLeast(0.0)
        val cx = plot.centerX()
        val cy = plot.centerY()
        val r = min(plot.width(), plot.height()) * 0.40f
        val strokeW = max(8f, r * 0.18f)
        val oval = RectF(cx - r, cy - r, cx + r, cy + r)
        canvas.drawArc(oval, 0f, 360f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            color = Color.argb((alphaInt * 0.22f).roundToInt(), 255, 255, 255)
        })
        val sweepColor = if (drawProgress > 0.75f) secondaryColor else primaryColor
        canvas.drawArc(oval, -90f, 360f * (1f - drawProgress.coerceIn(0f, 1f)), false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            color = withAlpha(sweepColor, alphaInt)
        })
        val display = if (unitSuffix.isNotBlank()) "${remaining.roundToInt()}$unitSuffix" else "${remaining.roundToInt()}s"
        val txtP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = max(20f, r * 0.56f)
            textAlign = Paint.Align.CENTER
            color = Color.argb(alphaInt, 255, 255, 255)
        }
        canvas.drawText(display, cx, cy + txtP.textSize * 0.34f, txtP)
    }

    fun drawAudioSpectrum(
        canvas: Canvas,
        plot: RectF,
        values: List<Double>,
        primaryColor: Int,
        secondaryColor: Int,
        timelineMs: Long,
        alphaInt: Int
    ) {
        val barCount = 18
        val gap = plot.width() * 0.018f
        val barW = ((plot.width() - gap * (barCount - 1)) / barCount).coerceAtLeast(3f)
        val t = (timelineMs % 100_000L) / 1000f
        for (i in 0 until barCount) {
            val baseSeed = values.getOrNull(i % max(1, values.size))?.toFloat()?.div(100f) ?: 0.55f
            val wave = 0.25f + 0.72f * kotlin.math.abs(sin(t * 5.2f + i * 0.55f)) * (0.65f + 0.35f * baseSeed.coerceIn(0.2f, 1f))
            val h = (plot.height() * 0.85f * wave).coerceAtLeast(6f)
            val left = plot.left + i * (barW + gap)
            val rect = RectF(left, plot.centerY() - h * 0.5f, left + barW, plot.centerY() + h * 0.5f)
            val frac = i.toFloat() / max(1, barCount - 1)
            canvas.drawRoundRect(rect, barW * 0.5f, barW * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(lerpColor(primaryColor, secondaryColor, frac), alphaInt)
            })
        }
    }

    fun drawHeatMatrix(
        canvas: Canvas,
        plot: RectF,
        values: List<Double>,
        labels: List<String>,
        primaryColor: Int,
        secondaryColor: Int,
        drawProgress: Float,
        alphaInt: Int,
        typeface: Typeface
    ) {
        val cols = 2
        val rows = 2
        val gap = max(6f, min(plot.width(), plot.height()) * 0.04f)
        val cellW = (plot.width() - gap) / cols
        val cellH = (plot.height() - gap) / rows
        val safeVals = listOf(
            values.getOrNull(0) ?: 85.0,
            values.getOrNull(1) ?: 40.0,
            values.getOrNull(2) ?: 30.0,
            values.getOrNull(3) ?: 72.0
        )
        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = max(12f, min(cellW, cellH) * 0.22f)
            textAlign = Paint.Align.CENTER
            color = Color.argb(alphaInt, 255, 255, 255)
        }
        val t = easeOutCubic(drawProgress)
        for (idx in 0 until 4) {
            val r = idx / 2
            val c = idx % 2
            val left = plot.left + c * (cellW + gap)
            val top = plot.top + r * (cellH + gap)
            val rect = RectF(left, top, left + cellW, top + cellH)
            val intensity = (safeVals[idx] / 100.0).toFloat().coerceIn(0.15f, 1f) * t
            val col = lerpColor(secondaryColor, primaryColor, intensity)
            canvas.drawRoundRect(rect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(col, (alphaInt * (0.28f + 0.56f * intensity)).roundToInt())
            })
            canvas.drawRoundRect(rect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = withAlpha(col, alphaInt)
            })
            val label = labels.getOrNull(idx).orEmpty().ifBlank { "${safeVals[idx].roundToInt()}%" }
            canvas.drawText(label.take(12), rect.centerX(), rect.centerY() + lblPaint.textSize * 0.34f, lblPaint)
        }
    }

    private fun formatCompact(v: Double): String = when {
        kotlin.math.abs(v) >= 1_000_000 -> String.format(Locale.US, "%.1fM", v / 1_000_000.0)
        kotlin.math.abs(v) >= 10_000 -> String.format(Locale.US, "%.1fK", v / 1_000.0)
        v % 1.0 == 0.0 -> v.roundToInt().toString()
        else -> String.format(Locale.US, "%.1f", v)
    }

    private fun easeOutCubic(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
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
}
