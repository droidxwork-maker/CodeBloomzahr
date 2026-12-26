package com.example.videoagent

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Extra 10 modern graphic callout frame templates (extending the base 12 to 22 total styles).
 * Covers myth-busting, coding/AI tutorials, news alerts, checklists, pro/con comparisons,
 * documentary timelines, social replies, and sleek chapter pills.
 */
object VideoCalloutExtraFrames {

    fun drawExtraFrame(
        canvas: Canvas,
        style: CalloutFrameStyle,
        boxRect: RectF,
        corner: Float,
        w: Float,
        h: Float,
        accent: Int,
        alphaInt: Int,
        isRtl: Boolean,
        titlePaint: Paint,
        timelineMs: Long = Long.MIN_VALUE,
        seed: Int = 0
    ): Boolean {
        when (style) {
            CalloutFrameStyle.MYTH_BADGE -> {
                drawShadow(canvas, boxRect, corner, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.90f).roundToInt(), 32, 14, 18)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(3.5f, w * 0.0045f)
                    color = withAlpha(accent, alphaInt)
                }
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                canvas.drawRoundRect(boxRect, corner, corner, border)
                val stripe = RectF(boxRect.left + corner * 0.25f, boxRect.top, boxRect.right - corner * 0.25f, boxRect.top + max(6f, h * 0.0055f))
                canvas.drawRoundRect(stripe, 4f, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, alphaInt) })
                return true
            }
            CalloutFrameStyle.VS_SHIELD -> {
                val cx = boxRect.centerX()
                val path = Path().apply {
                    moveTo(boxRect.left, boxRect.top + corner * 0.4f)
                    lineTo(cx, boxRect.top - corner * 0.35f)
                    lineTo(boxRect.right, boxRect.top + corner * 0.4f)
                    lineTo(boxRect.right - corner * 0.2f, boxRect.bottom - corner * 0.6f)
                    lineTo(cx, boxRect.bottom + corner * 0.4f)
                    lineTo(boxRect.left + corner * 0.2f, boxRect.bottom - corner * 0.6f)
                    close()
                }
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        boxRect.left, boxRect.top, boxRect.right, boxRect.bottom,
                        intArrayOf(withAlpha(accent, alphaInt), withAlpha(darken(accent, 0.35f), alphaInt)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(3f, w * 0.004f)
                    color = Color.argb((alphaInt * 0.85f).roundToInt(), 255, 255, 255)
                }
                canvas.drawPath(path, bg)
                canvas.drawPath(path, rim)
                return true
            }
            CalloutFrameStyle.CODE_WINDOW -> {
                drawShadow(canvas, boxRect, corner, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.94f).roundToInt(), 18, 22, 32)
                }
                val headerH = max(24f, min(boxRect.height() * 0.26f, 40f))
                val hdr = RectF(boxRect.left, boxRect.top, boxRect.right, boxRect.top + headerH)
                val hdrBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.98f).roundToInt(), 28, 34, 48)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2.2f, w * 0.003f)
                    color = withAlpha(accent, (alphaInt * 0.72f).roundToInt())
                }
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                canvas.save()
                val clip = Path().apply { addRoundRect(boxRect, corner, corner, Path.Direction.CW) }
                canvas.clipPath(clip)
                canvas.drawRect(hdr, hdrBg)
                val dotR = max(4f, headerH * 0.19f)
                val dy = hdr.centerY()
                val dotX = boxRect.left + headerH * 0.65f
                canvas.drawCircle(dotX, dy, dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(alphaInt, 255, 95, 86) })
                canvas.drawCircle(dotX + dotR * 3.1f, dy, dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(alphaInt, 255, 189, 46) })
                canvas.drawCircle(dotX + dotR * 6.2f, dy, dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(alphaInt, 39, 201, 63) })
                canvas.restore()
                canvas.drawRoundRect(boxRect, corner, corner, border)
                return true
            }
            CalloutFrameStyle.TERMINAL_CARD -> {
                drawShadow(canvas, boxRect, max(10f, corner * 0.6f), alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.95f).roundToInt(), 6, 10, 14)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2.5f, w * 0.0032f)
                    color = withAlpha(accent, alphaInt)
                }
                val r = max(10f, corner * 0.6f)
                canvas.drawRoundRect(boxRect, r, r, bg)
                canvas.drawRoundRect(boxRect, r, r, border)
                titlePaint.color = withAlpha(lighten(accent, 0.25f), alphaInt)
                return true
            }
            CalloutFrameStyle.CHAT_REPLY -> {
                drawShadow(canvas, boxRect, corner, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.94f).roundToInt(), 248, 250, 255)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2.5f, w * 0.0032f)
                    color = withAlpha(accent, (alphaInt * 0.85f).roundToInt())
                }
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                canvas.drawRoundRect(boxRect, corner, corner, border)
                titlePaint.color = Color.argb(alphaInt, 18, 24, 38)
                return true
            }
            CalloutFrameStyle.ALERT_BANNER -> {
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, (alphaInt * 0.40f).roundToInt())
                    maskFilter = BlurMaskFilter(max(8f, w * 0.012f), BlurMaskFilter.Blur.NORMAL)
                }
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        boxRect.left, boxRect.top, boxRect.right, boxRect.bottom,
                        intArrayOf(withAlpha(accent, alphaInt), withAlpha(darken(accent, 0.30f), alphaInt)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                val r = max(8f, corner * 0.45f)
                canvas.drawRoundRect(boxRect, r, r, glow)
                canvas.drawRoundRect(boxRect, r, r, bg)
                return true
            }
            CalloutFrameStyle.CHECKLIST_ITEM -> {
                drawShadow(canvas, boxRect, corner, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.88f).roundToInt(), 14, 22, 32)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2.5f, w * 0.0032f)
                    color = withAlpha(accent, (alphaInt * 0.80f).roundToInt())
                }
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                canvas.drawRoundRect(boxRect, corner, corner, border)
                return true
            }
            CalloutFrameStyle.PRO_CON_TAG -> {
                drawShadow(canvas, boxRect, corner, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        boxRect.left, boxRect.top, boxRect.right, boxRect.bottom,
                        intArrayOf(
                            Color.argb((alphaInt * 0.90f).roundToInt(), 14, 18, 28),
                            withAlpha(darken(accent, 0.55f), (alphaInt * 0.92f).roundToInt())
                        ), null, Shader.TileMode.CLAMP
                    )
                }
                val barW = max(9f, w * 0.012f)
                val barRect = if (isRtl) {
                    RectF(boxRect.right - barW, boxRect.top, boxRect.right, boxRect.bottom)
                } else {
                    RectF(boxRect.left, boxRect.top, boxRect.left + barW, boxRect.bottom)
                }
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                canvas.drawRoundRect(barRect, barW * 0.5f, barW * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, alphaInt)
                })
                return true
            }
            CalloutFrameStyle.TIMELINE_NODE -> {
                drawShadow(canvas, boxRect, corner, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.88f).roundToInt(), 18, 22, 30)
                }
                val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, alphaInt)
                    strokeWidth = max(4f, w * 0.005f)
                }
                canvas.drawRoundRect(boxRect, corner * 0.65f, corner * 0.65f, bg)
                val nodeX = if (isRtl) boxRect.right + w * 0.025f else boxRect.left - w * 0.025f
                canvas.drawLine(nodeX, boxRect.top - boxRect.height() * 0.35f, nodeX, boxRect.bottom + boxRect.height() * 0.35f, line)
                canvas.drawCircle(nodeX, boxRect.centerY(), max(9f, w * 0.011f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, alphaInt)
                })
                canvas.drawCircle(nodeX, boxRect.centerY(), max(4.5f, w * 0.0055f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(alphaInt, 255, 255, 255)
                })
                return true
            }
            CalloutFrameStyle.CHAPTER_PILL -> {
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.82f).roundToInt(), 12, 16, 26)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(3f, w * 0.004f)
                    color = withAlpha(accent, alphaInt)
                }
                val pillR = boxRect.height() * 0.5f
                canvas.drawRoundRect(boxRect, pillR, pillR, bg)
                canvas.drawRoundRect(boxRect, pillR, pillR, border)
                return true
            }
            CalloutFrameStyle.PERSON_INTRO -> {
                // Documentary/broadcast guest lower-third with frosted glass, accent rail, and crisp verified pip
                drawShadow(canvas, boxRect, corner * 0.72f, alphaInt)
                val r = max(10f, corner * 0.72f)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        boxRect.left, boxRect.top, boxRect.right, boxRect.bottom,
                        intArrayOf(
                            Color.argb((alphaInt * 0.92f).roundToInt(), 12, 16, 26),
                            Color.argb((alphaInt * 0.80f).roundToInt(), 20, 28, 44)
                        ),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(boxRect, r, r, bg)
                val railW = max(8f, w * 0.009f)
                val railRect = if (isRtl) {
                    RectF(boxRect.right - railW, boxRect.top + r * 0.25f, boxRect.right, boxRect.bottom - r * 0.25f)
                } else {
                    RectF(boxRect.left, boxRect.top + r * 0.25f, boxRect.left + railW, boxRect.bottom - r * 0.25f)
                }
                canvas.drawRoundRect(railRect, railW * 0.5f, railW * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, alphaInt)
                })
                val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(1.8f, w * 0.0022f)
                    color = Color.argb((alphaInt * 0.34f).roundToInt(), 255, 255, 255)
                }
                canvas.drawRoundRect(boxRect, r, r, rim)
                // Small corner accent dot
                val pipR = max(5f, min(boxRect.height() * 0.09f, w * 0.007f))
                val pipX = if (isRtl) boxRect.left + pipR * 2.4f else boxRect.right - pipR * 2.4f
                canvas.drawCircle(pipX, boxRect.top + pipR * 2.2f, pipR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, (alphaInt * 0.9f).roundToInt())
                })
                return true
            }
            CalloutFrameStyle.SOURCE_CITATION -> {
                // Minimal translucent reference pill for citations, dates, and credit footnotes
                val pillR = min(boxRect.height() * 0.5f, corner)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.72f).roundToInt(), 10, 14, 22)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(1.8f, w * 0.002f)
                    color = withAlpha(accent, (alphaInt * 0.65f).roundToInt())
                }
                canvas.drawRoundRect(boxRect, pillR, pillR, bg)
                canvas.drawRoundRect(boxRect, pillR, pillR, border)
                val tabW = max(5f, w * 0.0055f)
                val tabX = if (isRtl) boxRect.right - tabW * 2.2f else boxRect.left + tabW * 1.2f
                canvas.drawRoundRect(
                    RectF(tabX, boxRect.top + boxRect.height() * 0.24f, tabX + tabW, boxRect.bottom - boxRect.height() * 0.24f),
                    tabW * 0.5f, tabW * 0.5f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, alphaInt) }
                )
                return true
            }
            CalloutFrameStyle.NEWS_TICKER -> {
                // Broadcast live ticker bar with pulsing status dot and bold accent edge
                drawShadow(canvas, boxRect, max(6f, corner * 0.35f), alphaInt)
                val r = max(6f, corner * 0.32f)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.94f).roundToInt(), 10, 12, 18)
                }
                canvas.drawRoundRect(boxRect, r, r, bg)
                val topLine = RectF(boxRect.left, boxRect.top, boxRect.right, boxRect.top + max(4f, h * 0.004f))
                canvas.drawRect(topLine, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, alphaInt) })
                // Animated live pulse dot
                val tSec = if (timelineMs == Long.MIN_VALUE) 0.0 else timelineMs / 1000.0
                val pulse = (0.55 + 0.45 * kotlin.math.sin(tSec * 6.5)).toFloat()
                val dotR = max(5f, min(boxRect.height() * 0.14f, w * 0.009f))
                val dotX = if (isRtl) boxRect.right - dotR * 2.4f else boxRect.left + dotR * 2.4f
                canvas.drawCircle(dotX, boxRect.centerY(), dotR * 1.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, (alphaInt * 0.35f * pulse).roundToInt())
                })
                canvas.drawCircle(dotX, boxRect.centerY(), dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, (alphaInt * (0.75f + 0.25f * pulse)).roundToInt())
                })
                return true
            }
            CalloutFrameStyle.WAVEFORM_QUOTE -> {
                // Podcast quote frame with live animated equalizer bars synced to timelineMs
                drawShadow(canvas, boxRect, corner, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.88f).roundToInt(), 14, 18, 30)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2.2f, w * 0.0028f)
                    color = withAlpha(accent, (alphaInt * 0.78f).roundToInt())
                }
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                canvas.drawRoundRect(boxRect, corner, corner, border)

                // Draw equalizer strip along the outer leading edge
                val barCount = 5
                val barW = max(3.5f, w * 0.005f)
                val gap = barW * 0.9f
                val maxBarH = min(boxRect.height() * 0.56f, 44f)
                val baseStartX = if (isRtl) {
                    boxRect.right - barW * 2.6f - (barCount - 1) * (barW + gap)
                } else {
                    boxRect.left + barW * 2.0f
                }
                val tSec = if (timelineMs == Long.MIN_VALUE) 0.4 else timelineMs / 1000.0
                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, alphaInt)
                }
                val cy = boxRect.centerY()
                for (i in 0 until barCount) {
                    val phase = tSec * (5.2 + i * 0.85) + i * 1.1
                    val amp = (0.28 + 0.72 * kotlin.math.abs(kotlin.math.sin(phase))).toFloat()
                    val bh = max(6f, maxBarH * amp)
                    val bx = baseStartX + i * (barW + gap)
                    canvas.drawRoundRect(RectF(bx, cy - bh * 0.5f, bx + barW, cy + bh * 0.5f), barW * 0.5f, barW * 0.5f, barPaint)
                }
                return true
            }
            CalloutFrameStyle.TORN_PAPER_NOTE -> {
                val stableSeed = if (seed != 0) kotlin.math.abs(seed) else kotlin.math.abs(boxRect.width().roundToInt() * 31 + boxRect.height().roundToInt() * 17)
                VideoCore15EffectsRenderer.drawTornPaperCardBackdrop(
                    canvas = canvas,
                    rect = boxRect,
                    paperHex = "#F6F1E5",
                    accentColor = accent,
                    tapeEnabled = true,
                    seed = stableSeed,
                    alphaInt = alphaInt
                )
                titlePaint.color = withAlpha(Color.rgb(24, 22, 20), alphaInt)
                return true
            }
            CalloutFrameStyle.LIQUID_GLASS_HERO -> {
                VideoCore15EffectsRenderer.drawLiquidGlassCardBackdrop(
                    canvas = canvas,
                    rect = boxRect,
                    cornerRadius = max(14f, corner),
                    accentColor = accent,
                    alphaInt = alphaInt,
                    timelineMs = if (timelineMs == Long.MIN_VALUE) 400L else timelineMs
                )
                titlePaint.color = Color.argb(alphaInt, 255, 255, 255)
                return true
            }
            else -> return VideoCalloutStudioFrames.drawStudioFrame(
                canvas = canvas,
                style = style,
                boxRect = boxRect,
                corner = corner,
                w = w,
                h = h,
                accent = accent,
                alphaInt = alphaInt,
                isRtl = isRtl,
                titlePaint = titlePaint,
                timelineMs = timelineMs,
                seed = seed
            )
        }
    }

    private fun drawShadow(canvas: Canvas, rect: RectF, radius: Float, alphaInt: Int) {
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.34f).roundToInt(), 0, 0, 0)
            maskFilter = BlurMaskFilter(8f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRoundRect(RectF(rect.left + 3f, rect.top + 6f, rect.right + 3f, rect.bottom + 6f), radius, radius, shadow)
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
