package com.example.videoagent

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * 15 studio procedural SFX synthesizers extending VideoSfxLibrary from 29 to 44 cues.
 * Zero network, zero copyright risk, bounded mono PCM output.
 */
object VideoSfxStudioSynths {

    fun synthesize(type: SfxType, out: FloatArray, sr: Int): Boolean {
        when (type) {
            SfxType.STAMP_THUMP -> {
                var phase = 0.0
                val rng = Random(601)
                var lp = 0.0
                for (i in out.indices) {
                    val t = i.toDouble() / sr
                    val freq = 52.0 + 145.0 * exp(-t * 28.0)
                    phase += 2.0 * PI * freq / sr
                    lp += 0.22 * ((rng.nextDouble() * 2.0 - 1.0) - lp)
                    val env = min(1.0, t / 0.003) * exp(-t * 11.0)
                    val slap = lp * exp(-t * 36.0) * 0.55
                    out[i] = ((sin(phase) * 0.72 + slap) * env * 0.85).toFloat()
                }
            }
            SfxType.SONAR_PING -> {
                for (i in out.indices) {
                    val t = i.toDouble() / sr
                    val p1 = min(1.0, t / 0.004) * exp(-t * 6.5) * sin(2.0 * PI * 1396.9 * t)
                    val p2 = if (t >= 0.16) {
                        val dt = t - 0.16
                        min(1.0, dt / 0.004) * exp(-dt * 5.2) * sin(2.0 * PI * 1396.9 * dt) * 0.78
                    } else 0.0
                    out[i] = ((p1 + p2) * 0.52).toFloat()
                }
            }
            SfxType.COIN_STACK -> {
                val tones = doubleArrayOf(1567.98, 2093.0, 2637.02)
                for (i in out.indices) {
                    val t = i.toDouble() / sr
                    var s = 0.0
                    for (n in tones.indices) {
                        val dt = t - n * 0.06
                        if (dt >= 0.0) {
                            val env = min(1.0, dt / 0.002) * exp(-dt * 9.5)
                            s += (0.75 * sin(2.0 * PI * tones[n] * dt) + 0.25 * sin(4.0 * PI * tones[n] * dt)) * env
                        }
                    }
                    out[i] = (s * 0.34).toFloat()
                }
            }
            SfxType.ENTER_KEY -> {
                val rng = Random(607)
                for (i in out.indices) {
                    val t = i.toDouble() / sr
                    val env1 = exp(-t * 140.0)
                    val env2 = if (t >= 0.042) exp(-(t - 0.042) * 95.0) else 0.0
                    val n = rng.nextDouble() * 2.0 - 1.0
                    val s = (sin(2.0 * PI * 420.0 * t) * 0.6 + n * 0.4) * env1 +
                        (sin(2.0 * PI * 280.0 * t) * 0.5 + n * 0.5) * env2 * 0.8
                    out[i] = (s * 0.58).toFloat()
                }
            }
            SfxType.DOUBLE_CLICK -> {
                val rng = Random(613)
                for (i in out.indices) {
                    val t = i.toDouble() / sr
                    val c1 = exp(-t * 170.0)
                    val c2 = if (t >= 0.065) exp(-(t - 0.065) * 160.0) else 0.0
                    val tone = sin(2.0 * PI * 1850.0 * t) * 0.55 + (rng.nextDouble() * 2.0 - 1.0) * 0.45
                    out[i] = (tone * (c1 + c2 * 0.92) * 0.52).toFloat()
                }
            }
            SfxType.ZOOM_MOTOR -> {
                var phase = 0.0
                for (i in out.indices) {
                    val p = i.toDouble() / out.size
                    val freq = 180.0 + 210.0 * sin(p * PI)
                    phase += 2.0 * PI * freq / sr
                    val env = sin(p * PI)
                    val motor = sin(phase) * 0.55 + sin(phase * 2.0) * 0.25 + sin(phase * 3.0) * 0.12
                    out[i] = (motor * env * 0.36).toFloat()
                }
            }
            SfxType.VINYL_CRACKLE -> {
                val rng = Random(619)
                var lp = 0.0
                for (i in out.indices) {
                    val p = i.toDouble() / out.size
                    val base = (rng.nextDouble() * 2.0 - 1.0) * 0.08
                    val pop = if (rng.nextDouble() > 0.9965) (rng.nextDouble() * 2.0 - 1.0) * 0.72 else 0.0
                    lp += 0.35 * ((base + pop) - lp)
                    val env = min(1.0, p / 0.12) * min(1.0, (1.0 - p) / 0.18)
                    out[i] = (lp * env * 0.85).toFloat()
                }
            }
            SfxType.CLOCK_TICK -> {
                val rng = Random(631)
                for (i in out.indices) {
                    val t = i.toDouble() / sr
                    val beat = t % 0.5
                    val tick = if (beat < 0.03) {
                        val hi = if (((t / 0.5).toInt() % 2) == 0) 2100.0 else 1680.0
                        (sin(2.0 * PI * hi * beat) * 0.65 + (rng.nextDouble() * 2.0 - 1.0) * 0.35) * exp(-beat * 180.0)
                    } else 0.0
                    out[i] = (tick * 0.52).toFloat()
                }
            }
            SfxType.MESSAGE_POP -> {
                var phase = 0.0
                for (i in out.indices) {
                    val t = i.toDouble() / sr
                    val p = i.toDouble() / out.size
                    val freq = 380.0 + 460.0 * (1.0 - exp(-t * 32.0))
                    phase += 2.0 * PI * freq / sr
                    val env = min(1.0, t / 0.004) * exp(-p * 7.2)
                    out[i] = ((sin(phase) * 0.82 + sin(phase * 2.0) * 0.18) * env * 0.55).toFloat()
                }
            }
            SfxType.MAGIC_SHIMMER -> {
                val freqs = doubleArrayOf(1046.5, 1318.5, 1568.0, 2093.0, 2637.0, 3136.0)
                for (i in out.indices) {
                    val t = i.toDouble() / sr
                    var s = 0.0
                    for (n in freqs.indices) {
                        val dt = t - n * 0.055
                        if (dt >= 0.0) {
                            val env = min(1.0, dt / 0.01) * exp(-dt * 4.5)
                            s += sin(2.0 * PI * freqs[n] * dt) * env * 0.18
                        }
                    }
                    out[i] = s.toFloat()
                }
            }
            SfxType.ELECTRIC_SPARK -> {
                val rng = Random(643)
                var phase = 0.0
                for (i in out.indices) {
                    val t = i.toDouble() / sr
                    val p = i.toDouble() / out.size
                    val mod = 680.0 + 1600.0 * abs(sin(t * 95.0))
                    phase += 2.0 * PI * mod / sr
                    val burst = (sin(phase) * 0.4 + (rng.nextDouble() * 2.0 - 1.0) * 0.6)
                    val env = min(1.0, t / 0.003) * exp(-p * 5.2) * (0.65 + 0.35 * sin(t * 140.0))
                    out[i] = (burst * env * 0.48).toFloat()
                }
            }
            SfxType.PENCIL_SKETCH -> {
                val rng = Random(653)
                var lp = 0.0
                var prev = 0.0
                var hp = 0.0
                for (i in out.indices) {
                    val p = i.toDouble() / out.size
                    val t = i.toDouble() / sr
                    val noise = rng.nextDouble() * 2.0 - 1.0
                    lp += 0.34 * (noise - lp)
                    hp = lp - prev + 0.58 * hp
                    prev = lp
                    val strokes = 0.55 + 0.45 * abs(sin(t * 18.0))
                    val env = min(1.0, p / 0.06) * min(1.0, (1.0 - p) / 0.12) * strokes
                    out[i] = (hp * env * 0.34).toFloat().coerceIn(-0.85f, 0.85f)
                }
            }
            SfxType.BELL_SOFT -> {
                for (i in out.indices) {
                    val t = i.toDouble() / sr
                    val env = min(1.0, t / 0.006) * exp(-t * 3.8)
                    val s = 0.62 * sin(2.0 * PI * 783.99 * t) +
                        0.26 * sin(2.0 * PI * 1567.98 * t) +
                        0.12 * sin(2.0 * PI * 2351.97 * t)
                    out[i] = (s * env * 0.44).toFloat()
                }
            }
            SfxType.SWOOSH_LOW -> {
                val rng = Random(661)
                var lp = 0.0
                for (i in out.indices) {
                    val p = i.toDouble() / out.size
                    val bell = sin(p * PI)
                    val noise = rng.nextDouble() * 2.0 - 1.0
                    lp += (0.03 + 0.11 * bell) * (noise - lp)
                    out[i] = (lp * bell * bell * 0.88).toFloat().coerceIn(-0.9f, 0.9f)
                }
            }
            SfxType.PHONE_BUZZ -> {
                for (i in out.indices) {
                    val t = i.toDouble() / sr
                    val gate = when {
                        t in 0.0..0.14 -> 1.0
                        t in 0.21..0.35 -> 0.92
                        else -> 0.0
                    }
                    val buzz = sin(2.0 * PI * 145.0 * t) * 0.62 + sin(2.0 * PI * 290.0 * t) * 0.38
                    out[i] = (buzz * gate * 0.45).toFloat()
                }
            }
            else -> return false
        }
        return true
    }
}
