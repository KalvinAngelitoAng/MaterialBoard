package com.materialboard.mbui

import com.materialforu.design.tokens.Level
import com.materialforu.design.tokens.SpringKind
import com.materialforu.design.tokens.Springs
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Every animation in materialBoard and materialVault is a spring (Material 3 Expressive motion): it starts from
 * wherever the value is, with whatever speed it has, so a new key press can interrupt an old one without a jump.
 *
 * The kinds, their base stiffness and damping, the speed and bounce ranges and the three levels (full, calm, off) all
 * come from :design:tokens ([Springs]); this object only caches what the user tuned.
 */
/** The motion settings [Motion.load] reads (implemented by each app's settings). */
interface MotionPrefs {
    /** 0 = full, 1 = calm (no bounce), 2 = off. */
    val motionLevel: Int
    /** Changes whenever a motion setting changes, so caches know when to reload. */
    val motionStamp: Int
    fun motionSpeed(key: String): Int
    fun motionBounce(key: String, def: Int): Int
    /** "Getaran": haptic ticks of the kit's switches, button groups and sliders. */
    val haptics: Boolean get() = Springs.DEFAULT_HAPTICS
}

object Motion {
    /** The kinds the user can tune one by one (materialBoard's motion page), from tokens. */
    val SPECS: List<SpringKind> get() = Springs.keyboard
    fun spec(key: String): SpringKind = Springs.kind(key)

    const val FULL = 0; const val CALM = 1; const val OFF = 2
    /** Labels of the three levels, the same in every app: Penuh, Tenang, Mati. */
    val LEVEL_LABELS: List<String> get() = Level.entries.map { it.label }

    @Volatile var level = FULL
        private set
    private val tokenLevel get() = Level.of(level)
    private val kCache = HashMap<String, Float>()
    private val dCache = HashMap<String, Float>()
    private var stamp = Int.MIN_VALUE

    /** Re-reads the motion settings when they changed (cheap to call often). */
    fun load(p: MotionPrefs) {
        Haptics.enabled = p.haptics
        val s = p.motionStamp
        if (s == stamp && kCache.isNotEmpty()) { level = p.motionLevel.coerceIn(0, 2); return }
        stamp = s
        level = p.motionLevel.coerceIn(0, 2)
        for (sp in SPECS) {
            val speed = p.motionSpeed(sp.key).coerceIn(SpringKind.SPEED_MIN, SpringKind.SPEED_MAX)
            val bounce = p.motionBounce(sp.key, sp.defaultBounce).coerceIn(SpringKind.BOUNCE_MIN, SpringKind.BOUNCE_MAX)
            val (k, d) = params(sp.k, speed, bounce)
            kCache[sp.key] = k; dCache[sp.key] = d
        }
    }

    /** Stiffness and damping for a base stiffness, speed % and bounce %. */
    fun params(baseK: Float, speed: Int, bounce: Int): Pair<Float, Float> = Springs.params(baseK, speed, bounce)

    fun k(key: String) = kCache[key] ?: spec(key).k
    /** Damping, with the global level applied (calm = never below critical damping). */
    fun d(key: String): Float {
        val k = k(key)
        val d = dCache[key] ?: (2f * spec(key).z * sqrt(k))
        return Springs.dampingFor(tokenLevel, k, d)
    }

    /** Value of a spring released at 0 toward 1 after [t] seconds (closed form; used for staggered entrances). */
    fun stepResponse(t: Float, k: Float, d: Float): Float = Springs.stepResponse(t, k, d, tokenLevel)

    /** How long until [stepResponse] is within 0.2 % of 1 (for knowing when to stop redrawing). */
    fun settleTime(k: Float, d: Float): Float = Springs.settleTime(k, d, tokenLevel)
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
