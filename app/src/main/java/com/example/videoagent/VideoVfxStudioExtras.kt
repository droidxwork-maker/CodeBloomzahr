package com.example.videoagent

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * 7 studio atmospheric VFX extending VfxEffectType from 23 to 30:
 * CAMERA_VIEWFINDER, VHS_CRT_NOISE, ANAMORPHIC_FLARE, SNOW_DRIFT,
 * HALFTONE_COMIC, GRADIENT_MESH_GLOW, SPLIT_RGB_FLASH
 */
object VideoVfxStudioExtras {

    fun drawStudioVfx(
        canvas: Canvas,
        w: Float,
        h: Float,
        vfx: VfxOverlayItem,
        progress: Float,
        bell: Float,
        accent: Int,
        intensity: Float
    ): Boolean {
        val alpha = (bell * intensity * 255f).roundToInt().coerceIn(0, 255)
        if (alpha <= 2) return true

        when (vfx.effectType) {
            VfxEffectType.CAMERA_VIEWFINDER -> {
                val m = min(w, h) * 0.055f
                val arm = min(w, h) * 0.075f
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alpha * 0.85f).roundToInt(), 255, 255, 255)
                    strokeWidth = max(3f, min(w, h) * 0.0042f)
                    strokeCap = Paint.Cap.ROUND
                }
                // 4 corner brackets
                canvas.drawLine(m, m, m + arm, m, p); canvas.drawLine(m, m, m, m + arm, p)
                canvas.drawLine(w - m, m, w - m - arm, m, p); canvas.drawLine(w - m, m, w - m, m + arm, p)
                canvas.drawLine(m, h - m, m + arm, h - m, p); canvas.drawLine(m, h - m, m, h - m - arm, p)
                canvas.drawLine(w - m, h - m, w - m - arm, h - m, p); canvas.drawLine(w - m, h - m, w - m, h - m - arm, p)
                // Center crosshair
                val c = min(w, h) * 0.02f
                val thin = Paint(p).apply { strokeWidth = max(2f, p.strokeWidth * 0.55f); this.alpha = (alpha * 0.5f).roundToInt() }
                canvas.drawLine(w * 0.5f - c, h * 0.5f, w * 0.5f + c, h * 0.5f, thin)
                canvas.drawLine(w * 0.5f, h * 0.5f - c, w * 0.5f, h * 0.5f + c, thin)
                // Blinking REC dot + label
                val blink = if (sin(progress * 24f) > -0.1f) 1f else 0.25f
                val dotR = max(7f, min(w, h) * 0.012f)
                canvas.drawCircle(m + arm * 0.45f, m + dotR * 2.5f, dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alpha * blink).roundToInt(), 239, 68, 68)
                })
                canvas.drawText(
                    "REC",
                    m + arm * 0.45f + dotR * 1.9f,
                    m + dotR * 3.25f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb((alpha * 0.9f).roundToInt(), 255, 255, 255)
                        textSize = dotR * 2.1f
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    }
                )
                return true
            }

            VfxEffectType.VHS_CRT_NOISE -> {
                val scanP = Paint().apply {
                    color = Color.argb((alpha * 0.14f).roundToInt(), 0, 0, 0)
                    strokeWidth = max(1.5f, h * 0.002f)
                }
                var y = 0f
                val step = max(6f, h * 0.010f)
                while (y < h) {
                    canvas.drawLine(0f, y, w, y, scanP)
                    y += step
                }
                // Tracking distortion horizontal band drifting downward
                val bandY = ((progress * 1.4f) % 1f) * h
                canvas.drawRect(
                    RectF(0f, bandY, w, bandY + h * 0.045f),
                    Paint().apply { color = Color.argb((alpha * 0.22f).roundToInt(), 255, 255, 255) }
                )
                canvas.drawRect(
                    RectF(0f, bandY + 4f, w, bandY + 12f),
                    Paint().apply { color = Color.argb((alpha * 0.30f).roundToInt(), Color.red(accent), Color.green(accent), Color.blue(accent)) }
                )
                return true
            }

            VfxEffectType.ANAMORPHIC_FLARE -> {
                val cy = h * vfx.yFraction
                val streakH = max(12f, h * 0.028f)
                val flareW = w * (0.55f + 0.45f * bell)
                val cx = w * (0.20f + 0.60f * progress)
                val g = RadialGradient(
                    cx, cy, flareW * 0.5f,
                    intArrayOf(
                        Color.argb((alpha * 0.92f).roundToInt(), 255, 255, 255),
                        withAlpha(accent, (alpha * 0.65f).roundToInt()),
                        withAlpha(accent, 0)
                    ),
                    floatArrayOf(0f, 0.35f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.save()
                canvas.scale(1f, streakH / max(1f, flareW * 0.14f), cx, cy)
                canvas.drawCircle(cx, cy, flareW * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = g })
                canvas.restore()
                return true
            }

            VfxEffectType.SNOW_DRIFT -> {
                val rng = Random(77)
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 34) {
                    val sx = (rng.nextFloat() * w + sin(progress * 6.28f + i) * 28f + w) % w
                    val sy = ((rng.nextFloat() + progress * (0.35f + rng.nextFloat() * 0.45f)) % 1f) * h
                    val r = max(2.2f, min(w, h) * (0.003f + rng.nextFloat() * 0.006f))
                    p.color = Color.argb((alpha * (0.35f + rng.nextFloat() * 0.55f)).roundToInt(), 255, 255, 255)
                    canvas.drawCircle(sx, sy, r, p)
                }
                return true
            }

            VfxEffectType.HALFTONE_COMIC -> {
                val dotP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, (alpha * 0.52f).roundToInt())
                }
                val step = max(20f, min(w, h) * 0.042f)
                val maxR = step * 0.28f * bell
                for (row in 0 until 5) {
                    for (col in 0 until 5) {
                        val fade = 1f - ((row + col) / 9f)
                        val r = maxR * fade
                        if (r > 1.5f) {
                            canvas.drawCircle(step * (col + 0.5f), step * (row + 0.5f), r, dotP)
                            canvas.drawCircle(w - step * (col + 0.5f), h - step * (row + 0.5f), r, dotP)
                        }
                    }
                }
                return true
            }

            VfxEffectType.GRADIENT_MESH_GLOW -> {
                val r = max(w, h) * 0.58f
                val g1 = RadialGradient(
                    w * 0.15f, h * 0.18f, r,
                    intArrayOf(withAlpha(accent, (alpha * 0.36f).roundToInt()), withAlpha(accent, 0)),
                    null, Shader.TileMode.CLAMP
                )
                val g2 = RadialGradient(
                    w * 0.85f, h * 0.82f, r,
                    intArrayOf(withAlpha(accent, (alpha * 0.28f).roundToInt()), withAlpha(accent, 0)),
                    null, Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, Paint().apply { shader = g1 })
                canvas.drawRect(0f, 0f, w, h, Paint().apply { shader = g2 })
                return true
            }

            VfxEffectType.SPLIT_RGB_FLASH -> {
                val bandW = max(12f, w * 0.045f * bell)
                canvas.drawRect(0f, 0f, bandW, h, Paint().apply {
                    color = Color.argb((alpha * 0.62f).roundToInt(), 255, 52, 92)
                })
                canvas.drawRect(w - bandW, 0f, w, h, Paint().apply {
                    color = Color.argb((alpha * 0.62f).roundToInt(), 0, 232, 255)
                })
                return true
            }

            else -> return false
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
