package com.example.videoagent

import android.graphics.BlurMaskFilter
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
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pro Studio Motion Graphics Renderer (Canvas + PathMeasure):
 * - 10 animated data-visualization charts (rising/declining curves with dynamic arrowheads, bars, gauges, donuts, candlesticks)
 * - 14 PathMeasure-animated draw-on shapes & annotations (X cross-out, checkmark, loop circle, curved/trend arrows, pulse, warning)
 * - 8 true kinetic typography modes (word-by-word elastic pop, solo word flash, slide-up, blur-in, stacked poster, glitch, marker wipe, wave)
 * - Multi-stage callout stamp choreography (dim card -> draw animated X / checkmark / strike -> synced exit)
 */
object VideoMotionGraphicsRenderer {

    // ---------------------------------------------------------------------------------------------
    // 1. ANIMATED CHARTS & DATA VISUALIZATION
    // ---------------------------------------------------------------------------------------------

    fun drawAnimatedChart(
        canvas: Canvas,
        w: Float,
        h: Float,
        chart: AnimatedChartItem,
        timelineMs: Long,
        resolvedStartMs: Long,
        resolvedEndMs: Long,
        typeface: Typeface,
        anim: VideoGraphicsRenderer.AnimTransform
    ) {
        val alphaInt = (anim.alpha * 255f).roundToInt().coerceIn(0, 255)
        if (alphaInt <= 2) return
        val dur = max(1L, resolvedEndMs - resolvedStartMs).toFloat()
        val rawElapsed = ((timelineMs - resolvedStartMs).toFloat() / dur).coerceIn(0f, 1f)
        val drawProgress = easeOutCubic((rawElapsed / chart.drawEndFraction.coerceIn(0.2f, 0.92f)).coerceIn(0f, 1f))

        val cardW = w * chart.widthFraction
        val cardH = h * chart.heightFraction
        val cx = w * chart.xFraction + anim.translateX * w
        val cy = h * chart.yFraction + anim.translateY * h
        val rect = RectF(cx - cardW * 0.5f, cy - cardH * 0.5f, cx + cardW * 0.5f, cy + cardH * 0.5f)
        val corner = max(16f, min(cardW, cardH) * 0.08f)

        val primaryColor = parseColor(chart.accentColorHex, Color.rgb(0, 229, 163))
        val secondaryColor = parseColor(chart.secondaryColorHex, Color.rgb(255, 71, 87))
        val arrowDir = chart.resolvedArrowDirection()
        val trendColor = when {
            chart.chartType == ChartType.LINE_DECLINE -> secondaryColor
            chart.chartType == ChartType.LINE_RISE -> primaryColor
            arrowDir == ChartArrowDirection.DOWN -> secondaryColor
            else -> primaryColor
        }

        canvas.save()
        canvas.scale(anim.scale, anim.scale, cx, cy)

        // Backdrop panel
        when (chart.cardStyle) {
            ChartCardStyle.GLASS -> {
                val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.32f).roundToInt(), 0, 0, 0)
                    maskFilter = BlurMaskFilter(max(8f, cardW * 0.04f), BlurMaskFilter.Blur.NORMAL)
                }
                canvas.drawRoundRect(RectF(rect.left + 4f, rect.top + 8f, rect.right + 4f, rect.bottom + 8f), corner, corner, shadow)
                val darkBacking = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.58f).roundToInt(), 10, 14, 24)
                }
                val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        rect.left, rect.top, rect.left, rect.bottom,
                        intArrayOf(
                            Color.argb((alphaInt * 0.28f).roundToInt(), 255, 255, 255),
                            Color.argb((alphaInt * 0.10f).roundToInt(), 200, 220, 255)
                        ), null, Shader.TileMode.CLAMP
                    )
                }
                val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, min(w, h) * 0.0028f)
                    color = withAlpha(trendColor, (alphaInt * 0.72f).roundToInt())
                }
                canvas.drawRoundRect(rect, corner, corner, darkBacking)
                canvas.drawRoundRect(rect, corner, corner, glass)
                canvas.drawRoundRect(rect, corner, corner, rim)
            }
            ChartCardStyle.DARK -> {
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.90f).roundToInt(), 13, 17, 26)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2.5f, min(w, h) * 0.003f)
                    color = Color.argb((alphaInt * 0.45f).roundToInt(), 255, 255, 255)
                }
                canvas.drawRoundRect(rect, corner, corner, bg)
                canvas.drawRoundRect(rect, corner, corner, border)
            }
            ChartCardStyle.NEON -> {
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(8f, min(w, h) * 0.012f)
                    color = withAlpha(trendColor, (alphaInt * 0.48f).roundToInt())
                    maskFilter = BlurMaskFilter(max(10f, cardW * 0.04f), BlurMaskFilter.Blur.NORMAL)
                }
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.88f).roundToInt(), 8, 12, 20)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(3f, min(w, h) * 0.0038f)
                    color = withAlpha(trendColor, alphaInt)
                }
                canvas.drawRoundRect(rect, corner, corner, glow)
                canvas.drawRoundRect(rect, corner, corner, bg)
                canvas.drawRoundRect(rect, corner, corner, border)
            }
            ChartCardStyle.MINIMAL -> Unit
        }

        val padX = cardW * 0.075f
        val padTop = cardH * 0.09f
        val padBottom = cardH * 0.09f
        val hasHeader = chart.title.isNotBlank() || chart.highlightText.isNotBlank()
        val titleSize = max(18f, min(cardW * 0.082f, cardH * 0.135f))
        val subSize = titleSize * 0.68f
        var headerH = 0f

        if (hasHeader) {
            val isRtlTitle = SubtitleTimingHelpers.containsRtlScript(chart.title)
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(Color.WHITE, alphaInt)
                textSize = titleSize
                this.typeface = typeface
            }
            if (chart.title.isNotBlank()) {
                val tx = if (isRtlTitle) rect.right - padX else rect.left + padX
                titlePaint.textAlign = if (isRtlTitle) Paint.Align.RIGHT else Paint.Align.LEFT
                canvas.drawText(chart.title, tx, rect.top + padTop + titleSize * 0.82f, titlePaint)
            }
            if (chart.highlightText.isNotBlank()) {
                val hPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(trendColor, alphaInt)
                    textSize = titleSize * 0.92f
                    this.typeface = typeface
                    textAlign = if (isRtlTitle) Paint.Align.LEFT else Paint.Align.RIGHT
                }
                val hx = if (isRtlTitle) rect.left + padX else rect.right - padX
                canvas.drawText(chart.highlightText, hx, rect.top + padTop + titleSize * 0.82f, hPaint)
            }
            headerH = titleSize * 1.25f
            if (chart.subtitle.isNotBlank()) {
                val isRtlSub = SubtitleTimingHelpers.containsRtlScript(chart.subtitle)
                val sPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.72f).roundToInt(), 215, 224, 240)
                    textSize = subSize
                    this.typeface = typeface
                    textAlign = if (isRtlSub) Paint.Align.RIGHT else Paint.Align.LEFT
                }
                val sx = if (isRtlSub) rect.right - padX else rect.left + padX
                canvas.drawText(chart.subtitle, sx, rect.top + padTop + headerH + subSize * 0.72f, sPaint)
                headerH += subSize * 1.18f
            }
        }

        val hasLabels = chart.labels.isNotEmpty() && chart.chartType in setOf(
            ChartType.BAR_VERTICAL, ChartType.LINE_TREND, ChartType.LINE_RISE, ChartType.LINE_DECLINE, ChartType.COMPARE_DUAL_BAR
        )
        val labelStripH = if (hasLabels) max(16f, titleSize * 0.85f) else 0f
        val plot = RectF(
            rect.left + padX,
            rect.top + padTop + headerH + cardH * 0.03f,
            rect.right - padX,
            rect.bottom - padBottom - labelStripH
        )

        if (plot.width() > 24f && plot.height() > 24f) {
            val values = chart.effectiveValues()
            if (chart.showGrid && chart.chartType !in setOf(
                    ChartType.DONUT_PROGRESS,
                    ChartType.SEMI_GAUGE,
                    ChartType.BAR_HORIZONTAL,
                    ChartType.FUNNEL_CHART,
                    ChartType.PIE_BREAKDOWN,
                    ChartType.HORIZONTAL_TIMELINE,
                    ChartType.SCORECARD_TABLE
                )
            ) {
                drawSubtleGrid(canvas, plot, alphaInt)
            }
            when (chart.chartType) {
                ChartType.LINE_TREND,
                ChartType.LINE_DECLINE,
                ChartType.LINE_RISE,
                ChartType.AREA_SPARKLINE -> drawLineChart(
                    canvas, plot, values, chart.labels, trendColor, arrowDir, drawProgress,
                    alphaInt, typeface, chart.showValues, chart.unitPrefix, chart.unitSuffix,
                    compact = chart.chartType == ChartType.AREA_SPARKLINE
                )
                ChartType.BAR_VERTICAL -> drawVerticalBars(
                    canvas, plot, values, chart.labels, primaryColor, secondaryColor, drawProgress,
                    alphaInt, typeface, chart.showValues, chart.unitPrefix, chart.unitSuffix
                )
                ChartType.BAR_HORIZONTAL -> drawHorizontalBars(
                    canvas, plot, values, chart.labels, primaryColor, secondaryColor, drawProgress,
                    alphaInt, typeface, chart.showValues, chart.unitPrefix, chart.unitSuffix
                )
                ChartType.COMPARE_DUAL_BAR -> drawDualCompareBars(
                    canvas, plot, values, chart.labels, primaryColor, secondaryColor, drawProgress,
                    alphaInt, typeface, chart.unitPrefix, chart.unitSuffix
                )
                ChartType.DONUT_PROGRESS -> drawDonutProgress(
                    canvas, plot, values, chart.labels, trendColor, drawProgress, alphaInt, typeface,
                    chart.unitPrefix, chart.unitSuffix
                )
                ChartType.SEMI_GAUGE -> drawSemiGauge(
                    canvas, plot, values, primaryColor, secondaryColor, drawProgress, alphaInt, typeface,
                    chart.unitPrefix, chart.unitSuffix
                )
                ChartType.CANDLE_PULSE -> drawCandlestickChart(
                    canvas, plot, values, primaryColor, secondaryColor, arrowDir, drawProgress, alphaInt
                )
                ChartType.FUNNEL_CHART -> VideoMotionChartsExtra.drawFunnelChart(
                    canvas, plot, values, chart.labels, primaryColor, secondaryColor, drawProgress,
                    alphaInt, typeface, chart.showValues, chart.unitPrefix, chart.unitSuffix
                )
                ChartType.PIE_BREAKDOWN -> VideoMotionChartsExtra.drawPieBreakdown(
                    canvas, plot, values, chart.labels, primaryColor, secondaryColor, drawProgress,
                    alphaInt, typeface, chart.showValues, chart.unitSuffix
                )
                ChartType.HORIZONTAL_TIMELINE -> VideoMotionChartsExtra.drawHorizontalTimeline(
                    canvas, plot, values, chart.labels, primaryColor, drawProgress,
                    alphaInt, typeface, chart.showValues
                )
                ChartType.SCORECARD_TABLE -> VideoMotionChartsExtra.drawScorecardTable(
                    canvas, plot, values, chart.labels, primaryColor, secondaryColor, drawProgress,
                    alphaInt, typeface, chart.unitPrefix, chart.unitSuffix
                )
                ChartType.RADAR_SPIDER -> VideoMotionChartsStudio.drawRadarSpider(
                    canvas, plot, values, chart.labels, primaryColor, drawProgress, alphaInt, typeface
                )
                ChartType.DELTA_BADGE -> VideoMotionChartsStudio.drawDeltaBadge(
                    canvas, plot, values, chart.labels, primaryColor, secondaryColor, drawProgress,
                    alphaInt, typeface, chart.unitPrefix, chart.unitSuffix
                )
                ChartType.STOPWATCH_RING -> VideoMotionChartsStudio.drawStopwatchRing(
                    canvas, plot, values, primaryColor, secondaryColor, drawProgress,
                    alphaInt, typeface, chart.unitSuffix
                )
                ChartType.AUDIO_SPECTRUM -> VideoMotionChartsStudio.drawAudioSpectrum(
                    canvas, plot, values, primaryColor, secondaryColor, timelineMs, alphaInt
                )
                ChartType.HEAT_MATRIX -> VideoMotionChartsStudio.drawHeatMatrix(
                    canvas, plot, values, chart.labels, primaryColor, secondaryColor, drawProgress, alphaInt, typeface
                )
            }
        }

        canvas.restore()
    }

    private fun drawSubtleGrid(canvas: Canvas, plot: RectF, alphaInt: Int) {
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.20f).roundToInt(), 255, 255, 255)
            strokeWidth = max(1.2f, plot.height() * 0.008f)
            pathEffect = DashPathEffect(floatArrayOf(6f, 8f), 0f)
        }
        for (i in 0..3) {
            val y = plot.top + plot.height() * (i / 3f)
            canvas.drawLine(plot.left, y, plot.right, y, gridPaint)
        }
    }

    private fun drawLineChart(
        canvas: Canvas,
        plot: RectF,
        values: List<Double>,
        labels: List<String>,
        color: Int,
        arrowDir: ChartArrowDirection,
        drawProgress: Float,
        alphaInt: Int,
        typeface: Typeface,
        showValues: Boolean,
        prefix: String,
        suffix: String,
        compact: Boolean
    ) {
        if (values.size < 2) return
        val minVal = values.minOrNull() ?: 0.0
        val maxVal = values.maxOrNull() ?: 1.0
        val range = (maxVal - minVal).takeIf { it > 0.0001 } ?: 1.0
        val padFrac = 0.14f
        val usableH = plot.height() * (1f - padFrac * 2f)

        val pts = values.mapIndexed { idx, v ->
            val fx = idx.toFloat() / (values.size - 1).toFloat()
            val fy = ((v - minVal) / range).toFloat()
            val px = plot.left + fx * plot.width()
            val py = (plot.bottom - plot.height() * padFrac) - fy * usableH
            px to py
        }

        // Smooth cubic path through data points
        val fullPath = Path().apply {
            moveTo(pts.first().first, pts.first().second)
            for (i in 0 until pts.lastIndex) {
                val p0 = pts[i]
                val p1 = pts[i + 1]
                val midX = (p0.first + p1.first) * 0.5f
                cubicTo(midX, p0.second, midX, p1.second, p1.first, p1.second)
            }
        }

        val pm = PathMeasure(fullPath, false)
        val totalLen = pm.length
        if (totalLen <= 1f) return
        val curLen = totalLen * drawProgress.coerceIn(0.01f, 1f)
        val partialPath = Path()
        pm.getSegment(0f, curLen, partialPath, true)

        val pos = FloatArray(2)
        val tan = FloatArray(2)
        pm.getPosTan(curLen, pos, tan)

        // Gradient fill beneath revealed segment
        val fillPath = Path(partialPath).apply {
            lineTo(pos[0], plot.bottom)
            lineTo(pts.first().first, plot.bottom)
            close()
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, plot.top, 0f, plot.bottom,
                intArrayOf(withAlpha(color, (alphaInt * 0.42f).roundToInt()), Color.argb(0, Color.red(color), Color.green(color), Color.blue(color))),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(fillPath, fillPaint)

        // Soft neon glow behind line
        val strokeW = max(4f, min(plot.width(), plot.height()) * if (compact) 0.032f else 0.038f)
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeW * 2.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = withAlpha(color, (alphaInt * 0.42f).roundToInt())
            maskFilter = BlurMaskFilter(strokeW * 1.8f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawPath(partialPath, glowPaint)

        // Crisp main stroke
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = withAlpha(lighten(color, 0.14f), alphaInt)
        }
        canvas.drawPath(partialPath, linePaint)

        // Animated leading dot or directional arrowhead
        if (arrowDir == ChartArrowDirection.UP || arrowDir == ChartArrowDirection.DOWN) {
            val angleDeg = Math.toDegrees(atan2(tan[1].toDouble(), tan[0].toDouble())).toFloat()
            drawArrowHead(canvas, pos[0], pos[1], angleDeg, strokeW * 3.4f, withAlpha(lighten(color, 0.22f), alphaInt))
        } else {
            val dotR = strokeW * 1.55f
            canvas.drawCircle(pos[0], pos[1], dotR * 1.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = withAlpha(color, (alphaInt * 0.40f).roundToInt())
            })
            canvas.drawCircle(pos[0], pos[1], dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = withAlpha(Color.WHITE, alphaInt)
            })
        }

        // Dynamic live value badge near tip
        if (showValues && !compact) {
            val rawCurVal = values.first() + (values.last() - values.first()) * drawProgress
            val valText = formatMetric(rawCurVal, prefix, suffix)
            val vPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = withAlpha(Color.WHITE, alphaInt)
                textSize = max(14f, min(plot.width() * 0.08f, plot.height() * 0.15f))
                this.typeface = typeface
                textAlign = Paint.Align.CENTER
                setShadowLayer(4f, 0f, 1f, Color.argb((alphaInt * 0.8f).roundToInt(), 0, 0, 0))
            }
            val ly = (pos[1] - strokeW * 3.5f).coerceIn(plot.top + vPaint.textSize, plot.bottom - 6f)
            val lx = pos[0].coerceIn(plot.left + 26f, plot.right - 26f)
            canvas.drawText(valText, lx, ly, vPaint)
        }

        if (labels.isNotEmpty() && !compact) {
            drawBottomLabels(canvas, plot, labels, alphaInt, typeface)
        }
    }

    private fun drawVerticalBars(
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
        prefix: String,
        suffix: String
    ) {
        if (values.isEmpty()) return
        val maxVal = (values.maxOrNull() ?: 1.0).coerceAtLeast(0.001)
        val count = values.size
        val slotW = plot.width() / count
        val barW = slotW * 0.62f
        val barRadius = min(barW * 0.25f, 12f)

        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, alphaInt)
            textSize = max(13f, min(slotW * 0.28f, plot.height() * 0.13f))
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
        }

        values.forEachIndexed { idx, v ->
            val staggerStart = (idx.toFloat() / max(1, count)) * 0.45f
            val localP = easeOutBack(((drawProgress - staggerStart) / 0.55f).coerceIn(0f, 1f)).coerceAtLeast(0f)
            val hFrac = (v / maxVal).toFloat().coerceIn(0.04f, 1f) * localP
            val bh = plot.height() * 0.84f * hFrac
            val cx = plot.left + slotW * (idx + 0.5f)
            val bRect = RectF(cx - barW * 0.5f, plot.bottom - bh, cx + barW * 0.5f, plot.bottom)
            val cTop = if (idx == values.lastIndex) lighten(primaryColor, 0.2f) else primaryColor
            val cBot = if (v < 0) secondaryColor else darken(primaryColor, 0.35f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(bRect.left, bRect.top, bRect.left, bRect.bottom, intArrayOf(withAlpha(cTop, alphaInt), withAlpha(cBot, alphaInt)), null, Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(bRect, barRadius, barRadius, paint)
            if (showValues && localP > 0.25f) {
                canvas.drawText(formatMetric(v * localP, prefix, suffix), cx, bRect.top - 6f, valPaint)
            }
        }
        if (labels.isNotEmpty()) {
            drawBottomLabels(canvas, plot, labels, alphaInt, typeface)
        }
    }

    private fun drawHorizontalBars(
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
        prefix: String,
        suffix: String
    ) {
        if (values.isEmpty()) return
        val maxVal = (values.maxOrNull() ?: 1.0).coerceAtLeast(0.001)
        val count = values.size
        val rowH = plot.height() / count
        val barH = rowH * 0.48f
        val lblSize = max(13f, min(rowH * 0.34f, plot.width() * 0.055f))
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, alphaInt)
            textSize = lblSize
            this.typeface = typeface
        }
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.22f).roundToInt(), 255, 255, 255)
        }

        values.forEachIndexed { idx, v ->
            val stagger = (idx.toFloat() / max(1, count)) * 0.38f
            val localP = easeOutCubic(((drawProgress - stagger) / 0.62f).coerceIn(0f, 1f))
            val cy = plot.top + rowH * (idx + 0.5f)
            val lbl = labels.getOrNull(idx).orEmpty()
            val lblAreaW = if (lbl.isNotBlank()) plot.width() * 0.28f else 0f
            val barLeft = plot.left + lblAreaW
            val barMaxW = (plot.right - barLeft - (if (showValues) plot.width() * 0.16f else 0f)).coerceAtLeast(24f)
            val trackRect = RectF(barLeft, cy - barH * 0.5f, barLeft + barMaxW, cy + barH * 0.5f)
            canvas.drawRoundRect(trackRect, barH * 0.5f, barH * 0.5f, trackPaint)

            val fillW = max(barH, barMaxW * (v / maxVal).toFloat().coerceIn(0f, 1f) * localP)
            val fillRect = RectF(barLeft, cy - barH * 0.5f, barLeft + fillW, cy + barH * 0.5f)
            val col = if (idx == 0) primaryColor else lerpColor(primaryColor, secondaryColor, idx / max(1f, count.toFloat()))
            canvas.drawRoundRect(fillRect, barH * 0.5f, barH * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(col, alphaInt)
            })
            if (lbl.isNotBlank()) {
                textPaint.textAlign = Paint.Align.LEFT
                canvas.drawText(lbl.take(12), plot.left, cy + lblSize * 0.35f, textPaint)
            }
            if (showValues) {
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(formatMetric(v * localP, prefix, suffix), plot.right, cy + lblSize * 0.35f, textPaint)
            }
        }
    }

    private fun drawDualCompareBars(
        canvas: Canvas,
        plot: RectF,
        values: List<Double>,
        labels: List<String>,
        primaryColor: Int,
        secondaryColor: Int,
        drawProgress: Float,
        alphaInt: Int,
        typeface: Typeface,
        prefix: String,
        suffix: String
    ) {
        val a = values.getOrElse(0) { 40.0 }
        val b = values.getOrElse(1) { 88.0 }
        val maxV = max(a, b).coerceAtLeast(0.001)
        val lblA = labels.getOrElse(0) { "A" }
        val lblB = labels.getOrElse(1) { "B" }
        val slotW = plot.width() * 0.5f
        val barW = slotW * 0.54f
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, alphaInt)
            textSize = max(16f, min(slotW * 0.22f, plot.height() * 0.16f))
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
        }

        listOf(Triple(0, a, secondaryColor to lblA), Triple(1, b, primaryColor to lblB)).forEach { (idx, v, meta) ->
            val (col, lbl) = meta
            val localP = easeOutBack(((drawProgress - idx * 0.20f) / 0.72f).coerceIn(0f, 1f)).coerceAtLeast(0f)
            val bh = plot.height() * 0.78f * (v / maxV).toFloat().coerceIn(0.06f, 1f) * localP
            val cx = plot.left + slotW * (idx + 0.5f)
            val r = RectF(cx - barW * 0.5f, plot.bottom - bh, cx + barW * 0.5f, plot.bottom)
            canvas.drawRoundRect(r, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(r.left, r.top, r.left, r.bottom, intArrayOf(withAlpha(lighten(col, 0.2f), alphaInt), withAlpha(darken(col, 0.28f), alphaInt)), null, Shader.TileMode.CLAMP)
            })
            if (localP > 0.2f) {
                canvas.drawText(formatMetric(v * localP, prefix, suffix), cx, r.top - 8f, valPaint)
            }
            val lp = Paint(valPaint).apply { textSize = valPaint.textSize * 0.72f }
            canvas.drawText(lbl.take(10), cx, plot.bottom + lp.textSize * 1.15f, lp)
        }
    }

    private fun drawDonutProgress(
        canvas: Canvas,
        plot: RectF,
        values: List<Double>,
        labels: List<String>,
        color: Int,
        drawProgress: Float,
        alphaInt: Int,
        typeface: Typeface,
        prefix: String,
        suffix: String
    ) {
        val target = values.getOrElse(0) { 75.0 }
        val maxVal = values.getOrElse(1) { 100.0 }.coerceAtLeast(1.0)
        val frac = (target / maxVal).toFloat().coerceIn(0f, 1f) * drawProgress
        val size = min(plot.width(), plot.height()) * 0.88f
        val strokeW = max(10f, size * 0.14f)
        val cx = plot.centerX()
        val cy = plot.centerY()
        val oval = RectF(cx - size * 0.5f + strokeW * 0.5f, cy - size * 0.5f + strokeW * 0.5f, cx + size * 0.5f - strokeW * 0.5f, cy + size * 0.5f - strokeW * 0.5f)

        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeW
            this.color = Color.argb((alphaInt * 0.24f).roundToInt(), 255, 255, 255)
        }
        canvas.drawArc(oval, 0f, 360f, false, track)

        val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            this.color = withAlpha(color, alphaInt)
        }
        canvas.drawArc(oval, -90f, 360f * frac, false, arc)

        val numStr = formatMetric(target * drawProgress, prefix, suffix.ifBlank { "%" })
        val pNum = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = withAlpha(Color.WHITE, alphaInt)
            textSize = size * 0.26f
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(numStr, cx, cy + pNum.textSize * 0.30f, pNum)
        val lbl = labels.firstOrNull().orEmpty()
        if (lbl.isNotBlank()) {
            val pLbl = Paint(pNum).apply {
                textSize = size * 0.12f
                this.color = Color.argb((alphaInt * 0.78f).roundToInt(), 220, 230, 245)
            }
            canvas.drawText(lbl, cx, cy + pNum.textSize * 0.30f + pLbl.textSize * 1.2f, pLbl)
        }
    }

    private fun drawSemiGauge(
        canvas: Canvas,
        plot: RectF,
        values: List<Double>,
        primaryColor: Int,
        secondaryColor: Int,
        drawProgress: Float,
        alphaInt: Int,
        typeface: Typeface,
        prefix: String,
        suffix: String
    ) {
        val target = values.getOrElse(0) { 70.0 }
        val maxVal = values.getOrElse(1) { 100.0 }.coerceAtLeast(1.0)
        val frac = (target / maxVal).toFloat().coerceIn(0f, 1f) * drawProgress
        val r = min(plot.width() * 0.44f, plot.height() * 0.78f)
        val strokeW = max(10f, r * 0.18f)
        val cx = plot.centerX()
        val cy = plot.bottom - strokeW * 0.7f
        val oval = RectF(cx - r, cy - r, cx + r, cy + r)

        canvas.drawArc(oval, 180f, 180f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            color = Color.argb((alphaInt * 0.24f).roundToInt(), 255, 255, 255)
        })
        val sweepColor = lerpColor(secondaryColor, primaryColor, frac)
        canvas.drawArc(oval, 180f, 180f * frac, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            color = withAlpha(sweepColor, alphaInt)
        })

        // Needle
        val rad = Math.toRadians((180f + 180f * frac).toDouble())
        val nx = cx + (cos(rad) * (r * 0.76f)).toFloat()
        val ny = cy + (sin(rad) * (r * 0.76f)).toFloat()
        canvas.drawLine(cx, cy, nx, ny, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, alphaInt)
            this.strokeWidth = max(4f, strokeW * 0.26f)
            strokeCap = Paint.Cap.ROUND
        })
        canvas.drawCircle(cx, cy, strokeW * 0.36f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(sweepColor, alphaInt)
        })
        val pNum = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, alphaInt)
            textSize = r * 0.36f
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(formatMetric(target * drawProgress, prefix, suffix), cx, cy - r * 0.22f, pNum)
    }

    private fun drawCandlestickChart(
        canvas: Canvas,
        plot: RectF,
        values: List<Double>,
        bullColor: Int,
        bearColor: Int,
        arrowDir: ChartArrowDirection,
        drawProgress: Float,
        alphaInt: Int
    ) {
        if (values.size < 2) return
        val minV = values.minOrNull() ?: 0.0
        val maxV = values.maxOrNull() ?: 1.0
        val range = (maxV - minV).takeIf { it > 0.001 } ?: 1.0
        val count = values.size
        val slotW = plot.width() / count
        val bodyW = slotW * 0.50f
        val visible = max(1, (count * drawProgress).roundToInt())

        for (i in 0 until visible) {
            val open = if (i == 0) values[0] else values[i - 1]
            val close = values[i]
            val isBull = close >= open
            val c = if (isBull) bullColor else bearColor
            val cx = plot.left + slotW * (i + 0.5f)
            val yOpen = plot.bottom - ((open - minV) / range).toFloat() * plot.height() * 0.85f - plot.height() * 0.07f
            val yClose = plot.bottom - ((close - minV) / range).toFloat() * plot.height() * 0.85f - plot.height() * 0.07f
            val top = min(yOpen, yClose)
            val bot = max(yOpen, yClose).coerceAtLeast(top + 6f)
            val wickPad = plot.height() * 0.08f
            canvas.drawLine(cx, (top - wickPad).coerceAtLeast(plot.top), cx, (bot + wickPad).coerceAtMost(plot.bottom), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(c, alphaInt)
                strokeWidth = max(2.5f, bodyW * 0.14f)
            })
            canvas.drawRoundRect(RectF(cx - bodyW * 0.5f, top, cx + bodyW * 0.5f, bot), 4f, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(c, alphaInt)
            })
        }

        if (arrowDir == ChartArrowDirection.DOWN || arrowDir == ChartArrowDirection.UP) {
            val isDown = arrowDir == ChartArrowDirection.DOWN
            val ax1 = plot.left + plot.width() * 0.15f
            val ay1 = if (isDown) plot.top + plot.height() * 0.18f else plot.bottom - plot.height() * 0.18f
            val ax2 = plot.left + plot.width() * (0.15f + 0.72f * drawProgress)
            val ay2 = if (isDown) {
                plot.top + plot.height() * (0.18f + 0.64f * drawProgress)
            } else {
                plot.bottom - plot.height() * (0.18f + 0.64f * drawProgress)
            }
            val arrowColor = withAlpha(if (isDown) bearColor else bullColor, alphaInt)
            canvas.drawLine(ax1, ay1, ax2, ay2, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = arrowColor
                strokeWidth = max(5f, plot.height() * 0.038f)
                strokeCap = Paint.Cap.ROUND
            })
            val deg = Math.toDegrees(atan2((ay2 - ay1).toDouble(), (ax2 - ax1).toDouble())).toFloat()
            drawArrowHead(canvas, ax2, ay2, deg, max(16f, plot.height() * 0.12f), arrowColor)
        }
    }

    private fun drawBottomLabels(canvas: Canvas, plot: RectF, labels: List<String>, alphaInt: Int, typeface: Typeface) {
        val count = labels.size
        val step = plot.width() / count
        val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.75f).roundToInt(), 215, 224, 240)
            textSize = max(12f, min(step * 0.24f, 20f))
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
        }
        labels.forEachIndexed { idx, s ->
            canvas.drawText(s.take(6), plot.left + step * (idx + 0.5f), plot.bottom + lp.textSize * 1.15f, lp)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 2. PATHMEASURE DRAW-ON SHAPES & ANNOTATIONS (X, CHECK, CIRCLE, ARROWS, STRIKE, PULSE, ...)
    // ---------------------------------------------------------------------------------------------

    fun drawAnimatedShape(
        canvas: Canvas,
        w: Float,
        h: Float,
        shape: DrawOnShapeItem,
        timelineMs: Long,
        resolvedStartMs: Long,
        resolvedEndMs: Long
    ) {
        val dur = max(1L, resolvedEndMs - resolvedStartMs)
        val elapsed = (timelineMs - resolvedStartMs).coerceAtLeast(0L)
        val drawDur = min(shape.drawDurationMs, dur).coerceAtLeast(120L)
        val drawT = easeOutCubic((elapsed.toFloat() / drawDur.toFloat()).coerceIn(0f, 1f))
        val exitWin = min(260L, dur / 4L).coerceAtLeast(50L)
        val exitFade = easeOutCubic(((resolvedEndMs - timelineMs).toFloat() / exitWin.toFloat()).coerceIn(0f, 1f))
        val alphaInt = (exitFade * 255f).roundToInt().coerceIn(0, 255)
        if (alphaInt <= 2) return

        val color = parseColor(shape.colorHex, Color.rgb(255, 71, 87))
        val strokeW = max(5f, min(w, h) * shape.strokeWidthFraction)
        val cx = w * shape.xFraction
        val cy = h * shape.yFraction
        val boxW = w * shape.widthFraction
        val boxH = h * shape.heightFraction
        val halfW = boxW * 0.5f
        val halfH = boxH * 0.5f

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = withAlpha(color, alphaInt)
        }
        val glowPaint = if (shape.glowEnabled) Paint(strokePaint).apply {
            this.strokeWidth = strokeW * 2.4f
            this.color = withAlpha(color, (alphaInt * 0.42f).roundToInt())
            maskFilter = BlurMaskFilter(strokeW * 1.4f, BlurMaskFilter.Blur.NORMAL)
        } else null

        canvas.save()
        if (kotlin.math.abs(shape.rotationDegrees) > 0.1f) {
            canvas.rotate(shape.rotationDegrees, cx, cy)
        }

        when (shape.shapeType) {
            DrawOnShapeType.CROSS_OUT_X -> {
                // Two staggered diagonal strokes sketching an energetic X
                val p1 = Path().apply {
                    moveTo(cx - halfW, cy - halfH)
                    lineTo(cx + halfW, cy + halfH)
                }
                val p2 = Path().apply {
                    moveTo(cx + halfW, cy - halfH)
                    lineTo(cx - halfW, cy + halfH)
                }
                val t1 = (drawT / 0.52f).coerceIn(0f, 1f)
                val t2 = ((drawT - 0.42f) / 0.58f).coerceIn(0f, 1f)
                drawPartialPath(canvas, p1, t1, strokePaint, glowPaint)
                drawPartialPath(canvas, p2, t2, strokePaint, glowPaint)
            }
            DrawOnShapeType.CHECKMARK -> {
                val p = Path().apply {
                    moveTo(cx - halfW * 0.72f, cy + halfH * 0.05f)
                    lineTo(cx - halfW * 0.18f, cy + halfH * 0.62f)
                    lineTo(cx + halfW * 0.76f, cy - halfH * 0.58f)
                }
                drawPartialPath(canvas, p, drawT, strokePaint, glowPaint)
            }
            DrawOnShapeType.CIRCLE_LOOP -> {
                val oval = RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
                val p = Path().apply {
                    addArc(oval, -110f, 385f)
                }
                drawPartialPath(canvas, p, drawT, strokePaint, glowPaint)
            }
            DrawOnShapeType.UNDERLINE_SWEEP -> {
                val p = Path().apply {
                    moveTo(cx - halfW, cy + halfH * 0.15f)
                    quadTo(cx, cy - halfH * 0.25f, cx + halfW, cy + halfH * 0.05f)
                }
                drawPartialPath(canvas, p, drawT, strokePaint, glowPaint)
            }
            DrawOnShapeType.STRIKETHROUGH -> {
                val p = Path().apply {
                    moveTo(cx - halfW, cy + halfH * 0.12f)
                    lineTo(cx + halfW, cy - halfH * 0.12f)
                }
                drawPartialPath(canvas, p, drawT, strokePaint, glowPaint)
            }
            DrawOnShapeType.ARROW_CURVED -> {
                val tx = w * shape.targetXFraction
                val ty = h * shape.targetYFraction
                val endX = if (kotlin.math.abs(tx - cx) < 8f && kotlin.math.abs(ty - cy) < 8f) cx + boxW else tx
                val endY = if (kotlin.math.abs(tx - cx) < 8f && kotlin.math.abs(ty - cy) < 8f) cy - boxH * 0.6f else ty
                val ctrlX = (cx + endX) * 0.5f - (endY - cy) * 0.28f
                val ctrlY = (cy + endY) * 0.5f - kotlin.math.abs(endX - cx) * 0.22f
                val p = Path().apply {
                    moveTo(cx, cy)
                    quadTo(ctrlX, ctrlY, endX, endY)
                }
                drawPartialPathWithArrow(canvas, p, drawT, strokePaint, glowPaint, strokeW * 3.0f, withAlpha(color, alphaInt))
            }
            DrawOnShapeType.ARROW_STRAIGHT -> {
                val tx = w * shape.targetXFraction
                val ty = h * shape.targetYFraction
                val endX = if (kotlin.math.abs(tx - cx) < 8f && kotlin.math.abs(ty - cy) < 8f) cx + boxW else tx
                val endY = if (kotlin.math.abs(tx - cx) < 8f && kotlin.math.abs(ty - cy) < 8f) cy else ty
                val p = Path().apply {
                    moveTo(cx, cy)
                    lineTo(endX, endY)
                }
                drawPartialPathWithArrow(canvas, p, drawT, strokePaint, glowPaint, strokeW * 3.0f, withAlpha(color, alphaInt))
            }
            DrawOnShapeType.ARROW_DECLINE -> {
                val p = Path().apply {
                    moveTo(cx - halfW, cy - halfH)
                    lineTo(cx - halfW * 0.28f, cy - halfH * 0.12f)
                    lineTo(cx + halfW * 0.08f, cy - halfH * 0.38f)
                    lineTo(cx + halfW, cy + halfH)
                }
                drawPartialPathWithArrow(canvas, p, drawT, strokePaint, glowPaint, strokeW * 3.4f, withAlpha(color, alphaInt))
            }
            DrawOnShapeType.ARROW_RISE -> {
                val p = Path().apply {
                    moveTo(cx - halfW, cy + halfH)
                    lineTo(cx - halfW * 0.28f, cy + halfH * 0.18f)
                    lineTo(cx + halfW * 0.08f, cy + halfH * 0.42f)
                    lineTo(cx + halfW, cy - halfH)
                }
                drawPartialPathWithArrow(canvas, p, drawT, strokePaint, glowPaint, strokeW * 3.4f, withAlpha(color, alphaInt))
            }
            DrawOnShapeType.BRACKET_HIGHLIGHT -> {
                val p = Path().apply {
                    moveTo(cx - halfW * 0.7f, cy - halfH)
                    lineTo(cx - halfW, cy - halfH)
                    lineTo(cx - halfW, cy + halfH)
                    lineTo(cx - halfW * 0.7f, cy + halfH)
                }
                val p2 = Path().apply {
                    moveTo(cx + halfW * 0.7f, cy - halfH)
                    lineTo(cx + halfW, cy - halfH)
                    lineTo(cx + halfW, cy + halfH)
                    lineTo(cx + halfW * 0.7f, cy + halfH)
                }
                drawPartialPath(canvas, p, drawT, strokePaint, glowPaint)
                drawPartialPath(canvas, p2, drawT, strokePaint, glowPaint)
            }
            DrawOnShapeType.RECTANGLE_BOX -> {
                val r = min(boxW, boxH) * 0.12f
                val p = Path().apply {
                    addRoundRect(RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH), r, r, Path.Direction.CW)
                }
                if (shape.filled && drawT > 0.5f) {
                    val fillAlpha = (((drawT - 0.5f) / 0.5f) * alphaInt * 0.18f).roundToInt()
                    canvas.drawRoundRect(RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.color = withAlpha(color, fillAlpha)
                    })
                }
                drawPartialPath(canvas, p, drawT, strokePaint, glowPaint)
            }
            DrawOnShapeType.PLUS_BURST -> {
                val r = min(halfW, halfH)
                for (i in 0 until 6) {
                    val ang = Math.toRadians((i * 60.0) - 30.0)
                    val px = cx + (cos(ang) * r * drawT).toFloat()
                    val py = cy + (sin(ang) * r * drawT).toFloat()
                    val arm = max(8f, r * 0.18f) * (1f - drawT * 0.25f)
                    val p = Path().apply {
                        moveTo(px - arm, py); lineTo(px + arm, py)
                        moveTo(px, py - arm); lineTo(px, py + arm)
                    }
                    canvas.drawPath(p, strokePaint)
                }
            }
            DrawOnShapeType.WARNING_TRIANGLE -> {
                val p = Path().apply {
                    moveTo(cx, cy - halfH)
                    lineTo(cx + halfW, cy + halfH)
                    lineTo(cx - halfW, cy + halfH)
                    close()
                }
                drawPartialPath(canvas, p, drawT, strokePaint, glowPaint)
                if (drawT > 0.65f) {
                    val exAlpha = (((drawT - 0.65f) / 0.35f) * alphaInt).roundToInt()
                    val ex = Paint(strokePaint).apply { this.color = withAlpha(color, exAlpha) }
                    canvas.drawLine(cx, cy - halfH * 0.25f, cx, cy + halfH * 0.32f, ex)
                    canvas.drawCircle(cx, cy + halfH * 0.62f, strokeW * 0.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.color = withAlpha(color, exAlpha)
                    })
                }
            }
            DrawOnShapeType.HEARTBEAT_PULSE -> {
                val p = Path().apply {
                    moveTo(cx - halfW, cy)
                    lineTo(cx - halfW * 0.45f, cy)
                    lineTo(cx - halfW * 0.28f, cy - halfH * 0.35f)
                    lineTo(cx - halfW * 0.10f, cy + halfH * 0.85f)
                    lineTo(cx + halfW * 0.12f, cy - halfH * 0.95f)
                    lineTo(cx + halfW * 0.32f, cy + halfH * 0.42f)
                    lineTo(cx + halfW * 0.46f, cy)
                    lineTo(cx + halfW, cy)
                }
                drawPartialPath(canvas, p, drawT, strokePaint, glowPaint)
            }
            DrawOnShapeType.TAP_RIPPLE -> {
                VideoCore15EffectsRenderer.drawTapRippleShape(
                    canvas = canvas,
                    cx = cx,
                    cy = cy,
                    radiusBase = min(halfW, halfH).coerceAtLeast(18f),
                    color = color,
                    alphaInt = alphaInt,
                    elapsedMs = (timelineMs - resolvedStartMs).coerceAtLeast(0L)
                )
            }
            DrawOnShapeType.POINTER_CLICK_ARROW -> {
                val tx = if (kotlin.math.abs(shape.targetXFraction - shape.xFraction) > 0.01f || kotlin.math.abs(shape.targetYFraction - shape.yFraction) > 0.01f) {
                    w * shape.targetXFraction
                } else {
                    cx + halfW
                }
                val ty = if (kotlin.math.abs(shape.targetXFraction - shape.xFraction) > 0.01f || kotlin.math.abs(shape.targetYFraction - shape.yFraction) > 0.01f) {
                    h * shape.targetYFraction
                } else {
                    cy
                }
                VideoCore15EffectsRenderer.drawPointerClickArrowShape(
                    canvas = canvas,
                    startX = cx,
                    startY = cy,
                    endX = tx,
                    endY = ty,
                    strokeWidth = strokeW,
                    color = color,
                    glowPaint = glowPaint,
                    drawT = drawT,
                    elapsedMs = (timelineMs - resolvedStartMs).coerceAtLeast(0L),
                    alphaInt = alphaInt
                )
            }
            DrawOnShapeType.SWIPE_GESTURE,
            DrawOnShapeType.DOUBLE_TAP_HEART,
            DrawOnShapeType.MAGNIFIER_LOUPE,
            DrawOnShapeType.HAND_DRAWN_STAR,
            DrawOnShapeType.STEP_CONNECTOR,
            DrawOnShapeType.BRACKET_CURLY -> {
                VideoMotionShapesStudio.drawStudioShape(
                    canvas = canvas,
                    type = shape.shapeType,
                    cx = cx,
                    cy = cy,
                    halfW = halfW,
                    halfH = halfH,
                    targetX = w * shape.targetXFraction,
                    targetY = h * shape.targetYFraction,
                    strokePaint = strokePaint,
                    glowPaint = glowPaint,
                    color = color,
                    drawT = drawT,
                    alphaInt = alphaInt,
                    elapsedMs = (timelineMs - resolvedStartMs).coerceAtLeast(0L)
                )
            }
        }
        canvas.restore()
    }

    private fun drawPartialPath(canvas: Canvas, path: Path, progress: Float, stroke: Paint, glow: Paint?) {
        if (progress <= 0.01f) return
        val pm = PathMeasure(path, false)
        val out = Path()
        pm.getSegment(0f, pm.length * progress.coerceIn(0f, 1f), out, true)
        if (glow != null) canvas.drawPath(out, glow)
        canvas.drawPath(out, stroke)
    }

    private fun drawPartialPathWithArrow(
        canvas: Canvas,
        path: Path,
        progress: Float,
        stroke: Paint,
        glow: Paint?,
        headSize: Float,
        headColor: Int
    ) {
        if (progress <= 0.01f) return
        val pm = PathMeasure(path, false)
        val len = pm.length * progress.coerceIn(0f, 1f)
        val out = Path()
        pm.getSegment(0f, len, out, true)
        if (glow != null) canvas.drawPath(out, glow)
        canvas.drawPath(out, stroke)
        val pos = FloatArray(2)
        val tan = FloatArray(2)
        pm.getPosTan(len, pos, tan)
        val deg = Math.toDegrees(atan2(tan[1].toDouble(), tan[0].toDouble())).toFloat()
        drawArrowHead(canvas, pos[0], pos[1], deg, headSize, headColor)
    }

    private fun drawArrowHead(canvas: Canvas, tipX: Float, tipY: Float, angleDeg: Float, size: Float, color: Int) {
        val p = Path().apply {
            moveTo(size * 0.35f, 0f)
            lineTo(-size * 0.85f, -size * 0.56f)
            lineTo(-size * 0.55f, 0f)
            lineTo(-size * 0.85f, size * 0.56f)
            close()
        }
        canvas.save()
        canvas.translate(tipX, tipY)
        canvas.rotate(angleDeg)
        canvas.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        canvas.restore()
    }

    // ---------------------------------------------------------------------------------------------
    // 3. CALLOUT STATE STAMPS (MULTI-STAGE CARD CHOREOGRAPHY: ENTER -> HOLD -> STAMP -> SYNCED EXIT)
    // ---------------------------------------------------------------------------------------------

    fun computeStampDimFactor(callout: TextCalloutItem, timelineMs: Long): Float {
        if (callout.stampType == CalloutStateStamp.NONE || !callout.dimOnStamp) return 1f
        if (callout.stampType !in setOf(CalloutStateStamp.REJECT_X, CalloutStateStamp.STRIKETHROUGH, CalloutStateStamp.DIM_OUT)) return 1f
        val stampStart = callout.resolvedStampTimeMs()
        if (timelineMs <= stampStart) return 1f
        val t = easeOutCubic(((timelineMs - stampStart).toFloat() / 280f).coerceIn(0f, 1f))
        return 1f - 0.38f * t
    }

    fun drawCalloutStateStamp(
        canvas: Canvas,
        boxRect: RectF,
        callout: TextCalloutItem,
        timelineMs: Long,
        baseAlpha: Int
    ) {
        if (callout.stampType == CalloutStateStamp.NONE) return
        val stampStart = callout.resolvedStampTimeMs()
        if (timelineMs < stampStart) return
        val elapsed = (timelineMs - stampStart).toFloat()
        val drawT = easeOutCubic((elapsed / 360f).coerceIn(0f, 1f))
        val stampColor = parseColor(callout.stampColorHex, Color.rgb(255, 71, 87))
        val strokeW = max(7f, min(boxRect.width(), boxRect.height()) * 0.085f)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = withAlpha(stampColor, baseAlpha)
        }
        val glow = Paint(paint).apply {
            this.strokeWidth = strokeW * 2.2f
            color = withAlpha(stampColor, (baseAlpha * 0.45f).roundToInt())
            maskFilter = BlurMaskFilter(strokeW * 1.3f, BlurMaskFilter.Blur.NORMAL)
        }

        when (callout.stampType) {
            CalloutStateStamp.REJECT_X -> {
                val padX = boxRect.width() * 0.14f
                val padY = boxRect.height() * 0.14f
                val p1 = Path().apply {
                    moveTo(boxRect.left + padX, boxRect.top + padY)
                    lineTo(boxRect.right - padX, boxRect.bottom - padY)
                }
                val p2 = Path().apply {
                    moveTo(boxRect.right - padX, boxRect.top + padY)
                    lineTo(boxRect.left + padX, boxRect.bottom - padY)
                }
                drawPartialPath(canvas, p1, (drawT / 0.52f).coerceIn(0f, 1f), paint, glow)
                drawPartialPath(canvas, p2, ((drawT - 0.42f) / 0.58f).coerceIn(0f, 1f), paint, glow)
            }
            CalloutStateStamp.STRIKETHROUGH -> {
                val p = Path().apply {
                    moveTo(boxRect.left - boxRect.width() * 0.03f, boxRect.centerY() + boxRect.height() * 0.10f)
                    lineTo(boxRect.right + boxRect.width() * 0.03f, boxRect.centerY() - boxRect.height() * 0.10f)
                }
                drawPartialPath(canvas, p, drawT, paint, glow)
            }
            CalloutStateStamp.APPROVE_CHECK -> {
                val badgeR = min(boxRect.width(), boxRect.height()) * 0.28f
                val bx = boxRect.right - badgeR * 0.35f
                val by = boxRect.top + badgeR * 0.35f
                val checkCol = if (callout.stampColorHex.equals("#FF4757", true)) Color.rgb(0, 229, 163) else stampColor
                val s = easeOutBack(drawT)
                canvas.save()
                canvas.scale(s, s, bx, by)
                canvas.drawCircle(bx, by, badgeR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(checkCol, baseAlpha) })
                val ck = Path().apply {
                    moveTo(bx - badgeR * 0.42f, by + badgeR * 0.04f)
                    lineTo(bx - badgeR * 0.10f, by + badgeR * 0.36f)
                    lineTo(bx + badgeR * 0.44f, by - badgeR * 0.30f)
                }
                canvas.drawPath(ck, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(4f, badgeR * 0.22f)
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    color = withAlpha(Color.WHITE, baseAlpha)
                })
                canvas.restore()
            }
            CalloutStateStamp.HIGHLIGHT_PULSE -> {
                val pulse = 0.55f + 0.45f * sin(elapsed * 0.014f)
                val r = min(boxRect.width(), boxRect.height()) * 0.2f
                val pad = strokeW * 0.8f * pulse
                val pulseRect = RectF(boxRect.left - pad, boxRect.top - pad, boxRect.right + pad, boxRect.bottom + pad)
                canvas.drawRoundRect(pulseRect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(4f, strokeW * 0.7f)
                    color = withAlpha(stampColor, (baseAlpha * pulse).roundToInt())
                    maskFilter = BlurMaskFilter(max(6f, strokeW), BlurMaskFilter.Blur.NORMAL)
                })
            }
            CalloutStateStamp.DIM_OUT, CalloutStateStamp.NONE -> Unit
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 4. TRUE KINETIC TYPOGRAPHY (WORD-BY-WORD ANIMATION + SOLO FLASH + STACKED IMPACT + RTL/LTR)
    // ---------------------------------------------------------------------------------------------

    fun drawKineticText(
        canvas: Canvas,
        w: Float,
        h: Float,
        item: KineticTextItem,
        timelineMs: Long,
        resolvedStartMs: Long,
        resolvedEndMs: Long,
        typeface: Typeface
    ) {
        val tokens = item.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return
        val dur = max(1L, resolvedEndMs - resolvedStartMs).toFloat()
        val p = ((timelineMs - resolvedStartMs).toFloat() / dur).coerceIn(0f, 1f)
        val exitWin = min(280f, dur * 0.22f).coerceAtLeast(60f)
        val globalExit = easeOutCubic(((resolvedEndMs - timelineMs).toFloat() / exitWin).coerceIn(0f, 1f))
        if (globalExit <= 0.02f) return

        val isRtl = SubtitleTimingHelpers.containsRtlScript(item.text)
        val primaryCol = parseColor(item.primaryColorHex, Color.WHITE)
        val accentCol = parseColor(item.accentColorHex, Color.rgb(255, 212, 59))
        val highlightSet = item.highlightWords.map { it.lowercase(Locale.ROOT).trim('!', '.', ',', '؟', '،', ':') }.toSet()
        val cx = w * item.xFraction
        val cy = h * item.yFraction

        if (item.mode == KineticTextMode.LIQUID_GLASS_HERO) {
            VideoCore15EffectsRenderer.drawLiquidGlassHeroKineticText(
                canvas, w, h, item, timelineMs, resolvedStartMs, resolvedEndMs, typeface
            )
            return
        }
        if (item.mode == KineticTextMode.TORN_PAPER_CUTOUT || item.mode == KineticTextMode.STOP_MOTION_BOIL) {
            VideoCore15EffectsRenderer.drawTornPaperCutoutKineticText(
                canvas, w, h, item, timelineMs, resolvedStartMs, resolvedEndMs, typeface
            )
            return
        }
        if (VideoMotionShapesStudio.drawStudioKineticText(
                canvas, w, h, item, timelineMs, resolvedStartMs, resolvedEndMs, typeface
            )
        ) {
            return
        }

        if (item.mode == KineticTextMode.WORD_BY_WORD_SOLO) {
            val slotDur = 1f / tokens.size.toFloat()
            val idx = (p / slotDur).toInt().coerceIn(0, tokens.lastIndex)
            val localP = ((p - idx * slotDur) / slotDur).coerceIn(0f, 1f)
            val enter = easeOutBack((localP / 0.24f).coerceIn(0f, 1f))
            val exit = if (localP > 0.72f) easeOutCubic(((1f - localP) / 0.28f).coerceIn(0f, 1f)) else 1f
            val alpha = (min(easeOutCubic((localP / 0.16f).coerceIn(0f, 1f)), exit) * globalExit * 255f).roundToInt().coerceIn(0, 255)
            val word = tokens[idx]
            val clean = word.lowercase(Locale.ROOT).trim('!', '.', ',', '؟', '،', ':')
            val isHi = highlightSet.contains(clean) || idx == tokens.lastIndex
            val fontSize = max(44f, min(w, h) * 0.105f) * item.fontScale
            drawSingleKineticWord(
                canvas, word, cx, cy, fontSize, if (isHi) accentCol else primaryCol,
                alpha, if (localP < 0.24f) enter else (0.94f + 0.06f * exit), typeface, item.backdrop
            )
            return
        }

        // Stacked impact / poster build or multi-line wrapped word-by-word choreography
        val baseSize = max(32f, min(w, h) * when (item.mode) {
            KineticTextMode.STACKED_IMPACT -> 0.072f
            else -> 0.056f
        }) * item.fontScale
        val maxW = w * item.maxWidthFraction
        val spaceW = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textSize = baseSize }.measureText(" ")
        val wordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = baseSize
            textAlign = Paint.Align.CENTER
        }

        // Build visual lines respecting RTL/LTR reading order
        val lines = if (item.mode == KineticTextMode.STACKED_IMPACT) {
            tokens.mapIndexed { idx, tok -> listOf(idx to tok) }
        } else {
            val built = mutableListOf<MutableList<Pair<Int, String>>>()
            var current = mutableListOf<Pair<Int, String>>()
            var curW = 0f
            tokens.forEachIndexed { idx, tok ->
                val tw = wordPaint.measureText(tok)
                if (current.isNotEmpty() && curW + spaceW + tw > maxW) {
                    built += current
                    current = mutableListOf(idx to tok)
                    curW = tw
                } else {
                    if (current.isNotEmpty()) curW += spaceW
                    current += idx to tok
                    curW += tw
                }
            }
            if (current.isNotEmpty()) built += current
            built
        }

        val lineH = baseSize * 1.32f
        val totalH = lines.size * lineH
        val topY = cy - totalH * 0.5f

        // Optional backdrop behind whole kinetic block
        if (item.backdrop != KineticBackdropMode.NONE) {
            val maxLineW = lines.maxOfOrNull { line ->
                line.sumOf { wordPaint.measureText(it.second).toDouble() }.toFloat() + max(0, line.size - 1) * spaceW
            } ?: baseSize * 3f
            val padX = baseSize * 0.55f
            val padY = baseSize * 0.35f
            val br = RectF(cx - maxLineW * 0.5f - padX, topY - padY, cx + maxLineW * 0.5f + padX, topY + totalH + padY * 0.7f)
            val bAlpha = (globalExit * 255f).roundToInt()
            when (item.backdrop) {
                KineticBackdropMode.SOFT_SCRIM -> canvas.drawRoundRect(br, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((bAlpha * 0.52f).roundToInt(), 8, 12, 20)
                })
                KineticBackdropMode.GLASS_PILL -> {
                    canvas.drawRoundRect(br, 28f, 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb((bAlpha * 0.44f).roundToInt(), 12, 16, 26)
                    })
                    canvas.drawRoundRect(br, 28f, 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 3f
                        color = Color.argb((bAlpha * 0.52f).roundToInt(), 255, 255, 255)
                    })
                }
                KineticBackdropMode.NEON_GLOW -> {
                    canvas.drawRoundRect(br, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 10f
                        color = withAlpha(accentCol, (bAlpha * 0.45f).roundToInt())
                        maskFilter = BlurMaskFilter(12f, BlurMaskFilter.Blur.NORMAL)
                    })
                    canvas.drawRoundRect(br, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb((bAlpha * 0.70f).roundToInt(), 8, 12, 22)
                    })
                }
                KineticBackdropMode.NONE -> Unit
            }
        }

        val staggerSpan = item.wordStaggerFraction.coerceIn(0.20f, 0.88f)
        val step = if (tokens.size <= 1) 0f else staggerSpan / tokens.size.toFloat()
        val revealDur = max(0.14f, 1f - staggerSpan).coerceAtMost(0.32f)

        lines.forEachIndexed { lineIdx, lineItems ->
            val orderedLine = if (isRtl) lineItems.reversed() else lineItems
            val lineW = orderedLine.sumOf { wordPaint.measureText(it.second).toDouble() }.toFloat() + max(0, orderedLine.size - 1) * spaceW
            var cursorX = cx - lineW * 0.5f
            val baseY = topY + lineIdx * lineH + baseSize * 0.92f

            orderedLine.forEach { (wordIdx, word) ->
                val tw = wordPaint.measureText(word)
                val wx = cursorX + tw * 0.5f
                cursorX += tw + spaceW

                val localRaw = ((p - wordIdx * step) / revealDur).coerceIn(0f, 1f)
                if (localRaw <= 0.01f) return@forEach
                val ease = easeOutCubic(localRaw)
                val pop = easeOutBack(localRaw)
                val clean = word.lowercase(Locale.ROOT).trim('!', '.', ',', '؟', '،', ':')
                val isHi = highlightSet.contains(clean)
                val wordColor = if (isHi) accentCol else primaryCol
                val wAlpha = (ease * globalExit * 255f).roundToInt().coerceIn(0, 255)

                var dx = 0f
                var dy = 0f
                var sc = 1f
                when (item.mode) {
                    KineticTextMode.WORD_BY_WORD_POP -> sc = pop
                    KineticTextMode.WORD_SLIDE_UP -> dy = (1f - ease) * baseSize * 0.72f
                    KineticTextMode.WORD_BLUR_IN -> sc = 0.88f + 0.12f * ease
                    KineticTextMode.STACKED_IMPACT -> sc = if (localRaw < 1f) (1.35f - 0.35f * ease) else 1f
                    KineticTextMode.GLITCH_REVEAL -> {
                        if (localRaw < 0.75f) {
                            val rng = Random((timelineMs / 40L).toInt() * 31 + wordIdx)
                            dx = (rng.nextFloat() - 0.5f) * baseSize * 0.25f
                        }
                    }
                    KineticTextMode.HIGHLIGHT_WIPE -> {
                        if (isHi || localRaw < 1f) {
                            val barRect = RectF(wx - tw * 0.56f, baseY - baseSize * 0.88f, wx - tw * 0.56f + tw * 1.12f * ease, baseY + baseSize * 0.20f)
                            canvas.drawRoundRect(barRect, baseSize * 0.16f, baseSize * 0.16f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = withAlpha(accentCol, (wAlpha * (if (isHi) 0.92f else 0.0f)).roundToInt())
                            })
                        }
                    }
                    KineticTextMode.WAVE_STAGGER -> dy = sin(p * 12f + wordIdx * 0.8f) * baseSize * 0.14f + (1f - ease) * baseSize * 0.5f
                    else -> Unit
                }

                val finalTextColor = if (item.mode == KineticTextMode.HIGHLIGHT_WIPE && isHi) {
                    Color.rgb(12, 16, 24)
                } else wordColor

                canvas.save()
                canvas.translate(wx + dx, baseY + dy)
                canvas.scale(sc, sc)
                if (item.mode != KineticTextMode.HIGHLIGHT_WIPE || !isHi) {
                    val stroke = Paint(wordPaint).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = max(5f, baseSize * 0.15f)
                        strokeJoin = Paint.Join.ROUND
                        color = Color.argb((wAlpha * 0.92f).roundToInt(), 0, 0, 0)
                    }
                    canvas.drawText(word, 0f, 0f, stroke)
                }
                wordPaint.color = withAlpha(finalTextColor, wAlpha)
                canvas.drawText(word, 0f, 0f, wordPaint)
                canvas.restore()
            }
        }
    }

    private fun drawSingleKineticWord(
        canvas: Canvas,
        word: String,
        cx: Float,
        cy: Float,
        fontSize: Float,
        color: Int,
        alphaInt: Int,
        scale: Float,
        typeface: Typeface,
        backdrop: KineticBackdropMode
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = fontSize
            textAlign = Paint.Align.CENTER
        }
        val tw = p.measureText(word)
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(scale, scale)
        if (backdrop != KineticBackdropMode.NONE) {
            val br = RectF(-tw * 0.62f, -fontSize * 0.72f, tw * 0.62f, fontSize * 0.54f)
            canvas.drawRoundRect(br, fontSize * 0.28f, fontSize * 0.28f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.argb((alphaInt * 0.65f).roundToInt(), 10, 14, 24)
            })
        }
        val stroke = Paint(p).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(7f, fontSize * 0.18f)
            strokeJoin = Paint.Join.ROUND
            this.color = Color.argb((alphaInt * 0.92f).roundToInt(), 0, 0, 0)
        }
        canvas.drawText(word, 0f, fontSize * 0.30f, stroke)
        p.color = withAlpha(color, alphaInt)
        canvas.drawText(word, 0f, fontSize * 0.30f, p)
        canvas.restore()
    }

    private fun formatMetric(value: Double, prefix: String, suffix: String): String {
        val absV = kotlin.math.abs(value)
        val num = when {
            absV >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
            absV >= 10_000 -> String.format(Locale.US, "%.1fK", value / 1_000.0)
            absV >= 100 || value % 1.0 == 0.0 -> value.roundToInt().toString()
            else -> String.format(Locale.US, "%.1f", value)
        }
        return "$prefix$num$suffix"
    }

    private fun parseColor(hex: String, fallback: Int): Int =
        runCatching { Color.parseColor(hex.trim()) }.getOrDefault(fallback)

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

    private fun lighten(color: Int, frac: Float): Int = lerpColor(color, Color.WHITE, frac)
    private fun darken(color: Int, frac: Float): Int = lerpColor(color, Color.BLACK, frac)
    private fun easeOutCubic(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }
    private fun easeOutBack(t: Float): Float {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val x = t.coerceIn(0f, 1f) - 1f
        return (1f + c3 * x * x * x + c1 * x * x).coerceAtLeast(0f)
    }
}
