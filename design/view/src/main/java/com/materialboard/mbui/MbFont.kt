package com.materialboard.mbui

import android.content.Context
import android.graphics.Typeface

/**
 * materialBoard's typeface: Google Sans Flex (SIL OFL 1.1), subset to Latin and instanced to two axes
 * (weight and roundness) by tools/build_font.py. Kana and kanji fall back to the phone's own Noto CJK.
 * One Typeface per (weight, round) pair is built once and cached.
 */
object MbFont {
    private const val PATH = "fonts/mb_sans.ttf"
    private val cache = HashMap<Int, Typeface>()
    @Volatile private var missing = false

    /** [weight] 100..1000, [round] 0..100 (Expressive's rounded variant for labels on keys and buttons). */
    fun get(ctx: Context, weight: Int, round: Int = 0): Typeface {
        val key = weight * 1000 + round
        synchronized(cache) { cache[key]?.let { return it } }
        val tf = if (missing) null else try {
            Typeface.Builder(ctx.applicationContext.assets, PATH)
                .setFontVariationSettings("'wght' $weight, 'ROND' $round")
                .build()
        } catch (e: Exception) { missing = true; null }
        val res = tf ?: Typeface.create(Typeface.DEFAULT, weight.coerceIn(1, 1000), false)
        synchronized(cache) { cache[key] = res }
        return res
    }

    fun regular(ctx: Context) = get(ctx, 400)
    fun medium(ctx: Context) = get(ctx, 500)
    fun semibold(ctx: Context) = get(ctx, 600)
    fun bold(ctx: Context) = get(ctx, 700)
}
