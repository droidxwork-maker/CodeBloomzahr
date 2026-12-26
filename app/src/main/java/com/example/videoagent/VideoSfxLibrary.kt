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
    CASH_CHIME("Price / Cash Register Chime", 520),
    WRONG_BUZZER("Wrong / Myth-Bust Buzzer", 360),
    MARKER_WRITE("Marker / Chalk Stroke Write", 390),
    REVERSE_WHOOSH("Reverse Suction Whoosh", 440),
    SUB_DROP("Cinematic Sub-Bass Drop", 980),
    TAPE_STOP("Vinyl / Tape Slowdown Stop", 560),
    RECORD_SCRATCH("DJ Record Scratch Cut", 280),
    HEARTBEAT("Tension Double Heartbeat", 760),
    GLASS_SHATTER("Crisp Glass Shatter Burst", 520),
    SWIPE_SOFT("Airy Soft Card Swipe", 220),
    LEVEL_UP_FANFARE("Level-Up Achievement Fanfare", 780),
    PAPER_FLIP("Crisp Paper Page Flip", 260),
    NOTIFICATION_PING("Clean Notification Ping", 340),
    CAMERA_FOCUS_BEEP("Camera Autofocus Double Beep", 230),
    LOW_TENSION_DRONE("Subtle Low Tension Drone", 1600),
    SOFT_CLAP("Soft Percussive Accent Clap", 210),
    STAMP_THUMP("Rubber Stamp Ink Thump", 340),
    SONAR_PING("Alert Sonar Double-Ping", 620),
    COIN_STACK("Coin Stack Success Cascade", 480),
    ENTER_KEY("Keyboard Enter Key Thunk", 180),
    DOUBLE_CLICK("Mouse Double-Click Tap", 210),
    ZOOM_MOTOR("Camera Lens Zoom Motor", 540),
    VINYL_CRACKLE("Warm Vinyl Crackle Ambience", 1800),
    CLOCK_TICK("Crisp Clock Tick-Tock", 1500),
    MESSAGE_POP("Soft Chat Message Pop", 190),
    MAGIC_SHIMMER("Ethereal Magic Shimmer Sweep", 780),
    ELECTRIC_SPARK("Crisp Electric Spark Zap", 310),
    PENCIL_SKETCH("Pencil Sketch Paper Friction", 620),
    BELL_SOFT("Warm Soft Chime Bell", 720),
    SWOOSH_LOW("Deep Low Air Swoosh", 520),
    PHONE_BUZZ("Dual Phone Vibrate Buzz", 420);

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
                    "THUD", "SLAM" -> DRAMATIC_THUD
                    "SUCCESS", "WIN", "CHORD", "VICTORY" -> SUCCESS_CHORD
                    "TYPING", "KEYBOARD", "TYPES" -> TYPING_BURST
                    "BEEP", "COUNTDOWN", "TIMER" -> COUNTDOWN_BEEP
                    "CASH", "MONEY", "COIN", "PRICE", "CHA_CHING" -> CASH_CHIME
                    "BUZZER", "WRONG", "ERROR", "FAIL", "MYTH", "REJECT", "NO" -> WRONG_BUZZER
                    "MARKER", "PEN", "DRAW", "SKETCH", "WRITE", "CIRCLE", "CHALK" -> MARKER_WRITE
                    "REVERSE", "REV_WHOOSH", "SUCTION", "WHOOSH_IN", "REWIND" -> REVERSE_WHOOSH
                    "SUB", "SUB_DROP", "BASS_DROP", "DROP", "EPIC_DROP" -> SUB_DROP
                    "TAPE", "VINYL_STOP", "SLOWDOWN", "STOP" -> TAPE_STOP
                    "SCRATCH", "DJ", "RECORD", "PAUSE_CUT" -> RECORD_SCRATCH
                    "HEART", "PULSE", "LUB_DUB", "SUSPENSE" -> HEARTBEAT
                    "GLASS", "SHATTER", "BREAK", "CRASH", "SMASH" -> GLASS_SHATTER
                    "SWIPE", "SOFT_SWIPE", "CARD_SLIDE", "FLICK" -> SWIPE_SOFT
                    "LEVEL_UP", "FANFARE", "ACHIEVEMENT", "CELEBRATE", "UNLOCK" -> LEVEL_UP_FANFARE
                    "PAPER", "PAGE", "FLIP", "CITATION", "DOCUMENT" -> PAPER_FLIP
                    "PING", "NOTIFY", "NOTIFICATION", "ALERT_PING", "MSG" -> NOTIFICATION_PING
                    "FOCUS", "FOCUS_BEEP", "AUTOFOCUS", "CAMERA_BEEP" -> CAMERA_FOCUS_BEEP
                    "DRONE", "TENSION_DRONE", "BED", "AMBIENT_DARK", "HUM" -> LOW_TENSION_DRONE
                    "CLAP", "SNAP_CLAP", "HANDCLAP", "BEAT_CLAP" -> SOFT_CLAP
                    "STAMP", "VERDICT_STAMP", "INK_THUMP" -> STAMP_THUMP
                    "SONAR", "RADAR_PING" -> SONAR_PING
                    "COINS", "COIN_CASCADE", "REWARD" -> COIN_STACK
                    "ENTER", "RETURN_KEY" -> ENTER_KEY
                    "DBL_CLICK", "MOUSE_CLICK" -> DOUBLE_CLICK
                    "MOTOR", "LENS_ZOOM" -> ZOOM_MOTOR
                    "VINYL", "CRACKLE", "LOFI" -> VINYL_CRACKLE
                    "CLOCK", "TICK_TOCK", "STOPWATCH" -> CLOCK_TICK
                    "MESSAGE", "DM_POP", "BUBBLE_POP" -> MESSAGE_POP
                    "WAND", "FAIRY", "SPARKLE_SWEEP" -> MAGIC_SHIMMER
                    "SPARK", "ELECTRIC", "BOLT" -> ELECTRIC_SPARK
                    "PENCIL", "DRAWING", "SCRIBBLE" -> PENCIL_SKETCH
                    "SOFT_BELL", "MEDITATION_BELL" -> BELL_SOFT
                    "LOW_SWOOSH", "DEEP_WHOOSH" -> SWOOSH_LOW
                    "VIBRATE", "BUZZ", "HAPTIC" -> PHONE_BUZZ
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
 * Pure-Kotlin procedural studio-grade SFX synthesizer (29 cues).
 * Zero internet access, zero copyright risk, tiny memory footprint (each cue is < 260 KB mono float).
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
                SfxType.WRONG_BUZZER -> generateWrongBuzzer(out, sr)
                SfxType.MARKER_WRITE -> generateMarkerWrite(out, sr)
                SfxType.REVERSE_WHOOSH -> generateReverseWhoosh(out, sr)
                SfxType.SUB_DROP -> generateSubDrop(out, sr)
                SfxType.TAPE_STOP -> generateTapeStop(out, sr)
                SfxType.RECORD_SCRATCH -> generateRecordScratch(out, sr)
                SfxType.HEARTBEAT -> generateHeartbeat(out, sr)
                SfxType.GLASS_SHATTER -> generateGlassShatter(out, sr)
                SfxType.SWIPE_SOFT -> generateSwipeSoft(out, sr)
                SfxType.LEVEL_UP_FANFARE -> generateLevelUpFanfare(out, sr)
                SfxType.PAPER_FLIP -> generatePaperFlip(out, sr)
                SfxType.NOTIFICATION_PING -> generateNotificationPing(out, sr)
                SfxType.CAMERA_FOCUS_BEEP -> generateCameraFocusBeep(out, sr)
                SfxType.LOW_TENSION_DRONE -> generateLowTensionDrone(out, sr)
                SfxType.SOFT_CLAP -> generateSoftClap(out, sr)
                else -> VideoSfxStudioSynths.synthesize(type, out, sr)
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

    private fun generateWrongBuzzer(out: FloatArray, sr: Int) {
        // Two-pulse slightly detuned low saw/square buzzer ideal for myth-busting / REJECT_X stamps
        for (i in out.indices) {
            val t = i.toDouble() / sr
            val p = i.toDouble() / out.size
            val pulseEnv = when {
                t < 0.145 -> min(1.0, t / 0.005) * (1.0 - (t / 0.145) * 0.25)
                t in 0.175..0.34 -> min(1.0, (t - 0.175) / 0.005) * exp(-(t - 0.175) * 6.0)
                else -> 0.0
            }
            val saw1 = 2.0 * ((t * 142.0) % 1.0) - 1.0
            val saw2 = 2.0 * ((t * 149.5) % 1.0) - 1.0
            val harmonic = sin(2.0 * PI * 284.0 * t) * 0.35
            val fadeOut = min(1.0, (1.0 - p) * 16.0)
            out[i] = ((saw1 * 0.32 + saw2 * 0.32 + harmonic) * pulseEnv * fadeOut * 0.56).toFloat()
        }
    }

    private fun generateMarkerWrite(out: FloatArray, sr: Int) {
        // Organic felt-tip marker stroke friction for PathMeasure draw-on circles & underlines
        val rng = Random(127)
        var lp = 0.0
        var hpPrev = 0.0
        var prevIn = 0.0
        for (i in out.indices) {
            val p = i.toDouble() / out.size
            val noise = rng.nextDouble() * 2.0 - 1.0
            val flutter = 0.55 + 0.45 * sin(2.0 * PI * 14.5 * (i.toDouble() / sr))
            val cutoff = 0.22 + 0.26 * flutter
            lp += cutoff * (noise - lp)
            val bp = lp - prevIn + 0.68 * hpPrev
            prevIn = lp
            hpPrev = bp
            val env = min(1.0, p / 0.08) * min(1.0, (1.0 - p) / 0.18) * (0.7 + 0.3 * sin(p * PI * 2.0))
            out[i] = (bp * env * 0.36).toFloat().coerceIn(-0.88f, 0.88f)
        }
    }

    private fun generateReverseWhoosh(out: FloatArray, sr: Int) {
        // Accelerating suction build ending in a crisp cutoff (pairs cleanly before scene transitions)
        val rng = Random(64)
        var lp = 0.0
        var hpPrev = 0.0
        var prevIn = 0.0
        var phase = 0.0
        for (i in out.indices) {
            val p = i.toDouble() / out.size
            val curve = p * p * p
            val noise = rng.nextDouble() * 2.0 - 1.0
            lp += (0.05 + 0.44 * curve) * (noise - lp)
            val bp = lp - prevIn + 0.78 * hpPrev
            prevIn = lp
            hpPrev = bp
            phase += 2.0 * PI * (120.0 + 780.0 * curve) / sr
            val tailCutoff = min(1.0, (1.0 - p) * 28.0)
            val env = curve * tailCutoff
            out[i] = ((bp * 0.46 + sin(phase) * 0.24) * env).toFloat().coerceIn(-0.9f, 0.9f)
        }
    }

    private fun generateSubDrop(out: FloatArray, sr: Int) {
        // Deep trailer-style pitch drop from 140Hz -> 34Hz with subtle harmonic warmth
        var phase = 0.0
        var overPhase = 0.0
        for (i in out.indices) {
            val t = i.toDouble() / sr
            val p = i.toDouble() / out.size
            val freq = 34.0 + 106.0 * exp(-t * 4.8)
            phase += 2.0 * PI * freq / sr
            overPhase += 2.0 * PI * (freq * 2.0) / sr
            val env = min(1.0, i / (sr * 0.008)) * exp(-p * 3.1)
            val tone = sin(phase) * 0.82 + sin(overPhase) * 0.18 * exp(-t * 5.0)
            out[i] = (tone * env * 0.84).toFloat()
        }
    }

    private fun generateTapeStop(out: FloatArray, sr: Int) {
        // Classic spinning-down pitch deceleration ending in a muted thump
        var phase = 0.0
        val rng = Random(88)
        for (i in out.indices) {
            val p = i.toDouble() / out.size
            val speed = (1.0 - p) * (1.0 - p)
            val freq = 42.0 + 480.0 * speed
            phase += 2.0 * PI * freq / sr
            val body = sin(phase) * 0.62 + sin(phase * 1.5) * 0.24 + (rng.nextDouble() * 2.0 - 1.0) * 0.06
            val env = min(1.0, p / 0.02) * min(1.0, (1.0 - p) * 9.0)
            out[i] = (body * env * 0.62).toFloat()
        }
    }

    private fun generateRecordScratch(out: FloatArray, sr: Int) {
        // Quick back-and-forth DJ scratch for plot twists and comedy cuts
        var phase = 0.0
        val rng = Random(111)
        var lp = 0.0
        for (i in out.indices) {
            val p = i.toDouble() / out.size
            val sweep = sin(p * PI * 3.2)
            val freq = 380.0 + 620.0 * sweep
            phase += 2.0 * PI * abs(freq) / sr
            val noise = rng.nextDouble() * 2.0 - 1.0
            lp += (0.18 + 0.28 * abs(sweep)) * (noise - lp)
            val env = min(1.0, p / 0.05) * min(1.0, (1.0 - p) / 0.12)
            val tone = (sin(phase) * 0.55 + lp * 0.35) * env
            out[i] = (tone * 0.56).toFloat()
        }
    }

    private fun generateHeartbeat(out: FloatArray, sr: Int) {
        // Realistic double lub-dub low pulse for suspense, mystery, or documentary tension
        var phase1 = 0.0
        var phase2 = 0.0
        for (i in out.indices) {
            val t = i.toDouble() / sr
            val f1 = 44.0 + 42.0 * exp(-t * 22.0)
            phase1 += 2.0 * PI * f1 / sr
            val lub = min(1.0, t / 0.012) * exp(-t * 11.0) * sin(phase1)

            var dub = 0.0
            if (t >= 0.24) {
                val dt = t - 0.24
                val f2 = 40.0 + 34.0 * exp(-dt * 24.0)
                phase2 += 2.0 * PI * f2 / sr
                dub = min(1.0, dt / 0.010) * exp(-dt * 13.0) * sin(phase2) * 0.78
            }
            out[i] = ((lub + dub) * 0.80).toFloat()
        }
    }

    private fun generateGlassShatter(out: FloatArray, sr: Int) {
        // Crisp impact transient + scattered high crystalline shard pings
        val rng = Random(212)
        val shardFreqs = doubleArrayOf(2120.0, 2790.0, 3440.0, 4120.0, 4880.0, 3090.0, 3810.0)
        val shardOnsets = doubleArrayOf(0.0, 0.014, 0.032, 0.058, 0.088, 0.132, 0.185)
        for (i in out.indices) {
            val t = i.toDouble() / sr
            var s = 0.0
            val crack = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 28.0) * 0.48
            s += crack
            for (k in shardFreqs.indices) {
                val dt = t - shardOnsets[k]
                if (dt >= 0.0) {
                    val env = min(1.0, dt / 0.002) * exp(-dt * (12.0 + k * 2.1))
                    s += sin(2.0 * PI * shardFreqs[k] * dt) * env * 0.19
                }
            }
            out[i] = (s * 0.70).toFloat().coerceIn(-0.92f, 0.92f)
        }
    }

    private fun generateSwipeSoft(out: FloatArray, sr: Int) {
        // Gentle airy swipe ideal for clean glass card / checklist / lower-third entrances
        val rng = Random(303)
        var lp = 0.0
        var hpPrev = 0.0
        var prevIn = 0.0
        for (i in out.indices) {
            val p = i.toDouble() / out.size
            val noise = rng.nextDouble() * 2.0 - 1.0
            val bell = sin(p * PI)
            lp += (0.14 + 0.24 * bell) * (noise - lp)
            val hp = lp - prevIn + 0.74 * hpPrev
            prevIn = lp
            hpPrev = hp
            val env = bell * bell * bell
            out[i] = (hp * env * 0.34).toFloat().coerceIn(-0.8f, 0.8f)
        }
    }

    private fun generateLevelUpFanfare(out: FloatArray, sr: Int) {
        // Ascending energetic 4-note major arpeggio + octave sparkle shimmer
        val notes = doubleArrayOf(587.33, 739.99, 880.0, 1174.66, 1479.98) // D5 F#5 A5 D6 F#6
        for (i in out.indices) {
            val t = i.toDouble() / sr
            var s = 0.0
            for (n in notes.indices) {
                val onset = n * 0.068
                if (t >= onset) {
                    val dt = t - onset
                    val env = min(1.0, dt / 0.005) * exp(-dt * if (n == notes.lastIndex) 3.4 else 5.8)
                    val tone = 0.72 * sin(2.0 * PI * notes[n] * dt) +
                        0.20 * sin(4.0 * PI * notes[n] * dt) +
                        0.08 * sin(6.0 * PI * notes[n] * dt)
                    s += tone * env * 0.26
                }
            }
            out[i] = s.toFloat()
        }
    }

    private fun generatePaperFlip(out: FloatArray, sr: Int) {
        // Crisp high-band parchment rustle for source citations, quotes, and card flips
        val rng = Random(404)
        var lp = 0.0
        var hpPrev = 0.0
        var prevIn = 0.0
        for (i in out.indices) {
            val p = i.toDouble() / out.size
            val noise = rng.nextDouble() * 2.0 - 1.0
            val crest = sin(p * PI)
            val flutter = 0.65 + 0.35 * sin(p * PI * 6.0)
            lp += (0.28 + 0.34 * crest) * (noise - lp)
            val hp = lp - prevIn + 0.62 * hpPrev
            prevIn = lp
            hpPrev = hp
            val env = min(1.0, p / 0.08) * exp(-p * 3.2) * flutter
            out[i] = (hp * env * 0.42).toFloat().coerceIn(-0.85f, 0.85f)
        }
    }

    private fun generateNotificationPing(out: FloatArray, sr: Int) {
        // Modern clean glass double-harmonic ping (B5 -> F#6 shimmer)
        for (i in out.indices) {
            val t = i.toDouble() / sr
            val s1 = if (t >= 0.0) {
                val env = min(1.0, t / 0.004) * exp(-t * 9.0)
                (0.76 * sin(2.0 * PI * 987.77 * t) + 0.24 * sin(2.0 * PI * 1975.53 * t)) * env
            } else 0.0
            val s2 = if (t >= 0.065) {
                val dt = t - 0.065
                val env = min(1.0, dt / 0.004) * exp(-dt * 8.2)
                (0.72 * sin(2.0 * PI * 1479.98 * dt) + 0.28 * sin(2.0 * PI * 2959.96 * dt)) * env
            } else 0.0
            out[i] = ((s1 * 0.42) + (s2 * 0.48)).toFloat()
        }
    }

    private fun generateCameraFocusBeep(out: FloatArray, sr: Int) {
        // Authentic DSLR dual autofocus lock beep (2250Hz crisp pulses)
        for (i in out.indices) {
            val t = i.toDouble() / sr
            val pulse = when {
                t in 0.0..0.065 -> min(1.0, t / 0.003) * min(1.0, (0.065 - t) / 0.006)
                t in 0.105..0.175 -> min(1.0, (t - 0.105) / 0.003) * min(1.0, (0.175 - t) / 0.008)
                else -> 0.0
            }
            val wave = 0.84 * sin(2.0 * PI * 2240.0 * t) + 0.16 * sin(2.0 * PI * 4480.0 * t)
            out[i] = (wave * pulse * 0.46).toFloat()
        }
    }

    private fun generateLowTensionDrone(out: FloatArray, sr: Int) {
        // Subtle detuned dark cinematic fifth drone with smooth fade-in and fade-out
        var p1 = 0.0
        var p2 = 0.0
        var p3 = 0.0
        for (i in out.indices) {
            val p = i.toDouble() / out.size
            val lfo = sin(2.0 * PI * p * 1.5)
            p1 += 2.0 * PI * (55.0 + lfo * 0.6) / sr
            p2 += 2.0 * PI * (55.45 - lfo * 0.4) / sr
            p3 += 2.0 * PI * (82.41 + lfo * 0.5) / sr // Fifth above A1
            val env = min(1.0, p / 0.22) * min(1.0, (1.0 - p) / 0.28)
            val body = sin(p1) * 0.42 + sin(p2) * 0.36 + sin(p3) * 0.22
            out[i] = (body * env * 0.48).toFloat()
        }
    }

    private fun generateSoftClap(out: FloatArray, sr: Int) {
        // Tight studio multi-transient clap for beat cuts and list reveals
        val rng = Random(515)
        val bursts = doubleArrayOf(0.0, 0.011, 0.022)
        var lp = 0.0
        var hpPrev = 0.0
        var prevIn = 0.0
        for (i in out.indices) {
            val t = i.toDouble() / sr
            val noise = rng.nextDouble() * 2.0 - 1.0
            lp += 0.42 * (noise - lp)
            val bp = lp - prevIn + 0.55 * hpPrev
            prevIn = lp
            hpPrev = bp
            var env = 0.0
            for (b in bursts) {
                val dt = t - b
                if (dt >= 0.0) env += exp(-dt * 85.0) * 0.48
            }
            env += exp(-t * 19.0) * 0.42
            out[i] = (bp * env * 0.68).toFloat().coerceIn(-0.9f, 0.9f)
        }
    }
}
