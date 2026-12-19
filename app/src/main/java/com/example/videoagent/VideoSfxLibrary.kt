package com.example.videoagent

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class SfxType(val label: String, val defaultDurationMs: Int) {
    POP("UI Pop", 130),
    WHOOSH("Air Whoosh", 290),
    DING("Clean Ding", 380),
    SPARKLE("Light Sparkle / Glint", 420),
    CLICK("Soft Typewriter Click", 65),
    BOOM_SOFT("Soft Cinematic Hit", 450),
    RISER("Tension Riser Build", 900),
    CAMERA_SHUTTER("Camera Flash Shutter", 180),
    GLITCH_ZAP("Digital Glitch Zap", 260),
    DRAMATIC_THUD("Deep Dramatic Thud", 620),
    SUCCESS_CHORD("Bright Success Chord", 680),
    TYPING_BURST("Keyboard Typing Burst", 420),
    COUNTDOWN_BEEP("Crisp Countdown Beep", 190),
    CASH_CHIME("Price / Cash Register Chime", 520);

    companion object {
        fun fromString(raw: String?): SfxType =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
                ?: when (raw?.trim()?.uppercase()) {
                    "SWISH", "SLIDE" -> WHOOSH
                    "CHIME", "BELL" -> DING
                    "GLINT", "SHIMMER", "MAGIC", "FLASH" -> SPARKLE
                    "TICK", "TAP", "TYPE" -> CLICK
                    "HIT", "BASS", "BOOM", "IMPACT" -> BOOM_SOFT
                    "RISE", "BUILD", "SWELL", "TENSION" -> RISER
                    "SHUTTER", "CAMERA", "SNAP", "PHOTO" -> CAMERA_SHUTTER
                    "GLITCH", "ZAP", "CYBER", "STATIC" -> GLITCH_ZAP
                    "THUD", "SUB", "DROP", "SLAM" -> DRAMATIC_THUD
                    "SUCCESS", "WIN", "LEVEL_UP", "CHORD", "VICTORY" -> SUCCESS_CHORD
                    "TYPING", "KEYBOARD", "TYPES" -> TYPING_BURST
                    "BEEP", "COUNTDOWN", "TIMER" -> COUNTDOWN_BEEP
                    "CASH", "MONEY", "COIN", "PRICE", "CHA_CHING" -> CASH_CHIME
                    else -> POP
                }
    }
}

data class SfxCueItem(
    val id: String = "sfx_${java.util.UUID.randomUUID().toString().take(6)}",
    val type: SfxType = SfxType.POP,
    val startMs: Long,
    val volume: Float = 0.55f,
    val anchorSpace: TimelineAnchorSpace = TimelineAnchorSpace.SOURCE_TIME
) {
    fun toJson(): org.json.JSONObject = org.json.JSONObject()
        .put("id", id)
        .put("type", type.name)
        .put("startMs", startMs)
        .put("volume", volume.toDouble())
        .put("anchorSpace", anchorSpace.name)

    companion object {
        fun fromJson(obj: org.json.JSONObject): SfxCueItem = SfxCueItem(
            id = obj.optString("id", "sfx_${java.util.UUID.randomUUID().toString().take(6)}"),
            type = SfxType.fromString(obj.optString("type", "POP")),
            startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L),
            volume = obj.optDouble("volume", 0.55).toFloat().coerceIn(0.05f, 1.5f),
            anchorSpace = TimelineAnchorSpace.fromString(obj.optString("anchorSpace", "SOURCE_TIME"))
        )
    }
}

/**
 * Pure-Kotlin procedural studio-grade SFX synthesizer.
 * Zero internet access, zero copyright risk, tiny memory footprint (each cue is < 35 KB mono float).
 */
object VideoSfxLibrary {

    private val cache = mutableMapOf<Pair<SfxType, Int>, FloatArray>()

    @Synchronized
    fun synthesizeMono(type: SfxType, sampleRateHz: Int): FloatArray {
        val sr = sampleRateHz.coerceIn(8_000, 48_000)
        return cache.getOrPut(type to sr) {
            val frames = ((type.defaultDurationMs * sr) / 1000L).toInt().coerceAtLeast(200)
            val out = FloatArray(frames)
            when (type) {
                SfxType.POP -> generatePop(out, sr)
                SfxType.WHOOSH -> generateWhoosh(out, sr)
                SfxType.DING -> generateDing(out, sr)
                SfxType.SPARKLE -> generateSparkle(out, sr)
                SfxType.CLICK -> generateClick(out, sr)
                SfxType.BOOM_SOFT -> generateBoomSoft(out, sr)
                SfxType.RISER -> generateRiser(out, sr)
                SfxType.CAMERA_SHUTTER -> generateCameraShutter(out, sr)
                SfxType.GLITCH_ZAP -> generateGlitchZap(out, sr)
                SfxType.DRAMATIC_THUD -> generateDramaticThud(out, sr)
                SfxType.SUCCESS_CHORD -> generateSuccessChord(out, sr)
                SfxType.TYPING_BURST -> generateTypingBurst(out, sr)
                SfxType.COUNTDOWN_BEEP -> generateCountdownBeep(out, sr)
                SfxType.CASH_CHIME -> generateCashChime(out, sr)
            }
            // Apply subtle soft clip to guarantee zero harsh peaks
            for (i in out.indices) {
                val v = out[i]
                out[i] = if (abs(v) > 0.85f) {
                    val sign = if (v >= 0f) 1f else -1f
                    sign * (0.85f + (abs(v) - 0.85f) / (1f + (abs(v) - 0.85f) * 6f))
                } else v
            }
            out
        }
    }

    private fun generatePop(out: FloatArray, sr: Int) {
        var phase = 0.0
        for (i in out.indices) {
            val t = i.toDouble() / sr
            val progress = i.toDouble() / out.size
            // Rising pitch sweep from 240Hz -> 690Hz with crisp decay
            val freq = 240.0 + 450.0 * (1.0 - exp(-t * 38.0))
            phase += 2.0 * PI * freq / sr
            val env = min(1.0, i / (sr * 0.004)) * exp(-progress * 6.5)
            out[i] = (sin(phase) * env * 0.72).toFloat()
        }
    }

    private fun generateWhoosh(out: FloatArray, sr: Int) {
        val rng = Random(42)
        var lp = 0.0
        var hpPrev = 0.0
        var prevIn = 0.0
        for (i in out.indices) {
            val p = i.toDouble() / out.size
            val noise = rng.nextDouble() * 2.0 - 1.0
            // Band-pass sweep peaking near the middle
            val bell = sin(p * PI)
            val cutoff = 0.06 + 0.36 * bell
            lp += cutoff * (noise - lp)
            val hp = lp - prevIn + 0.82 * hpPrev
            prevIn = lp
            hpPrev = hp
            val env = bell * bell
            out[i] = (hp * env * 0.42).toFloat().coerceIn(-0.9f, 0.9f)
        }
    }

    private fun generateDing(out: FloatArray, sr: Int) {
        for (i in out.indices) {
            val t = i.toDouble() / sr
            val env = min(1.0, i / (sr * 0.004)) * exp(-t * 7.8)
            val s = 0.65 * sin(2.0 * PI * 1046.5 * t) +
                0.25 * sin(2.0 * PI * 2093.0 * t) +
                0.10 * sin(2.0 * PI * 3136.0 * t)
            out[i] = (s * env * 0.52).toFloat()
        }
    }

    private fun generateSparkle(out: FloatArray, sr: Int) {
        val notes = doubleArrayOf(1568.0, 2093.0, 2637.0, 3136.0)
        for (i in out.indices) {
            val t = i.toDouble() / sr
            var sample = 0.0
            for (n in notes.indices) {
                val onset = n * 0.045
                if (t >= onset) {
                    val dt = t - onset
                    val env = min(1.0, dt / 0.003) * exp(-dt * 11.5)
                    sample += sin(2.0 * PI * notes[n] * dt) * env * 0.24
                }
            }
            out[i] = sample.toFloat()
        }
    }

    private fun generateClick(out: FloatArray, sr: Int) {
        val rng = Random(7)
        for (i in out.indices) {
            val t = i.toDouble() / sr
            val env = exp(-t * 110.0)
            val tone = sin(2.0 * PI * 1400.0 * t) * 0.55 + (rng.nextDouble() * 2.0 - 1.0) * 0.45
            out[i] = (tone * env * 0.48).toFloat()
        }
    }

    private fun generateBoomSoft(out: FloatArray, sr: Int) {
        var phase = 0.0
        for (i in out.indices) {
            val t = i.toDouble() / sr
            val freq = 48.0 + 78.0 * exp(-t * 14.0)
            phase += 2.0 * PI * freq / sr
            val env = min(1.0, i / (sr * 0.006)) * exp(-t * 6.0)
            out[i] = (sin(phase) * env * 0.78).toFloat()
        }
    }

    private fun generateRiser(out: FloatArray, sr: Int) {
        val rng = Random(99)
        var phase = 0.0
        var lp = 0.0
        for (i in out.indices) {
            val p = i.toDouble() / out.size
            val freq = 140.0 + 980.0 * p * p
            phase += 2.0 * PI * freq / sr
            val noise = rng.nextDouble() * 2.0 - 1.0
            lp += (0.04 + 0.30 * p) * (noise - lp)
            val env = p * p * min(1.0, (1.0 - p) * 18.0)
            out[i] = ((sin(phase) * 0.42 + lp * 0.38) * env).toFloat()
        }
    }

    private fun generateCameraShutter(out: FloatArray, sr: Int) {
        val rng = Random(17)
        for (i in out.indices) {
            val t = i.toDouble() / sr
            val noise = rng.nextDouble() * 2.0 - 1.0
            val snap1 = exp(-t * 95.0)
            val snap2 = if (t >= 0.055) exp(-(t - 0.055) * 110.0) else 0.0
            val env = snap1 + 0.85 * snap2
            val tone = sin(2.0 * PI * 1850.0 * t) * 0.32 + noise * 0.68
            out[i] = (tone * env * 0.56).toFloat()
        }
    }

    private fun generateGlitchZap(out: FloatArray, sr: Int) {
        val rng = Random(23)
        var phase = 0.0
        for (i in out.indices) {
            val p = i.toDouble() / out.size
            val step = (p * 10.0).toInt()
            val freq = when (step % 4) {
                0 -> 260.0
                1 -> 1320.0
                2 -> 540.0
                else -> 1980.0
            }
            phase += 2.0 * PI * freq / sr
            val sq = if (sin(phase) >= 0.0) 0.55 else -0.55
            val crush = (rng.nextDouble() * 2.0 - 1.0) * 0.30
            val env = min(1.0, i / (sr * 0.003)) * (1.0 - p * 0.88)
            out[i] = ((sq + crush) * env * 0.46).toFloat()
        }
    }

    private fun generateDramaticThud(out: FloatArray, sr: Int) {
        var phase = 0.0
        val rng = Random(31)
        var lp = 0.0
        for (i in out.indices) {
            val t = i.toDouble() / sr
            val freq = 38.0 + 96.0 * exp(-t * 18.0)
            phase += 2.0 * PI * freq / sr
            lp += 0.09 * ((rng.nextDouble() * 2.0 - 1.0) - lp)
            val env = min(1.0, i / (sr * 0.005)) * exp(-t * 4.5)
            val body = sin(phase) * 0.78 + lp * 0.25 * exp(-t * 10.0)
            out[i] = (body * env * 0.82).toFloat()
        }
    }

    private fun generateSuccessChord(out: FloatArray, sr: Int) {
        val freqs = doubleArrayOf(523.25, 659.25, 783.99, 1046.50) // C5 E5 G5 C6
        for (i in out.indices) {
            val t = i.toDouble() / sr
            var sum = 0.0
            for (n in freqs.indices) {
                val onset = n * 0.055
                if (t >= onset) {
                    val dt = t - onset
                    val env = min(1.0, dt / 0.006) * exp(-dt * 4.2)
                    sum += (0.78 * sin(2.0 * PI * freqs[n] * dt) + 0.22 * sin(4.0 * PI * freqs[n] * dt)) * env
                }
            }
            out[i] = (sum * 0.22).toFloat()
        }
    }

    private fun generateTypingBurst(out: FloatArray, sr: Int) {
        val rng = Random(55)
        val taps = doubleArrayOf(0.0, 0.068, 0.132, 0.205, 0.278, 0.345)
        for (i in out.indices) {
            val t = i.toDouble() / sr
            var s = 0.0
            for (idx in taps.indices) {
                val dt = t - taps[idx]
                if (dt >= 0.0 && dt < 0.055) {
                    val pitch = 1150.0 + (idx % 3) * 280.0
                    val env = exp(-dt * 140.0)
                    s += (sin(2.0 * PI * pitch * dt) * 0.5 + (rng.nextDouble() * 2.0 - 1.0) * 0.5) * env * 0.55
                }
            }
            out[i] = s.toFloat()
        }
    }

    private fun generateCountdownBeep(out: FloatArray, sr: Int) {
        for (i in out.indices) {
            val t = i.toDouble() / sr
            val env = min(1.0, i / (sr * 0.004)) * exp(-t * 14.0)
            val s = 0.8 * sin(2.0 * PI * 880.0 * t) + 0.2 * sin(2.0 * PI * 1760.0 * t)
            out[i] = (s * env * 0.54).toFloat()
        }
    }

    private fun generateCashChime(out: FloatArray, sr: Int) {
        val tones = doubleArrayOf(1318.5, 1975.5) // E6 -> B6 crisp bell
        for (i in out.indices) {
            val t = i.toDouble() / sr
            var s = 0.0
            for (n in tones.indices) {
                val onset = n * 0.075
                if (t >= onset) {
                    val dt = t - onset
                    val env = min(1.0, dt / 0.003) * exp(-dt * 6.8)
                    s += (0.72 * sin(2.0 * PI * tones[n] * dt) + 0.28 * sin(2.0 * PI * tones[n] * 2.0 * dt)) * env * 0.42
                }
            }
            out[i] = s.toFloat()
        }
    }
}
