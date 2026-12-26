package com.example.videoagent

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Animated number counter overlay (e.g. "0 -> 95%", "0 -> 10x", "$0 -> $499") synced to speech beats.
 */
data class AnimatedCounterItem(
    val id: String = "cnt_${UUID.randomUUID().toString().take(6)}",
    val startValue: Double = 0.0,
    val targetValue: Double = 100.0,
    val decimals: Int = 0,
    val prefix: String = "",
    val suffix: String = "%",
    val label: String = "",
    val startMs: Long,
    val endMs: Long,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.24f,
    val accentColorHex: String = "#00E5A3",
    val scale: Float = 1.0f,
    val animation: AnimationPreset = AnimationPreset.POP,
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME
) {
    fun formattedValueAt(progress01: Float): String {
        val eased = 1f - (1f - progress01.coerceIn(0f, 1f)).let { it * it * it }
        val cur = startValue + (targetValue - startValue) * eased.toDouble()
        val numStr = if (decimals <= 0) {
            cur.roundToInt().toString()
        } else {
            String.format(Locale.US, "%.${decimals.coerceIn(1, 2)}f", cur)
        }
        return "$prefix$numStr$suffix"
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("startValue", startValue)
        .put("targetValue", targetValue)
        .put("decimals", decimals)
        .put("prefix", prefix)
        .put("suffix", suffix)
        .put("label", label)
        .put("startMs", startMs)
        .put("endMs", endMs)
        .put("xFraction", xFraction.toDouble())
        .put("yFraction", yFraction.toDouble())
        .put("accentColorHex", accentColorHex)
        .put("scale", scale.toDouble())
        .put("animation", animation.name)
        .put("anchorSpace", anchorSpace.name)

    companion object {
        fun fromJson(obj: JSONObject): AnimatedCounterItem = AnimatedCounterItem(
            id = obj.optString("id", "cnt_${UUID.randomUUID().toString().take(6)}"),
            startValue = obj.optDouble("startValue", 0.0),
            targetValue = obj.optDouble("targetValue", 100.0),
            decimals = obj.optInt("decimals", 0).coerceIn(0, 2),
            prefix = obj.optString("prefix", ""),
            suffix = obj.optString("suffix", ""),
            label = obj.optString("label", ""),
            startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L),
            endMs = obj.optLong("endMs", 2200L).coerceAtLeast(0L),
            xFraction = obj.optDouble("xFraction", 0.5).toFloat().coerceIn(0.10f, 0.90f),
            yFraction = obj.optDouble("yFraction", 0.24).toFloat().coerceIn(0.08f, 0.90f),
            accentColorHex = obj.optString("accentColorHex", "#00E5A3"),
            scale = obj.optDouble("scale", 1.0).toFloat().coerceIn(0.6f, 2.0f),
            animation = AnimationPreset.fromString(obj.optString("animation", "POP")),
            anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", "SOURCE_TIME"))
        )
    }
}

/**
 * Extra studio VFX renderers + animated counter pill so VideoGraphicsRenderer stays clean & modular.
 */
object VideoVfxRendererExtras {

    fun drawExtraVfx(
        canvas: Canvas,
        w: Float,
        h: Float,
        vfx: VfxOverlayItem,
        p: Float,
        bell: Float,
        accent: Int,
        intensity: Float
    ) {
        when (vfx.effectType) {
            VfxEffectType.SPEED_LINES -> {
                val cx = w * vfx.xFraction
                val cy = h * vfx.yFraction
                val maxR = hypotLike(w, h) * 0.65f
                val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    strokeCap = Paint.Cap.ROUND
                }
                val count = 24
                val phaseShift = (p * 12f).toInt()
                for (i in 0 until count) {
                    val angle = (2.0 * PI * i / count) + (phaseShift * 0.08)
                    val innerFrac = 0.42f + ((i * 19 + phaseShift * 7) % 18) / 100f
                    val x1 = cx + (cos(angle) * maxR * innerFrac).toFloat()
                    val y1 = cy + (sin(angle) * maxR * innerFrac).toFloat()
                    val x2 = cx + (cos(angle) * maxR * 1.15f).toFloat()
                    val y2 = cy + (sin(angle) * maxR * 1.15f).toFloat()
                    linePaint.strokeWidth = max(2f, min(w, h) * (0.004f + (i % 3) * 0.003f))
                    val c = if (i % 4 == 0) accent else Color.WHITE
                    linePaint.color = withAlpha(c, (bell * intensity * (110f + (i % 3) * 40f)).roundToInt())
                    canvas.drawLine(x1, y1, x2, y2, linePaint)
                }
            }
            VfxEffectType.CHROMATIC_GLITCH -> {
                val step = (p * 20f).toInt()
                val a = (bell * intensity * 145f).roundToInt()
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 6) {
                    val y = h * (((i * 0.17f) + (step % 5) * 0.03f) % 0.94f)
                    val bh = h * (0.015f + ((i + step) % 3) * 0.014f)
                    val dx = (((step * 17 + i * 29) % 40) - 20) / 100f * w * 0.18f
                    paint.color = when (i % 3) {
                        0 -> Color.argb(a, 0, 245, 212)
                        1 -> Color.argb(a, 255, 45, 115)
                        else -> withAlpha(accent, (a * 0.7f).roundToInt())
                    }
                    canvas.drawRect(dx, y, w + dx, y + bh, paint)
                }
            }
            VfxEffectType.SCANLINE_HUD -> {
                val a = (bell * intensity * 72f).roundToInt()
                val linePaint = Paint().apply {
                    color = withAlpha(accent, a)
                    strokeWidth = max(1f, h / 640f)
                }
                val gap = max(6f, h / 72f)
                var y = 0f
                while (y < h) {
                    canvas.drawLine(0f, y, w, y, linePaint)
                    y += gap
                }
                // Corner tech brackets
                val bracketLen = min(w, h) * 0.085f
                val m = min(w, h) * 0.055f
                val bPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, (bell * intensity * 210f).roundToInt())
                    strokeWidth = max(3f, min(w, h) * 0.006f)
                    style = Paint.Style.STROKE
                }
                // TL
                canvas.drawLine(m, m, m + bracketLen, m, bPaint)
                canvas.drawLine(m, m, m, m + bracketLen, bPaint)
                // TR
                canvas.drawLine(w - m - bracketLen, m, w - m, m, bPaint)
                canvas.drawLine(w - m, m, w - m, m + bracketLen, bPaint)
                // BL
                canvas.drawLine(m, h - m - bracketLen, m, h - m, bPaint)
                canvas.drawLine(m, h - m, m + bracketLen, h - m, bPaint)
                // BR
                canvas.drawLine(w - m - bracketLen, h - m, w - m, h - m, bPaint)
                canvas.drawLine(w - m, h - m - bracketLen, w - m, h - m, bPaint)
            }
            VfxEffectType.CONFETTI_BURST -> {
                val cx = w * vfx.xFraction
                val cy = h * vfx.yFraction
                val rng = Random(vfx.id.hashCode())
                val palette = intArrayOf(accent, Color.rgb(255, 212, 59), Color.rgb(255, 77, 148), Color.rgb(56, 189, 248), Color.WHITE)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                val fadeOut = (1f - (p * p)).coerceIn(0f, 1f)
                for (i in 0 until 28) {
                    val angle = rng.nextDouble(0.0, 2.0 * PI)
                    val speed = rng.nextDouble(0.28, 1.05).toFloat() * min(w, h) * vfx.radiusFraction * 1.6f
                    val px = cx + (cos(angle) * speed * p).toFloat()
                    val py = cy + (sin(angle) * speed * p).toFloat() + (p * p * h * 0.14f)
                    val sz = max(5f, min(w, h) * rng.nextDouble(0.012, 0.025).toFloat())
                    paint.color = withAlpha(palette[i % palette.size], (fadeOut * intensity * 245f).roundToInt())
                    canvas.save()
                    canvas.rotate(p * 360f * (if (i % 2 == 0) 1f else -1f) + i * 25f, px, py)
                    canvas.drawRoundRect(RectF(px - sz, py - sz * 0.45f, px + sz, py + sz * 0.45f), 3f, 3f, paint)
                    canvas.restore()
                }
            }
            VfxEffectType.NEON_BORDER_PULSE -> {
                val pulse = 0.65f + 0.35f * sin(p * PI.toFloat() * 3f)
                val pad = min(w, h) * 0.025f
                val rect = RectF(pad, pad, w - pad, h - pad)
                val radius = min(w, h) * 0.045f
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(10f, min(w, h) * 0.022f)
                    color = withAlpha(accent, (bell * pulse * intensity * 175f).roundToInt())
                    maskFilter = BlurMaskFilter(max(12f, min(w, h) * 0.025f), BlurMaskFilter.Blur.NORMAL)
                }
                val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(3f, min(w, h) * 0.006f)
                    color = withAlpha(Color.WHITE, (bell * pulse * intensity * 225f).roundToInt())
                }
                canvas.drawRoundRect(rect, radius, radius, glow)
                canvas.drawRoundRect(rect, radius, radius, core)
            }
            VfxEffectType.FLOATING_PARTICLES -> {
                val rng = Random(1337 + vfx.id.hashCode())
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 20) {
                    val baseX = rng.nextFloat() * w
                    val baseY = rng.nextFloat() * h
                    val driftY = (p * h * rng.nextDouble(0.10, 0.28).toFloat())
                    val driftX = sin(p * 4f + i).toFloat() * w * 0.03f
                    val px = baseX + driftX
                    val py = (baseY - driftY + h) % h
                    val r = max(3f, min(w, h) * rng.nextDouble(0.005, 0.015).toFloat())
                    val c = if (i % 3 == 0) accent else Color.WHITE
                    paint.color = withAlpha(c, (bell * intensity * (95f + (i % 3) * 45f)).roundToInt())
                    canvas.drawCircle(px, py, r, paint)
                }
            }
            VfxEffectType.FILM_GRAIN -> {
                val rng = Random((p * 60f).toInt() * 7919)
                val paint = Paint()
                val alpha = (intensity * 42f).roundToInt().coerceIn(8, 65)
                for (i in 0 until 120) {
                    val x = rng.nextFloat() * w
                    val y = rng.nextFloat() * h
                    val luma = if (i % 2 == 0) 255 else 0
                    paint.color = Color.argb(alpha, luma, luma, luma)
                    canvas.drawRect(x, y, x + max(2f, w / 280f), y + max(2f, h / 280f), paint)
                }
            }
            VfxEffectType.CINEMA_LETTERBOX -> {
                val barTarget = h * (0.095f * intensity.coerceIn(0.4f, 1f))
                val barH = barTarget * min(1f, bell * 1.4f)
                val pPaint = Paint().apply { color = Color.BLACK }
                canvas.drawRect(0f, 0f, w, barH, pPaint)
                canvas.drawRect(0f, h - barH, w, h, pPaint)
            }
            VfxEffectType.EMBERS_RISE -> {
                val rng = Random(2027 + vfx.id.hashCode())
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 26) {
                    val baseX = rng.nextFloat() * w
                    val driftY = (p * h * rng.nextDouble(0.35, 0.85).toFloat())
                    val py = h - ((driftY + rng.nextFloat() * h * 0.45f) % (h * 1.1f))
                    val px = baseX + sin(p * 6f + i * 0.9f).toFloat() * w * 0.045f
                    val r = max(3f, min(w, h) * rng.nextDouble(0.005, 0.014).toFloat())
                    val c = if (i % 2 == 0) accent else Color.rgb(255, 138, 36)
                    paint.color = withAlpha(c, (bell * intensity * (150f + (i % 3) * 35f)).roundToInt())
                    canvas.drawCircle(px, py, r, paint)
                }
            }
            VfxEffectType.RADAR_SWEEP -> {
                val cx = w * vfx.xFraction
                val cy = h * vfx.yFraction
                val maxR = min(w, h) * vfx.radiusFraction * 1.3f
                val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, min(w, h) * 0.004f)
                    color = withAlpha(accent, (bell * intensity * 120f).roundToInt())
                }
                for (k in 1..3) {
                    canvas.drawCircle(cx, cy, maxR * (k / 3f), ringPaint)
                }
                val sweepAngle = p * 360f * 1.5f
                val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, (bell * intensity * 80f).roundToInt())
                }
                val oval = RectF(cx - maxR, cy - maxR, cx + maxR, cy + maxR)
                canvas.drawArc(oval, sweepAngle - 42f, 42f, true, arcPaint)
            }
            VfxEffectType.LIGHT_LEAK_WARM -> {
                val sweepX = w * (0.15f + p * 0.70f)
                val leakR = max(w, h) * 0.65f
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(accent, (bell * intensity * 95f).roundToInt())
                    maskFilter = BlurMaskFilter(max(36f, min(w, h) * 0.14f), BlurMaskFilter.Blur.NORMAL)
                }
                canvas.drawCircle(sweepX, h * 0.25f, leakR * 0.55f, paint)
                paint.color = Color.argb((bell * intensity * 65f).roundToInt(), 255, 168, 76)
                canvas.drawCircle(w - sweepX, h * 0.78f, leakR * 0.42f, paint)
            }
            VfxEffectType.IMPACT_SHOCKWAVE -> {
                val cx = w * vfx.xFraction
                val cy = h * vfx.yFraction
                val maxR = hypotLike(w, h) * vfx.radiusFraction * 1.45f
                val curR = max(16f, maxR * p)
                val fade = (1f - p).coerceIn(0f, 1f)
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(4f, min(w, h) * 0.030f * fade)
                    color = withAlpha(accent, (fade * intensity * 220f).roundToInt())
                }
                canvas.drawCircle(cx, cy, curR, ring)
                val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, min(w, h) * 0.012f * fade)
                    color = Color.argb((fade * intensity * 185f).roundToInt(), 255, 255, 255)
                }
                canvas.drawCircle(cx, cy, curR * 0.86f, inner)
            }
            VfxEffectType.RAIN_STREAKS -> {
                val rng = Random(4201 + vfx.id.hashCode())
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    strokeCap = Paint.Cap.ROUND
                    strokeWidth = max(1.5f, min(w, h) * 0.0028f)
                }
                for (i in 0 until 42) {
                    val x = rng.nextFloat() * w
                    val y = ((rng.nextFloat() * h + p * h * 2.2f) % (h * 1.15f)) - h * 0.08f
                    val len = h * rng.nextDouble(0.04, 0.09).toFloat()
                    paint.color = Color.argb((bell * intensity * 85f).roundToInt(), 200, 224, 255)
                    canvas.drawLine(x, y, x - len * 0.16f, y + len, paint)
                }
            }
            VfxEffectType.SPOTLIGHT_DIM -> {
                val cx = w * vfx.xFraction
                val cy = h * vfx.yFraction
                val spotR = max(min(w, h) * vfx.radiusFraction * 1.1f, 80f)
                val dimAlpha = (bell * intensity * 155f).roundToInt().coerceIn(0, 195)
                val path = Path().apply {
                    addRect(0f, 0f, w, h, Path.Direction.CW)
                    addCircle(cx, cy, spotR, Path.Direction.CCW)
                }
                path.fillType = Path.FillType.EVEN_ODD
                canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(dimAlpha, 4, 6, 12)
                })
                canvas.drawCircle(cx, cy, spotR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(3f, min(w, h) * 0.005f)
                    color = withAlpha(accent, (bell * intensity * 145f).roundToInt())
                })
            }
            VfxEffectType.EDGE_COLOR_FLASH -> {
                // Soft beat-synced colored edge glow around the frame perimeter without washing out the subject
                val pulse = bell * bell * intensity
                val thickness = min(w, h) * 0.14f
                val alpha = (pulse * 150f).roundToInt().coerceIn(0, 195)
                val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
                edgePaint.shader = android.graphics.LinearGradient(
                    0f, 0f, thickness, 0f,
                    withAlpha(accent, alpha), withAlpha(accent, 0),
                    android.graphics.Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, thickness, h, edgePaint)
                edgePaint.shader = android.graphics.LinearGradient(
                    w, 0f, w - thickness, 0f,
                    withAlpha(accent, alpha), withAlpha(accent, 0),
                    android.graphics.Shader.TileMode.CLAMP
                )
                canvas.drawRect(w - thickness, 0f, w, h, edgePaint)
                edgePaint.shader = android.graphics.LinearGradient(
                    0f, 0f, 0f, thickness,
                    withAlpha(accent, alpha), withAlpha(accent, 0),
                    android.graphics.Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, thickness, edgePaint)
                edgePaint.shader = android.graphics.LinearGradient(
                    0f, h, 0f, h - thickness,
                    withAlpha(accent, alpha), withAlpha(accent, 0),
                    android.graphics.Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, h - thickness, w, h, edgePaint)
            }
            VfxEffectType.FILM_SCRATCH_DUST -> {
                // Subtle vertical celluloid scratches and organic dust specks
                val step = (p * 18f).toInt()
                val rng = Random(701 + vfx.id.hashCode() + step * 37)
                val scratchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    strokeWidth = max(1f, w * 0.0016f)
                }
                val scratchCount = 2 + (step % 3)
                for (i in 0 until scratchCount) {
                    val sx = rng.nextFloat() * w
                    val y0 = rng.nextFloat() * h * 0.35f
                    val y1 = min(h, y0 + h * rng.nextDouble(0.35, 0.90).toFloat())
                    val bright = if (i % 2 == 0) 245 else 24
                    scratchPaint.color = Color.argb((bell * intensity * 58f).roundToInt(), bright, bright, bright)
                    canvas.drawLine(sx, y0, sx + (rng.nextFloat() - 0.5f) * 3f, y1, scratchPaint)
                }
                val dustPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 16) {
                    val dx = rng.nextFloat() * w
                    val dy = rng.nextFloat() * h
                    val r = max(1.5f, min(w, h) * rng.nextDouble(0.002, 0.006).toFloat())
                    val bright = if (i % 3 == 0) 250 else 20
                    dustPaint.color = Color.argb((bell * intensity * 72f).roundToInt(), bright, bright, bright)
                    canvas.drawCircle(dx, dy, r, dustPaint)
                }
            }
            VfxEffectType.PRISM_ABERRATION -> {
                // Subtle RGB prism fringe along outer sides for energetic tech/music beats
                val spread = min(w, h) * (0.018f + 0.025f * bell) * intensity
                val alpha = (bell * intensity * 92f).roundToInt().coerceIn(0, 140)
                val pLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.LinearGradient(
                        0f, 0f, spread * 3.2f, 0f,
                        Color.argb(alpha, 255, 48, 96), Color.argb(0, 255, 48, 96),
                        android.graphics.Shader.TileMode.CLAMP
                    )
                }
                val pRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.LinearGradient(
                        w, 0f, w - spread * 3.2f, 0f,
                        Color.argb(alpha, 0, 229, 255), Color.argb(0, 0, 229, 255),
                        android.graphics.Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, spread * 3.2f, h, pLeft)
                canvas.drawRect(w - spread * 3.2f, 0f, w, h, pRight)
                // Diagonal prism refraction glints
                val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, min(w, h) * 0.004f)
                    color = Color.argb((alpha * 0.65f).roundToInt(), 180, 120, 255)
                }
                canvas.drawRect(spread * 0.4f, spread * 0.4f, w - spread * 0.4f, h - spread * 0.4f, glint)
            }
            VfxEffectType.RADIAL_BLUR_FOCUS -> {
                // Tunnel vignette pulling attention sharply to (xFraction, yFraction)
                val cx = w * vfx.xFraction
                val cy = h * vfx.yFraction
                val maxR = hypotLike(w, h) * 0.62f
                val darkAlpha = (bell * intensity * 145f).roundToInt().coerceIn(0, 190)
                val grad = android.graphics.RadialGradient(
                    cx, cy, max(60f, maxR),
                    intArrayOf(
                        Color.argb(0, 0, 0, 0),
                        Color.argb((darkAlpha * 0.25f).roundToInt(), 6, 10, 20),
                        Color.argb(darkAlpha, 4, 6, 14)
                    ),
                    floatArrayOf(0.28f, 0.58f, 1.0f),
                    android.graphics.Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = grad })
                val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    strokeCap = Paint.Cap.ROUND
                    strokeWidth = max(1.5f, min(w, h) * 0.0025f)
                    color = withAlpha(Color.WHITE, (bell * intensity * 46f).roundToInt())
                }
                val count = 18
                for (i in 0 until count) {
                    val angle = 2.0 * PI * i / count + p * 0.08
                    val x1 = cx + (cos(angle) * maxR * 0.58f).toFloat()
                    val y1 = cy + (sin(angle) * maxR * 0.58f).toFloat()
                    val x2 = cx + (cos(angle) * maxR * 1.05f).toFloat()
                    val y2 = cy + (sin(angle) * maxR * 1.05f).toFloat()
                    canvas.drawLine(x1, y1, x2, y2, streakPaint)
                }
            }
            else -> {
                VideoVfxStudioExtras.drawStudioVfx(canvas, w, h, vfx, p, bell, accent, intensity)
            }
        }
    }

    fun drawAnimatedCounter(
        canvas: Canvas,
        w: Float,
        h: Float,
        item: AnimatedCounterItem,
        timelineMs: Long,
        resolvedStartMs: Long,
        resolvedEndMs: Long,
        typeface: Typeface,
        animTransformAlpha: Float,
        animTransformScale: Float,
        animTranslateY: Float
    ) {
        val dur = max(1L, resolvedEndMs - resolvedStartMs).toFloat()
        // Count completes over first 70% of display window so viewers can read the final value cleanly
        val countProgress = (((timelineMs - resolvedStartMs).toFloat() / dur) / 0.70f).coerceIn(0f, 1f)
        val valueText = item.formattedValueAt(countProgress)
        val alphaInt = (animTransformAlpha * 255f).roundToInt().coerceIn(0, 255)
        if (alphaInt <= 2) return

        val accent = runCatching { Color.parseColor(item.accentColorHex.trim()) }.getOrDefault(Color.rgb(0, 229, 163))
        val valueSize = min(w, h) * 0.088f * item.scale
        val labelSize = valueSize * 0.34f

        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = valueSize
            color = withAlpha(Color.WHITE, alphaInt)
            textAlign = Paint.Align.CENTER
            setShadowLayer(8f, 0f, 3f, Color.argb((alphaInt * 0.65f).roundToInt(), 0, 0, 0))
        }
        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = labelSize
            color = withAlpha(accent, alphaInt)
            textAlign = Paint.Align.CENTER
        }

        val textW = max(valPaint.measureText(valueText), if (item.label.isNotBlank()) lblPaint.measureText(item.label) else 0f)
        val padH = valueSize * 0.52f
        val padV = valueSize * 0.28f
        val boxW = textW + padH * 2f
        val boxH = valueSize + (if (item.label.isNotBlank()) labelSize * 1.45f else 0f) + padV * 2f
        val cx = w * item.xFraction
        val cy = h * item.yFraction + animTranslateY * h
        val rect = RectF(cx - boxW * 0.5f, cy - boxH * 0.5f, cx + boxW * 0.5f, cy + boxH * 0.5f)
        val radius = boxH * 0.26f

        canvas.save()
        canvas.scale(animTransformScale, animTransformScale, cx, cy)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((alphaInt * 0.86f).roundToInt(), 12, 16, 26) }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(3f, valueSize * 0.055f)
            color = withAlpha(accent, alphaInt)
        }
        canvas.drawRoundRect(rect, radius, radius, bg)
        canvas.drawRoundRect(rect, radius, radius, border)

        val valBaseline = if (item.label.isNotBlank()) {
            rect.top + padV + valueSize * 0.86f
        } else {
            cy + valueSize * 0.34f
        }
        canvas.drawText(valueText, cx, valBaseline, valPaint)
        if (item.label.isNotBlank()) {
            canvas.drawText(item.label, cx, valBaseline + labelSize * 1.25f, lblPaint)
        }
        canvas.restore()
    }

    private fun hypotLike(a: Float, b: Float): Float = kotlin.math.sqrt(a * a + b * b)

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
