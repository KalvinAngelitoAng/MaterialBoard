package com.materialforu.design.tokens

/**
 * Colors are plain ARGB ints (0xAARRGGBB), the same layout as android.graphics.Color, so :design:view can use them
 * directly and :design:compose wraps them with Color(int). No android.* import here.
 */
object Argb {
    fun alpha(c: Int) = (c ushr 24) and 0xFF
    fun red(c: Int) = (c shr 16) and 0xFF
    fun green(c: Int) = (c shr 8) and 0xFF
    fun blue(c: Int) = c and 0xFF

    fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    fun rgb(r: Int, g: Int, b: Int): Int = argb(255, r, g, b)

    /** "3E5F90" or "#3E5F90" → opaque ARGB. */
    fun hex(s: String): Int = (0xFF000000 or s.trim().removePrefix("#").toLong(16)).toInt()

    /** "3E5F90" (upper case, no alpha). */
    fun toHex(c: Int): String = "%06X".format(c and 0xFFFFFF)

    /** Linear mix of every channel, t = 0 → a, t = 1 → b. */
    fun mix(a: Int, b: Int, t: Float): Int = argb(
        (alpha(a) + (alpha(b) - alpha(a)) * t).toInt(),
        (red(a) + (red(b) - red(a)) * t).toInt(),
        (green(a) + (green(b) - green(a)) * t).toInt(),
        (blue(a) + (blue(b) - blue(a)) * t).toInt(),
    )

    const val BLACK = 0xFF000000.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val GRAY = 0xFF888888.toInt()
}
