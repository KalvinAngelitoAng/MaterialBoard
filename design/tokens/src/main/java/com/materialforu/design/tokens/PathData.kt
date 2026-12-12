package com.materialforu.design.tokens

/** One icon of [Symbols]: SVG path data on the 960-unit grid of Material Symbols (viewBox 0 -960 960 960). */
class Symbol(val name: String, val pathData: String, val autoMirror: Boolean = false) {
    /** The path as absolute move / line / cubic / quadratic / close commands, parsed once. */
    val commands: List<PathCmd> by lazy { PathData.parse(pathData) }
    override fun toString() = "Symbol($name)"

    companion object {
        /** Size of the grid the path data is written on. */
        const val GRID = 960f
        /** Top of the grid (y runs from −960 to 0). Add [GRID] to y to get 0..960. */
        const val MIN_Y = -960f
    }
}

/** A path command with absolute coordinates. Every SVG command is reduced to these five. */
sealed class PathCmd {
    data class MoveTo(val x: Float, val y: Float) : PathCmd()
    data class LineTo(val x: Float, val y: Float) : PathCmd()
    data class CubicTo(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val x: Float, val y: Float) : PathCmd()
    data class QuadTo(val x1: Float, val y1: Float, val x: Float, val y: Float) : PathCmd()
    data object Close : PathCmd()
}

/**
 * A small SVG path-data parser (M L H V C S Q T Z, absolute and relative). Material Symbols uses no arcs, so A is
 * rejected. Plain Kotlin, so both toolkits and the JVM tests share it.
 */
object PathData {
    fun parse(d: String): List<PathCmd> {
        val out = ArrayList<PathCmd>()
        val tok = Tokens(d)
        var cx = 0f; var cy = 0f            // current point
        var sx = 0f; var sy = 0f            // start of the subpath
        var lcx = 0f; var lcy = 0f          // last cubic control point (for S)
        var lqx = 0f; var lqy = 0f          // last quadratic control point (for T)
        var prev = ' '
        var cmd = ' '
        while (true) {
            val c = tok.command()
            if (c != null) cmd = c
            else if (!tok.hasNumber()) break
            else if (cmd == ' ') throw IllegalArgumentException("path data must start with a command")
            else if (cmd == 'M') cmd = 'L' else if (cmd == 'm') cmd = 'l'   // extra pairs after M are lines
            val rel = cmd.isLowerCase()
            val ox = if (rel) cx else 0f; val oy = if (rel) cy else 0f
            when (cmd.uppercaseChar()) {
                'M' -> { cx = ox + tok.num(); cy = oy + tok.num(); sx = cx; sy = cy; out += PathCmd.MoveTo(cx, cy) }
                'L' -> { cx = ox + tok.num(); cy = oy + tok.num(); out += PathCmd.LineTo(cx, cy) }
                'H' -> { cx = ox + tok.num(); out += PathCmd.LineTo(cx, cy) }
                'V' -> { cy = oy + tok.num(); out += PathCmd.LineTo(cx, cy) }
                'C' -> {
                    val x1 = ox + tok.num(); val y1 = oy + tok.num(); val x2 = ox + tok.num(); val y2 = oy + tok.num()
                    cx = ox + tok.num(); cy = oy + tok.num()
                    out += PathCmd.CubicTo(x1, y1, x2, y2, cx, cy); lcx = x2; lcy = y2
                }
                'S' -> {
                    val reflect = prev.uppercaseChar() == 'C' || prev.uppercaseChar() == 'S'
                    val x1 = if (reflect) 2 * cx - lcx else cx; val y1 = if (reflect) 2 * cy - lcy else cy
                    val x2 = ox + tok.num(); val y2 = oy + tok.num()
                    cx = ox + tok.num(); cy = oy + tok.num()
                    out += PathCmd.CubicTo(x1, y1, x2, y2, cx, cy); lcx = x2; lcy = y2
                }
                'Q' -> {
                    val x1 = ox + tok.num(); val y1 = oy + tok.num()
                    cx = ox + tok.num(); cy = oy + tok.num()
                    out += PathCmd.QuadTo(x1, y1, cx, cy); lqx = x1; lqy = y1
                }
                'T' -> {
                    val reflect = prev.uppercaseChar() == 'Q' || prev.uppercaseChar() == 'T'
                    val x1 = if (reflect) 2 * cx - lqx else cx; val y1 = if (reflect) 2 * cy - lqy else cy
                    cx = ox + tok.num(); cy = oy + tok.num()
                    out += PathCmd.QuadTo(x1, y1, cx, cy); lqx = x1; lqy = y1
                }
                'Z' -> { out += PathCmd.Close; cx = sx; cy = sy }
                else -> throw IllegalArgumentException("unsupported path command '$cmd'")
            }
            prev = cmd
            if (cmd == 'Z' || cmd == 'z') cmd = ' '.also { prev = 'Z' }
        }
        return out
    }

    private class Tokens(val s: String) {
        var i = 0
        private fun skip() { while (i < s.length && (s[i] == ' ' || s[i] == ',' || s[i] == '\n' || s[i] == '\t' || s[i] == '\r')) i++ }
        fun command(): Char? { skip(); return if (i < s.length && s[i].isLetter()) s[i++] else null }
        fun hasNumber(): Boolean { skip(); return i < s.length && (s[i].isDigit() || s[i] == '-' || s[i] == '+' || s[i] == '.') }
        fun num(): Float {
            skip()
            val start = i
            if (i < s.length && (s[i] == '-' || s[i] == '+')) i++
            var dot = false
            while (i < s.length) {
                val ch = s[i]
                if (ch.isDigit()) i++
                else if (ch == '.' && !dot) { dot = true; i++ }
                else if ((ch == 'e' || ch == 'E') && i + 1 < s.length && (s[i + 1].isDigit() || s[i + 1] == '-' || s[i + 1] == '+')) {
                    i += 2; while (i < s.length && s[i].isDigit()) i++; break
                } else break
            }
            require(i > start) { "number expected at $start in path data" }
            return s.substring(start, i).toFloat()
        }
    }

    /** Bounding box [minX, minY, maxX, maxY] of the end and control points (for tests). */
    fun bounds(cmds: List<PathCmd>): FloatArray {
        var a = Float.MAX_VALUE; var b = Float.MAX_VALUE; var c = -Float.MAX_VALUE; var d = -Float.MAX_VALUE
        fun p(x: Float, y: Float) { a = minOf(a, x); b = minOf(b, y); c = maxOf(c, x); d = maxOf(d, y) }
        for (m in cmds) when (m) {
            is PathCmd.MoveTo -> p(m.x, m.y)
            is PathCmd.LineTo -> p(m.x, m.y)
            is PathCmd.CubicTo -> { p(m.x1, m.y1); p(m.x2, m.y2); p(m.x, m.y) }
            is PathCmd.QuadTo -> { p(m.x1, m.y1); p(m.x, m.y) }
            PathCmd.Close -> {}
        }
        return floatArrayOf(a, b, c, d)
    }
}
