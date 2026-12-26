package com.example.videoagent

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Extra animated chart renderers extending VideoMotionGraphicsRenderer from 10 to 14 chart types:
 * - FUNNEL_CHART: conversion / stage trapezoid funnel with animated vertical cascade
 * - PIE_BREAKDOWN: multi-slice pie chart with sweep reveal and percentage legend
 * - HORIZONTAL_TIMELINE: milestone nodes connected by a sweeping horizontal rail
 * - SCORECARD_TABLE: multi-row comparison scorecard with animated progress fill bars
 */
object VideoMotionChartsExtra {

    private val slicePalette = intArrayOf(
        Color.rgb(0, 229, 163),
        Color.rgb(56, 189, 248),
        Color.rgb(255, 212, 59),
        Color.rgb(255, 99, 132),
        Color.rgb(167, 139, 250),
        Color.rgb(251, 146, 60)
    )

    fun drawFunnelChart(
        canvas: Canvas,
        plot: RectF,
        values: List<Double>,
        labels: List<String>,
        primaryColor: Int,
        secondaryColor: Int,
        drawProgress: Float,
        alphaInt: Int,
        typeface: Typeface,
        showValues: Boolean,
        unitPrefix: String,
        unitSuffix: String
    ) {
        val items = values.take(6).ifEmpty { listOf(100.0, 68.0, 42.0, 19.0) }
        val maxVal = items.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        val count = items.size
        val gap = max(4f, plot.height() * 0.032f)
        val stageH = max(12f, (plot.height() - gap * (count - 1)) / count)
        val cx = plot.centerX()

        val lblSize = (stageH * 0.42f).coerceIn(11f, plot.width() * 0.068f)
        val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = lblSize
            textAlign = Paint.Align.CENTER
            color = Color.argb(alphaInt, 255, 255, 255)
            setShadowLayer(4f, 0f, 1.5f, Color.argb((alphaInt * 0.6f).roundToInt(), 0, 0, 0))
        }

        for (i in 0 until count) {
            val localP = ((drawProgress * (count + 0.6f) - i * 0.72f)).coerceIn(0f, 1f)
            if (localP <= 0.02f) continue
            val eased = 1f - (1f - localP) * (1f - localP)
            val topRatio = (items[i] / maxVal).toFloat().coerceIn(0.22f, 1f)
            val botRatio = if (i < count - 1) {
                (items[i + 1] / maxVal).toFloat().coerceIn(0.18f, topRatio)
            } else {
                (topRatio * 0.78f).coerceAtLeast(0.16f)
            }
            val topW = plot.width() * 0.94f * topRatio * eased
            val botW = plot.width() * 0.94f * botRatio * eased
            val yTop = plot.top + i * (stageH + gap)
            val yBot = yTop + stageH

            val tColor = lerpColor(primaryColor, secondaryColor, i.toFloat() / max(1, count - 1))
            val path = Path().apply {
                moveTo(cx - topW * 0.5f, yTop)
                lineTo(cx + topW * 0.5f, yTop)
                lineTo(cx + botW * 0.5f, yBot)
                lineTo(cx - botW * 0.5f, yBot)
                close()
            }
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cx - topW * 0.5f, yTop, cx + topW * 0.5f, yBot,
                    intArrayOf(
                        withAlpha(tColor, (alphaInt * 0.92f).roundToInt()),
                        withAlpha(darken(tColor, 0.25f), (alphaInt * 0.92f).roundToInt())
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawPath(path, fill)

            if (localP > 0.35f) {
                val txtAlpha = (alphaInt * ((localP - 0.35f) / 0.65f)).roundToInt()
                txtPaint.color = Color.argb(txtAlpha, 255, 255, 255)
                val label = labels.getOrNull(i).orEmpty().trim()
                val valStr = if (showValues) "$unitPrefix${formatCompact(items[i])}$unitSuffix" else ""
                val display = when {
                    label.isNotBlank() && valStr.isNotBlank() -> "$label · $valStr"
                    label.isNotBlank() -> label
                    else -> valStr
                }
                if (display.isNotBlank()) {
                    canvas.drawText(display, cx, (yTop + yBot) * 0.5f + lblSize * 0.34f, txtPaint)
                }
            }
        }
    }

    fun drawPieBreakdown(
        canvas: Canvas,
        plot: RectF,
        values: List<Double>,
        labels: List<String>,
        primaryColor: Int,
        secondaryColor: Int,
        drawProgress: Float,
        alphaInt: Int,
        typeface: Typeface,
        showValues: Boolean,
        unitSuffix: String
    ) {
        val raw = values.filter { it > 0.0 }.take(6).ifEmpty { listOf(42.0, 28.0, 18.0, 12.0) }
        val sum = raw.sum().coerceAtLeast(1.0)
        val hasLegend = plot.width() > plot.height() * 1.15f
        val diameter = if (hasLegend) min(plot.height() * 0.92f, plot.width() * 0.44f) else min(plot.width(), plot.height()) * 0.82f
        val radius = max(16f, diameter * 0.5f)
        val pieCx = if (hasLegend) plot.left + radius + plot.width() * 0.04f else plot.centerX()
        val pieCy = plot.centerY()
        val oval = RectF(pieCx - radius, pieCy - radius, pieCx + radius, pieCy + radius)

        val colors = raw.indices.map { idx ->
            when (idx) {
                0 -> primaryColor
                1 -> secondaryColor
                else -> slicePalette[idx % slicePalette.size]
            }
        }

        val maxSweep = 360f * easeOutCubic(drawProgress)
        var startDeg = -90f
        var consumed = 0f
        val segPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val sepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(2f, radius * 0.035f)
            color = Color.argb((alphaInt * 0.72f).roundToInt(), 12, 16, 26)
        }
        for (i in raw.indices) {
            val fullSweep = ((raw[i] / sum) * 360.0).toFloat()
            val remaining = (maxSweep - consumed).coerceAtLeast(0f)
            val sweep = min(fullSweep, remaining)
            if (sweep > 0.5f) {
                segPaint.color = withAlpha(colors[i], alphaInt)
                canvas.drawArc(oval, startDeg, sweep, true, segPaint)
                canvas.drawArc(oval, startDeg, sweep, true, sepPaint)
            }
            startDeg += fullSweep
            consumed += fullSweep
        }

        // Crisp subtle center hole for modern editorial pie look
        canvas.drawCircle(pieCx, pieCy, radius * 0.30f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.90f).roundToInt(), 14, 18, 28)
        })

        // Legend column on wide cards
        if (hasLegend) {
            val legendLeft = oval.right + max(12f, plot.width() * 0.055f)
            val availW = plot.right - legendLeft
            if (availW > 36f) {
                val rowH = min(plot.height() / max(1, raw.size), plot.height() * 0.24f)
                val fontSize = (rowH * 0.44f).coerceIn(10f, 22f)
                val startY = plot.centerY() - (raw.size * rowH) * 0.5f + rowH * 0.5f
                val lPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                    textSize = fontSize
                    color = Color.argb(alphaInt, 240, 245, 255)
                    textAlign = Paint.Align.LEFT
                }
                val dotR = max(4f, fontSize * 0.28f)
                for (i in raw.indices) {
                    val ry = startY + i * rowH
                    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = withAlpha(colors[i], alphaInt)
                    }
                    canvas.drawCircle(legendLeft + dotR, ry, dotR, dotPaint)
                    val pct = ((raw[i] / sum) * 100.0).roundToInt()
                    val name = labels.getOrNull(i)?.trim().takeIf { !it.isNullOrBlank() } ?: "#${i + 1}"
                    val txt = if (showValues) "$name  $pct${unitSuffix.ifBlank { "%" }}" else name
                    canvas.drawText(txt, legendLeft + dotR * 2.8f, ry + fontSize * 0.34f, lPaint)
                }
            }
        }
    }

    fun drawHorizontalTimeline(
        canvas: Canvas,
        plot: RectF,
        values: List<Double>,
        labels: List<String>,
        primaryColor: Int,
        drawProgress: Float,
        alphaInt: Int,
        typeface: Typeface,
        showValues: Boolean
    ) {
        val count = max(values.size, labels.size).coerceIn(2, 6)
        val padSide = max(20f, plot.width() * 0.08f)
        val startX = plot.left + padSide
        val endX = plot.right - padSide
        val railY = plot.centerY()
        val spanX = max(1f, endX - startX)
        val sweepX = startX + spanX * easeOutCubic(drawProgress)

        // Base inactive rail
        val baseRail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.28f).roundToInt(), 255, 255, 255)
            strokeWidth = max(3f, plot.height() * 0.025f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(startX, railY, endX, railY, baseRail)

        // Active glowing rail
        val activeRail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(primaryColor, alphaInt)
            strokeWidth = max(4f, plot.height() * 0.036f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(startX, railY, sweepX, railY, activeRail)

        val nodeR = max(6f, min(plot.height() * 0.075f, spanX / (count * 5.2f)))
        val labelSize = (plot.height() * 0.145f).coerceIn(10f, 22f)
        val topPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = labelSize
            textAlign = Paint.Align.CENTER
            color = withAlpha(primaryColor, alphaInt)
        }
        val botPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = labelSize * 0.88f
            textAlign = Paint.Align.CENTER
            color = Color.argb((alphaInt * 0.92f).roundToInt(), 240, 244, 255)
        }

        for (i in 0 until count) {
            val frac = i.toFloat() / max(1, count - 1)
            val nx = startX + spanX * frac
            val reached = (easeOutCubic(drawProgress) - frac * 0.88f).coerceIn(0f, 1f)
            val scale = 0.55f + 0.45f * easeOutBack(reached)
            val isLit = nx <= sweepX + 4f

            canvas.drawCircle(nx, railY, nodeR * 1.45f * scale, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isLit) withAlpha(primaryColor, (alphaInt * 0.30f).roundToInt()) else Color.argb((alphaInt * 0.18f).roundToInt(), 255, 255, 255)
            })
            canvas.drawCircle(nx, railY, nodeR * scale, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isLit) withAlpha(primaryColor, alphaInt) else Color.argb((alphaInt * 0.65f).roundToInt(), 110, 120, 140)
            })
            canvas.drawCircle(nx, railY, nodeR * 0.45f * scale, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(alphaInt, 255, 255, 255)
            })

            if (isLit) {
                val lbl = labels.getOrNull(i)?.trim().orEmpty()
                val valStr = if (showValues && i < values.size) formatCompact(values[i]) else ""
                if (lbl.isNotBlank()) {
                    canvas.drawText(lbl, nx, railY - nodeR * 2.1f, topPaint)
                }
                if (valStr.isNotBlank() && valStr != lbl) {
                    canvas.drawText(valStr, nx, railY + nodeR * 2.2f + labelSize * 0.72f, botPaint)
                }
            }
        }
    }

    fun drawScorecardTable(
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
        val items = values.take(5).ifEmpty { listOf(92.0, 78.0, 64.0, 88.0) }
        val maxVal = items.maxOrNull()?.coerceAtLeast(100.0) ?: 100.0
        val count = items.size
        val rowGap = max(4f, plot.height() * 0.04f)
        val rowH = max(14f, (plot.height() - rowGap * (count - 1)) / count)
        val fontSize = (rowH * 0.46f).coerceIn(10f, 22f)

        val rowBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.14f).roundToInt(), 255, 255, 255)
        }
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.22f).roundToInt(), 255, 255, 255)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = fontSize
            color = Color.argb(alphaInt, 244, 248, 255)
        }
        val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = fontSize
            textAlign = Paint.Align.RIGHT
        }

        for (i in 0 until count) {
            val localP = ((drawProgress * (count + 0.8f) - i * 0.65f)).coerceIn(0f, 1f)
            if (localP <= 0.02f) continue
            val eased = easeOutCubic(localP)
            val yTop = plot.top + i * (rowH + rowGap)
            val rect = RectF(plot.left, yTop, plot.right, yTop + rowH)
            val corner = min(10f, rowH * 0.28f)
            canvas.drawRoundRect(rect, corner, corner, rowBgPaint)

            val label = labels.getOrNull(i)?.trim().takeIf { !it.isNullOrBlank() } ?: "Metric ${i + 1}"
            val isRtl = SubtitleTimingHelpers.containsRtlScript(label)
            val barColor = if (items[i] >= maxVal * 0.72) primaryColor else lerpColor(secondaryColor, primaryColor, (items[i] / maxVal).toFloat().coerceIn(0f, 1f))
            val ratio = (items[i] / maxVal).toFloat().coerceIn(0.05f, 1f) * eased

            val labelPad = max(8f, plot.width() * 0.03f)
            val barH = max(5f, rowH * 0.26f)
            val barLeft = if (isRtl) rect.left + labelPad + plot.width() * 0.16f else rect.left + plot.width() * 0.36f
            val barRight = if (isRtl) rect.right - plot.width() * 0.36f else rect.right - labelPad - plot.width() * 0.16f
            val barCy = rect.centerY()

            if (barRight > barLeft + 18f) {
                val track = RectF(barLeft, barCy - barH * 0.5f, barRight, barCy + barH * 0.5f)
                canvas.drawRoundRect(track, barH * 0.5f, barH * 0.5f, trackPaint)
                val fillW = track.width() * ratio
                val fillRect = if (isRtl) {
                    RectF(track.right - fillW, track.top, track.right, track.bottom)
                } else {
                    RectF(track.left, track.top, track.left + fillW, track.bottom)
                }
                canvas.drawRoundRect(fillRect, barH * 0.5f, barH * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(barColor, alphaInt)
                })
            }

            labelPaint.textAlign = if (isRtl) Paint.Align.RIGHT else Paint.Align.LEFT
            val lx = if (isRtl) rect.right - labelPad else rect.left + labelPad
            canvas.drawText(label, lx, rect.centerY() + fontSize * 0.34f, labelPaint)

            scorePaint.color = withAlpha(barColor, alphaInt)
            scorePaint.textAlign = if (isRtl) Paint.Align.LEFT else Paint.Align.RIGHT
            val sx = if (isRtl) rect.left + labelPad else rect.right - labelPad
            val curVal = items[i] * eased.toDouble()
            canvas.drawText("$unitPrefix${formatCompact(curVal)}$unitSuffix", sx, rect.centerY() + fontSize * 0.34f, scorePaint)
        }
    }

    private fun formatCompact(v: Double): String =
        if (abs(v - v.roundToInt().toDouble()) < 0.05) v.roundToInt().toString()
        else String.format(java.util.Locale.US, "%.1f", v)

    private fun easeOutCubic(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        val inv = 1f - c
        return 1f - inv * inv * inv
    }

    private fun easeOutBack(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val tm = c - 1f
        return 1f + c3 * tm * tm * tm + c1 * tm * tm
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

    private fun darken(c: Int, f: Float) = lerpColor(c, Color.BLACK, f)
}
