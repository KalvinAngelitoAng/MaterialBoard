package com.materialboard.mbui

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Every animation in materialBoard is a spring (Material 3 Expressive motion): it starts from wherever the value is,
 * with whatever speed it has, so a new key press can interrupt an old one without a jump.
 *
 * Each spring has a base stiffness k and damping ratio z. The user tunes two things per animation:
 *   speed  (40..250 %): stiffness scales with speed², so the settle time scales with 1/speed
 *   bounce (0..85 %):   damping ratio = 1 - bounce (0 % = no overshoot at all)
 * plus a global level: full, calm (no overshoot anywhere) or off (values jump to the end).
 */
/** The motion settings [Motion.load] reads (implemented by each app's settings). */
interface MotionPrefs {
    /** 0 = full, 1 = calm (no bounce), 2 = off. */
    val motionLevel: Int
    /** Changes whenever a motion setting changes, so caches know when to reload. */
    val motionStamp: Int
    fun motionSpeed(key: String): Int
    fun motionBounce(key: String, def: Int): Int
}

object Motion {
    class Spec(val key: String, val label: String, val k: Float, val z: Float) {
        val defaultBounce get() = Math.round((1f - z) * 100f)
    }

    val SPECS = listOf(
        Spec("keyDown", "Tombol ditekan", 700f, 0.53f),
        Spec("keyUp", "Tombol dilepas", 380f, 0.41f),
        Spec("bubble", "Gelembung huruf", 600f, 0.53f),
        Spec("pill", "Pil saran", 520f, 0.66f),
        Spec("cand", "Kandidat 日本語", 520f, 0.66f),
        Spec("lang", "Ganti bahasa di spasi", 420f, 0.59f),
        Spec("caps", "Shift & capslock", 500f, 0.49f),
        Spec("ui", "Tombol & switch di aplikasi", 450f, 0.62f)
    )
    fun spec(key: String) = SPECS.first { it.key == key }

    const val FULL = 0; const val CALM = 1; const val OFF = 2

    @Volatile var level = FULL
        private set
    private val kCache = HashMap<String, Float>()
    private val dCache = HashMap<String, Float>()
    private var stamp = Int.MIN_VALUE

    /** Re-reads the motion settings when they changed (cheap to call often). */
    fun load(p: MotionPrefs) {
        val s = p.motionStamp
        if (s == stamp && kCache.isNotEmpty()) { level = p.motionLevel.coerceIn(0, 2); return }
        stamp = s
        level = p.motionLevel.coerceIn(0, 2)
        for (sp in SPECS) {
            val speed = p.motionSpeed(sp.key).coerceIn(40, 250)
            val bounce = p.motionBounce(sp.key, sp.defaultBounce).coerceIn(0, 85)
            val (k, d) = params(sp.k, speed, bounce)
            kCache[sp.key] = k; dCache[sp.key] = d
        }
    }

    /** Stiffness and damping for a base stiffness, speed % and bounce %. */
    fun params(baseK: Float, speed: Int, bounce: Int): Pair<Float, Float> {
        val k = baseK * (speed / 100f) * (speed / 100f)
        val z = max(0.08f, 1f - bounce / 100f)
        return k to 2f * z * sqrt(k)
    }

    fun k(key: String) = kCache[key] ?: spec(key).k
    /** Damping, with the global level applied (calm = never below critical damping). */
    fun d(key: String): Float {
        val k = k(key)
        val d = dCache[key] ?: (2f * spec(key).z * sqrt(k))
        return if (level == CALM) max(d, 2.05f * sqrt(k)) else d
    }

    /** Value of a spring released at 0 toward 1 after [t] seconds (closed form; used for staggered entrances). */
    fun stepResponse(t: Float, k: Float, d: Float): Float {
        if (t <= 0f) return 0f
        if (level == OFF) return 1f
        val w = sqrt(k); val z = d / (2f * w)
        return if (z < 1f) {
            val wd = w * sqrt(1f - z * z)
            1f - exp(-z * w * t) * (cos(wd * t) + z * w / wd * sin(wd * t))
        } else {
            1f - exp(-w * t) * (1f + w * t)          // critically damped (or slower): no overshoot
        }
    }

    /** How long until [stepResponse] is within 0.2 % of 1 (for knowing when to stop redrawing). */
    fun settleTime(k: Float, d: Float): Float {
        if (level == OFF) return 0f
        val w = sqrt(k); val z = (d / (2f * w)).coerceAtMost(1f)
        return (6.2f / (z * w)).coerceIn(0.05f, 3f)
    }
}

/**
 * One animated value. Call [to] to set a target, then [step] every frame until it returns false.
 * Integrates with small fixed sub-steps so it is stable at any frame rate.
 */
class Spring(var value: Float) {
    var target = value
        private set
    var velocity = 0f
    private var k = 500f
    private var d = 40f
    val moving get() = abs(value - target) > 0.0005f || abs(velocity) > 0.005f

    fun to(target: Float, key: String) = to(target, Motion.k(key), Motion.d(key))

    fun to(target: Float, k: Float, d: Float) {
        this.target = target; this.k = k; this.d = d
        if (Motion.level == Motion.OFF) snap(target)
    }

    fun snap(v: Float) { value = v; target = v; velocity = 0f }

    /** Advances by [dt] seconds. Returns true while still moving. Scale-free: tolerance is relative to [scale]. */
    fun step(dt: Float, scale: Float = 1f): Boolean {
        if (!moving(scale)) { value = target; velocity = 0f; return false }
        var left = dt.coerceAtMost(0.064f)
        while (left > 0f) {
            val h = minOf(left, 1f / 480f)
            val a = -k * (value - target) - d * velocity
            velocity += a * h
            value += velocity * h
            left -= h
        }
        return moving(scale)
    }

    private fun moving(scale: Float) = abs(value - target) > 0.0005f * scale || abs(velocity) > 0.005f * scale
}

/** Frame clock for a View: seconds since the previous frame (first frame and long pauses count as one frame). */
class FrameClock {
    private var last = 0L
    fun tick(): Float {
        val now = System.nanoTime()
        val dt = if (last == 0L) 1f / 60f else ((now - last) / 1e9f).coerceIn(0f, 1f / 20f)
        last = now
        return dt
    }
    fun reset() { last = 0L }
}
