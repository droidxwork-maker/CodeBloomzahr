package com.example.videoagent

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 14 commercial-grade studio callout frame templates extending CalloutFrameStyle from 28 to 42:
 * Social/UGC mockups, chat DMs, search bar, e-commerce price/coupon/review, poll card,
 * Polaroid keepsake, newspaper headline cutout, rubber stamp verdict, redacted bar, and map pin.
 */
object VideoCalloutStudioFrames {

    fun drawStudioFrame(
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
        val tSec = if (timelineMs == Long.MIN_VALUE) 0.5f else (timelineMs % 10_000L) / 1000f
        when (style) {
            CalloutFrameStyle.SOCIAL_COMMENT -> {
                drawShadow(canvas, boxRect, max(16f, corner * 1.1f), alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.96f).roundToInt(), 248, 250, 252)
                }
                val r = max(16f, corner * 1.1f)
                canvas.drawRoundRect(boxRect, r, r, bg)
                canvas.drawRoundRect(boxRect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2f, w * 0.0024f)
                    color = withAlpha(Color.rgb(226, 232, 240), alphaInt)
                })
                // Avatar ring dot on leading side
                val avR = max(12f, min(boxRect.height() * 0.24f, 22f))
                val avX = if (isRtl) boxRect.right - avR * 1.7f else boxRect.left + avR * 1.7f
                val avY = boxRect.centerY()
                canvas.drawCircle(avX, avY, avR * 1.15f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, alphaInt)
                })
                canvas.drawCircle(avX, avY, avR * 0.92f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(alphaInt, 30, 41, 59)
                })
                // Subtle verified dot & heart dot accent
                val badgeX = if (isRtl) boxRect.left + avR * 1.2f else boxRect.right - avR * 1.2f
                canvas.drawCircle(badgeX, boxRect.top + avR * 1.1f, max(4f, avR * 0.30f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(alphaInt, 244, 63, 94)
                })
                titlePaint.color = Color.argb(alphaInt, 15, 23, 42)
                return true
            }

            CalloutFrameStyle.NOTIFICATION_TOAST -> {
                val r = max(20f, min(boxRect.height() * 0.36f, 34f))
                drawShadow(canvas, boxRect, r, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        boxRect.left, boxRect.top, boxRect.left, boxRect.bottom,
                        intArrayOf(
                            Color.argb((alphaInt * 0.90f).roundToInt(), 30, 41, 59),
                            Color.argb((alphaInt * 0.84f).roundToInt(), 15, 23, 42)
                        ), null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(boxRect, r, r, bg)
                canvas.drawRoundRect(boxRect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2f, w * 0.0022f)
                    color = withAlpha(Color.WHITE, (alphaInt * 0.32f).roundToInt())
                })
                // Small glowing app indicator dot
                val dotX = if (isRtl) boxRect.right - r * 0.72f else boxRect.left + r * 0.72f
                val pulse = 0.85f + 0.15f * sin(tSec * 4.5f)
                canvas.drawCircle(dotX, boxRect.top + r * 0.58f, max(5f, r * 0.22f) * pulse, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, alphaInt)
                })
                titlePaint.color = Color.argb(alphaInt, 255, 255, 255)
                return true
            }

            CalloutFrameStyle.CHAT_BUBBLE_IN, CalloutFrameStyle.CHAT_BUBBLE_OUT -> {
                val isOut = style == CalloutFrameStyle.CHAT_BUBBLE_OUT
                val r = max(16f, corner * 1.15f)
                drawShadow(canvas, boxRect, r, alphaInt)
                val tailOnRight = if (isRtl) !isOut else isOut
                val tailW = max(10f, r * 0.55f)
                val bubblePath = Path().apply {
                    addRoundRect(boxRect, r, r, Path.Direction.CW)
                    if (tailOnRight) {
                        moveTo(boxRect.right - r * 0.5f, boxRect.bottom - r * 0.2f)
                        lineTo(boxRect.right + tailW * 0.55f, boxRect.bottom + tailW * 0.18f)
                        lineTo(boxRect.right - r * 0.12f, boxRect.bottom - r * 0.85f)
                        close()
                    } else {
                        moveTo(boxRect.left + r * 0.5f, boxRect.bottom - r * 0.2f)
                        lineTo(boxRect.left - tailW * 0.55f, boxRect.bottom + tailW * 0.18f)
                        lineTo(boxRect.left + r * 0.12f, boxRect.bottom - r * 0.85f)
                        close()
                    }
                }
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isOut) {
                        withAlpha(accent, (alphaInt * 0.96f).roundToInt())
                    } else {
                        Color.argb((alphaInt * 0.94f).roundToInt(), 30, 41, 59)
                    }
                }
                canvas.drawPath(bubblePath, fill)
                if (isOut) {
                    // Subtle double-check receipt ticks in bottom corner
                    val tkX = boxRect.right - max(14f, r * 0.72f)
                    val tkY = boxRect.bottom - max(10f, r * 0.42f)
                    val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE
                        strokeWidth = max(2f, w * 0.002f)
                        strokeCap = Paint.Cap.ROUND
                        color = Color.argb((alphaInt * 0.85f).roundToInt(), 255, 255, 255)
                    }
                    canvas.drawLine(tkX - 6f, tkY, tkX - 2f, tkY + 4f, tick)
                    canvas.drawLine(tkX - 2f, tkY + 4f, tkX + 5f, tkY - 4f, tick)
                    titlePaint.color = if (isLightColor(accent)) Color.argb(alphaInt, 15, 23, 42) else Color.argb(alphaInt, 255, 255, 255)
                } else {
                    titlePaint.color = Color.argb(alphaInt, 248, 250, 252)
                }
                return true
            }

            CalloutFrameStyle.SEARCH_BAR -> {
                val r = boxRect.height() * 0.5f
                drawShadow(canvas, boxRect, r, alphaInt)
                canvas.drawRoundRect(boxRect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.96f).roundToInt(), 255, 255, 255)
                })
                canvas.drawRoundRect(boxRect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2.6f, w * 0.003f)
                    color = withAlpha(accent, (alphaInt * 0.9f).roundToInt())
                })
                // Magnifying glass icon on leading edge
                val iconR = max(7f, boxRect.height() * 0.16f)
                val ix = if (isRtl) boxRect.right - r * 0.68f else boxRect.left + r * 0.68f
                val iy = boxRect.centerY() - iconR * 0.15f
                val iconP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2.5f, iconR * 0.28f)
                    strokeCap = Paint.Cap.ROUND
                    color = withAlpha(accent, alphaInt)
                }
                canvas.drawCircle(ix, iy, iconR, iconP)
                canvas.drawLine(ix + iconR * 0.72f, iy + iconR * 0.72f, ix + iconR * 1.38f, iy + iconR * 1.38f, iconP)
                // Blinking search cursor
                if (sin(tSec * 8f) >= -0.1f) {
                    val curX = if (isRtl) boxRect.left + r * 0.55f else boxRect.right - r * 0.55f
                    canvas.drawLine(curX, boxRect.centerY() - iconR * 1.1f, curX, boxRect.centerY() + iconR * 1.1f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        strokeWidth = max(2.5f, w * 0.0025f)
                        color = withAlpha(accent, alphaInt)
                    })
                }
                titlePaint.color = Color.argb(alphaInt, 15, 23, 42)
                return true
            }

            CalloutFrameStyle.PRICE_SLASH -> {
                drawShadow(canvas, boxRect, corner, alphaInt)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        boxRect.left, boxRect.top, boxRect.right, boxRect.bottom,
                        intArrayOf(
                            Color.argb((alphaInt * 0.96f).roundToInt(), 24, 18, 22),
                            Color.argb((alphaInt * 0.92f).roundToInt(), 42, 16, 28)
                        ), null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(boxRect, corner, corner, bg)
                canvas.drawRoundRect(boxRect, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(3f, w * 0.0036f)
                    color = withAlpha(accent, alphaInt)
                })
                // Corner deal slash ribbon
                val ribH = max(8f, boxRect.height() * 0.14f)
                val ribRect = RectF(boxRect.left, boxRect.top, boxRect.right, boxRect.top + ribH)
                canvas.save()
                val clip = Path().apply { addRoundRect(boxRect, corner, corner, Path.Direction.CW) }
                canvas.clipPath(clip)
                canvas.drawRect(ribRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, alphaInt) })
                canvas.restore()
                titlePaint.color = Color.argb(alphaInt, 255, 255, 255)
                return true
            }

            CalloutFrameStyle.COUPON_TICKET -> {
                val r = max(12f, corner * 0.85f)
                val notch = max(10f, boxRect.height() * 0.18f)
                val ticket = Path().apply {
                    addRoundRect(boxRect, r, r, Path.Direction.CW)
                }
                drawShadow(canvas, boxRect, r, alphaInt)
                canvas.drawPath(ticket, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.95f).roundToInt(), 20, 24, 34)
                })
                // Perforated dashed inner frame
                val inset = max(6f, r * 0.55f)
                val inner = RectF(boxRect.left + inset, boxRect.top + inset, boxRect.right - inset, boxRect.bottom - inset)
                canvas.drawRoundRect(inner, r * 0.6f, r * 0.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2.2f, w * 0.0028f)
                    pathEffect = DashPathEffect(floatArrayOf(10f, 8f), tSec * 12f)
                    color = withAlpha(accent, alphaInt)
                })
                // Ticket side notches
                val notchP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.55f).roundToInt(), 0, 0, 0)
                }
                canvas.drawCircle(boxRect.left, boxRect.centerY(), notch * 0.55f, notchP)
                canvas.drawCircle(boxRect.right, boxRect.centerY(), notch * 0.55f, notchP)
                titlePaint.color = Color.argb(alphaInt, 255, 255, 255)
                return true
            }

            CalloutFrameStyle.STAR_REVIEW -> {
                drawShadow(canvas, boxRect, corner, alphaInt)
                canvas.drawRoundRect(boxRect, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.94f).roundToInt(), 17, 24, 39)
                })
                canvas.drawRoundRect(boxRect, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2.4f, w * 0.0028f)
                    color = Color.argb((alphaInt * 0.85f).roundToInt(), 250, 204, 21)
                })
                // Row of 5 crisp golden stars along the top band
                val starSize = max(7f, min(boxRect.height() * 0.14f, 13f))
                val gap = starSize * 2.4f
                val startX = boxRect.centerX() - gap * 2f
                val starY = boxRect.top + starSize * 1.45f
                val starP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(alphaInt, 250, 204, 21)
                }
                for (i in 0 until 5) {
                    canvas.drawPath(buildStarPath(startX + i * gap, starY, starSize, starSize * 0.46f), starP)
                }
                titlePaint.color = Color.argb(alphaInt, 255, 255, 255)
                return true
            }

            CalloutFrameStyle.POLL_CARD -> {
                drawShadow(canvas, boxRect, corner, alphaInt)
                canvas.drawRoundRect(boxRect, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.93f).roundToInt(), 15, 23, 42)
                })
                // Subtle animated vote fill bar along bottom
                val barH = max(8f, boxRect.height() * 0.14f)
                val barPad = max(12f, boxRect.width() * 0.05f)
                val barRect = RectF(boxRect.left + barPad, boxRect.bottom - barH - barPad * 0.45f, boxRect.right - barPad, boxRect.bottom - barPad * 0.45f)
                canvas.drawRoundRect(barRect, barH * 0.5f, barH * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.25f).roundToInt(), 255, 255, 255)
                })
                val fillFrac = (0.58f + 0.16f * sin(tSec * 2.2f)).coerceIn(0.25f, 0.92f)
                val fillRect = RectF(barRect.left, barRect.top, barRect.left + barRect.width() * fillFrac, barRect.bottom)
                canvas.drawRoundRect(fillRect, barH * 0.5f, barH * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, alphaInt)
                })
                canvas.drawRoundRect(boxRect, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2.2f, w * 0.0026f)
                    color = withAlpha(accent, (alphaInt * 0.72f).roundToInt())
                })
                titlePaint.color = Color.argb(alphaInt, 255, 255, 255)
                return true
            }

            CalloutFrameStyle.POLAROID_FRAME -> {
                val frame = RectF(boxRect.left - 8f, boxRect.top - 10f, boxRect.right + 8f, boxRect.bottom + 18f)
                drawShadow(canvas, frame, 6f, alphaInt)
                canvas.drawRoundRect(frame, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(alphaInt, 250, 248, 243)
                })
                canvas.drawRect(
                    RectF(frame.left + 8f, frame.top + 8f, frame.right - 8f, frame.bottom - 20f),
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = withAlpha(accent, (alphaInt * 0.12f).roundToInt())
                    }
                )
                titlePaint.color = Color.argb(alphaInt, 30, 28, 26)
                return true
            }

            CalloutFrameStyle.NEWSPAPER_CLIP -> {
                val stableSeed = if (seed != 0) kotlin.math.abs(seed) else 73
                VideoCore15EffectsRenderer.drawTornPaperCardBackdrop(
                    canvas = canvas,
                    rect = boxRect,
                    paperHex = "#F1EAD8",
                    accentColor = Color.rgb(30, 30, 30),
                    tapeEnabled = true,
                    seed = stableSeed,
                    alphaInt = alphaInt
                )
                // Editorial top double rule lines
                val ruleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.85f).roundToInt(), 24, 24, 27)
                    strokeWidth = max(2.2f, w * 0.0028f)
                }
                val ry = boxRect.top + max(10f, boxRect.height() * 0.11f)
                canvas.drawLine(boxRect.left + 16f, ry, boxRect.right - 16f, ry, ruleP)
                canvas.drawLine(boxRect.left + 16f, ry + 5f, boxRect.right - 16f, ry + 5f, ruleP)
                titlePaint.color = Color.argb(alphaInt, 18, 18, 20)
                return true
            }

            CalloutFrameStyle.STAMP_VERDICT -> {
                val r = max(8f, corner * 0.45f)
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(darken(accent, 0.72f), (alphaInt * 0.76f).roundToInt())
                }
                val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(5f, w * 0.0062f)
                    color = withAlpha(accent, alphaInt)
                }
                val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2f, w * 0.0022f)
                    color = withAlpha(accent, (alphaInt * 0.82f).roundToInt())
                }
                canvas.drawRoundRect(boxRect, r, r, bg)
                canvas.drawRoundRect(boxRect, r, r, outer)
                canvas.drawRoundRect(
                    RectF(boxRect.left + 8f, boxRect.top + 8f, boxRect.right - 8f, boxRect.bottom - 8f),
                    max(4f, r * 0.6f), max(4f, r * 0.6f), inner
                )
                titlePaint.color = withAlpha(lighten(accent, 0.35f), alphaInt)
                return true
            }

            CalloutFrameStyle.REDACTED_BAR -> {
                val r = max(4f, corner * 0.25f)
                canvas.drawRoundRect(boxRect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(alphaInt, 12, 12, 14)
                })
                // Accent scanning edge stripe moving across classified card
                val scanX = boxRect.left + boxRect.width() * ((tSec * 0.55f) % 1f)
                canvas.drawLine(scanX, boxRect.top, scanX, boxRect.bottom, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    strokeWidth = max(3f, w * 0.0035f)
                    color = withAlpha(accent, (alphaInt * 0.88f).roundToInt())
                })
                titlePaint.color = Color.argb(alphaInt, 245, 245, 244)
                return true
            }

            CalloutFrameStyle.LOCATION_PIN_CARD -> {
                val r = max(18f, min(boxRect.height() * 0.45f, 36f))
                drawShadow(canvas, boxRect, r, alphaInt)
                canvas.drawRoundRect(boxRect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.90f).roundToInt(), 15, 23, 42)
                })
                canvas.drawRoundRect(boxRect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = max(2.4f, w * 0.0028f)
                    color = withAlpha(accent, alphaInt)
                })
                val pr = max(7f, boxRect.height() * 0.19f)
                val px = if (isRtl) boxRect.right - r * 0.72f else boxRect.left + r * 0.72f
                val py = boxRect.centerY() - pr * 0.2f
                val pinPath = Path().apply {
                    addCircle(px, py, pr, Path.Direction.CW)
                    moveTo(px - pr * 0.65f, py + pr * 0.55f)
                    lineTo(px, py + pr * 1.95f)
                    lineTo(px + pr * 0.65f, py + pr * 0.55f)
                    close()
                }
                canvas.drawPath(pinPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, alphaInt) })
                canvas.drawCircle(px, py, pr * 0.36f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(alphaInt, 255, 255, 255)
                })
                titlePaint.color = Color.argb(alphaInt, 255, 255, 255)
                return true
            }

            else -> return false
        }
    }

    private fun buildStarPath(cx: Float, cy: Float, outerR: Float, innerR: Float): Path {
        val p = Path()
        for (i in 0 until 10) {
            val ang = Math.toRadians((i * 36.0) - 90.0)
            val rad = if (i % 2 == 0) outerR else innerR
            val x = cx + (Math.cos(ang) * rad).toFloat()
            val y = cy + (Math.sin(ang) * rad).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return p
    }

    private fun drawShadow(canvas: Canvas, rect: RectF, radius: Float, alphaInt: Int) {
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alphaInt * 0.30f).roundToInt(), 0, 0, 0)
            maskFilter = BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRoundRect(RectF(rect.left + 3f, rect.top + 6f, rect.right + 3f, rect.bottom + 6f), radius, radius, shadow)
    }

    private fun isLightColor(c: Int): Boolean {
        val luma = 0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)
        return luma > 180f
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
