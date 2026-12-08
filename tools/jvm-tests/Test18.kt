import com.materialboard.mbui.*
import com.nekokeys.keyboard.*

/** Spring motion: settles, overshoots only when it should, interrupts smoothly, honours speed/bounce/level. */
fun main() {
    var fails = 0
    fun check(n: String, ok: Boolean, x: String = "") { if (!ok) fails++; println((if (ok) "PASS " else "FAIL ") + n + (if (x.isEmpty()) "" else "  [$x]")) }

    fun run(s: Spring, seconds: Float, fps: Int = 60): Pair<Float, Float> {    // returns (max value, time to settle)
        var mx = s.value; var tSettle = -1f; var t = 0f
        val dt = 1f / fps
        while (t < seconds) { val moving = s.step(dt); t += dt; mx = maxOf(mx, s.value); if (!moving && tSettle < 0) tSettle = t }
        return mx to tSettle
    }

    for (spec in Motion.SPECS) {
        val (k, d) = Motion.params(spec.k, 100, spec.defaultBounce)
        val s = Spring(0f); s.to(1f, k, d)
        val (mx, settle) = run(s, 3f)
        check("${spec.key}: settles at the target", s.value == 1f && settle in 0.05f..1.6f, "settle=$settle")
        check("${spec.key}: overshoot matches its bounce", (mx > 1.005f) == (spec.defaultBounce > 1), "max=$mx bounce=${spec.defaultBounce}")
    }
    // bounce 0 never overshoots, high bounce overshoots more
    val (k0, d0) = Motion.params(500f, 100, 0)
    val s0 = Spring(0f); s0.to(1f, k0, d0)
    check("bounce 0 = no overshoot", run(s0, 3f).first <= 1.0005f)
    val (k8, d8) = Motion.params(500f, 100, 80)
    val s8 = Spring(0f); s8.to(1f, k8, d8)
    check("bounce 80 = clear overshoot", run(s8, 3f).first > 1.3f)
    // speed: twice as fast settles in about half the time
    val (ka, da) = Motion.params(500f, 100, 30); val (kb, db) = Motion.params(500f, 200, 30)
    val sa = Spring(0f); sa.to(1f, ka, da); val ta = run(sa, 3f).second
    val sb = Spring(0f); sb.to(1f, kb, db); val tb = run(sb, 3f).second
    check("speed 200% settles about twice as fast", tb in ta * 0.4f..ta * 0.65f, "100%=$ta 200%=$tb")
    // frame rate independence
    val s30 = Spring(0f); s30.to(1f, ka, da); val s120 = Spring(0f); s120.to(1f, ka, da)
    repeat(9) { s30.step(1f / 30f) }; repeat(36) { s120.step(1f / 120f) }
    check("same motion at 30 and 120 fps", kotlin.math.abs(s30.value - s120.value) < 0.01f, "${s30.value} vs ${s120.value}")
    // interruption keeps velocity (no jump)
    val si = Spring(0f); si.to(1f, ka, da); repeat(5) { si.step(1f / 60f) }
    val before = si.value; val v = si.velocity
    si.to(0f, ka, da)
    check("retarget keeps position and velocity", si.value == before && si.velocity == v)
    si.step(1f / 60f)
    check("retargeted spring moves smoothly", kotlin.math.abs(si.value - before) < 0.1f)
    // closed-form entrance matches the simulation
    val sim = Spring(0f); sim.to(1f, ka, da); repeat(12) { sim.step(1f / 60f) }
    val cf = Motion.stepResponse(12f / 60f, ka, da)
    check("closed-form step response matches simulation", kotlin.math.abs(sim.value - cf) < 0.01f, "${sim.value} vs $cf")
    check("settle time is positive and bounded", Motion.settleTime(ka, da) in 0.05f..3f)
    // a huge frame gap does not explode
    val sg = Spring(0f); sg.to(1f, 5000f, 10f); sg.step(5f)
    check("long pause stays stable", sg.value.isFinite() && kotlin.math.abs(sg.value) < 5f, "${sg.value}")
    println(if (fails == 0) "ALL PASSED" else "$fails FAILED")
    if (fails > 0) System.exit(1)
}
