package com.materialforu.design.tokens

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Every animation in the material apps is a spring (Material 3 Expressive motion).
 *
 * A spring kind has a base stiffness [SpringKind.k] (at speed 100 %) and a damping ratio [SpringKind.z] (at the
 * default bounce). The user tunes two things:
 *   speed  ([SPEED_MIN]..[SPEED_MAX] %): stiffness scales with speed², so the settle time scales with 1/speed
 *   bounce ([BOUNCE_MIN]..[BOUNCE_MAX] %): damping ratio = 1 − bounce × [SpringKind.bounceScale] (0 % = no overshoot)
 * plus one global [Level]: full, calm (no overshoot anywhere) or off (values jump to the end).
 *
 * materialBoard tunes speed and bounce per kind (keyDown, keyUp, …); materialVault and materialArchive use one speed
 * and one bounce for every kind. Both read the same kinds and the same formula from here.
 */
class SpringKind(
    val key: String,
    val label: String,
    /** Stiffness at speed 100 %. */
    val k: Float,
    /** Damping ratio at the default bounce. */
    val z: Float,
    /** How strongly the bounce setting lowers this kind's damping (1 = fully, 0.5 = half). */
    val bounceScale: Float = 1f,
    /** The damping ratio never goes below this, whatever the bounce. */
    val minZ: Float = 0.08f,
) {
    /** This kind's own default bounce, in %. */
    val defaultBounce: Int get() = Math.round((1f - z) / bounceScale * 100f).coerceIn(BOUNCE_MIN, BOUNCE_MAX)

    /** Damping ratio for a bounce in %. */
    fun dampingRatio(bounce: Int): Float = max(minZ, 1f - bounce.coerceIn(BOUNCE_MIN, BOUNCE_MAX) / 100f * bounceScale)

    /** Stiffness for a speed in %. */
    fun stiffness(speed: Int): Float { val s = speed.coerceIn(SPEED_MIN, SPEED_MAX) / 100f; return k * s * s }

    companion object {
        const val SPEED_MIN = 40
        const val SPEED_MAX = 250
        const val BOUNCE_MIN = 0
        const val BOUNCE_MAX = 85
    }
}

enum class Level(val label: String) {
    /** Springs as tuned. */
    Full("Penuh"),
    /** Never below critical damping: things still glide but never overshoot. */
    Calm("Tenang"),
    /** No animation: every value jumps to its end. */
    Off("Mati");

    companion object {
        /** 0 = full, 1 = calm, 2 = off (the int every app stores). */
        fun of(i: Int): Level = entries.getOrElse(i) { Full }
    }
}

object Springs {
    const val DEFAULT_SPEED = 100
    /** Default bounce of the apps that have one global bounce (Vault, Archive). */
    const val DEFAULT_BOUNCE = 45
    /** Haptic feedback is on unless the user turns it off. */
    const val DEFAULT_HAPTICS = true
    /** Calm keeps damping at least this many times the critical damping 2·√k. */
    const val CALM_DAMPING = 1.025f

    // ---- materialBoard: one kind per keyboard animation ----
    val keyDown = SpringKind("keyDown", "Tombol ditekan", 700f, 0.53f)
    val keyUp = SpringKind("keyUp", "Tombol dilepas", 380f, 0.41f)
    val bubble = SpringKind("bubble", "Gelembung huruf", 600f, 0.53f)
    val pill = SpringKind("pill", "Pil saran", 520f, 0.66f)
    val cand = SpringKind("cand", "Kandidat 日本語", 520f, 0.66f)
    val lang = SpringKind("lang", "Ganti bahasa di spasi", 420f, 0.59f)
    val caps = SpringKind("caps", "Shift & capslock", 500f, 0.49f)
    /** Buttons and switches inside the apps (View kit, used by Board and Vault). */
    val ui = SpringKind("ui", "Tombol & switch di aplikasi", 450f, 0.62f)

    /** The kinds materialBoard lets the user tune one by one, in the order of its settings page. */
    val keyboard: List<SpringKind> = listOf(keyDown, keyUp, bubble, pill, cand, lang, caps, ui)

    // ---- Compose kit (materialArchive): one global speed and bounce ----
    /** Presses, selection, size, corners: follows the bounce fully. */
    val bouncy = SpringKind("bouncy", "Tekan & pilih", 400f, 0.55f, bounceScale = 1f, minZ = 0.15f)
    /** Colors and small moves: half the bounce. */
    val snappy = SpringKind("snappy", "Warna & gerak kecil", 1500f, 0.775f, bounceScale = 0.5f, minZ = 0.3f)
    /** Screen transitions and navigation: a third of the bounce. */
    val screen = SpringKind("screen", "Pindah layar", 380f, 0.8425f, bounceScale = 0.35f, minZ = 0.5f)

    val all: List<SpringKind> = keyboard + listOf(bouncy, snappy, screen)
    fun kind(key: String): SpringKind = all.first { it.key == key }

    /** Stiffness and damping coefficient (not ratio) for a base stiffness, speed % and bounce %, with bounce scale 1. */
    fun params(baseK: Float, speed: Int, bounce: Int): Pair<Float, Float> {
        val s = speed.coerceIn(SpringKind.SPEED_MIN, SpringKind.SPEED_MAX) / 100f
        val k = baseK * s * s
        val z = max(0.08f, 1f - bounce.coerceIn(SpringKind.BOUNCE_MIN, SpringKind.BOUNCE_MAX) / 100f)
        return k to 2f * z * sqrt(k)
    }

    /** Damping ratio after the global level (calm = never below critical). */
    fun ratioFor(level: Level, z: Float): Float = if (level == Level.Calm) max(z, CALM_DAMPING) else z

    /** Damping coefficient after the global level. */
    fun dampingFor(level: Level, k: Float, d: Float): Float =
        if (level == Level.Calm) max(d, 2f * CALM_DAMPING * sqrt(k)) else d

    /** Value of a spring released at 0 toward 1 after [t] seconds (closed form; used for staggered entrances). */
    fun stepResponse(t: Float, k: Float, d: Float, level: Level = Level.Full): Float {
        if (t <= 0f) return 0f
        if (level == Level.Off) return 1f
        val w = sqrt(k); val z = d / (2f * w)
        return if (z < 1f) {
            val wd = w * sqrt(1f - z * z)
            1f - exp(-z * w * t) * (cos(wd * t) + z * w / wd * sin(wd * t))
        } else {
            1f - exp(-w * t) * (1f + w * t)          // critically damped (or slower): no overshoot
        }
    }

    /** How long until [stepResponse] is within 0.2 % of 1 (for knowing when to stop redrawing). */
    fun settleTime(k: Float, d: Float, level: Level = Level.Full): Float {
        if (level == Level.Off) return 0f
        val w = sqrt(k); val z = (d / (2f * w)).coerceAtMost(1f)
        return (6.2f / (z * w)).coerceIn(0.05f, 3f)
    }
}
