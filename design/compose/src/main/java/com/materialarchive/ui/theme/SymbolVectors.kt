package com.materialarchive.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.unit.dp
import com.materialforu.design.tokens.Components
import com.materialforu.design.tokens.PathCmd
import com.materialforu.design.tokens.Symbol

// The shared icon set (:design:tokens Symbols, Material Symbols Rounded) as Compose ImageVectors, so materialArchive
// shows exactly the icons materialBoard and materialVault draw. Use: Icon(Symbols.Search.vector, …).

private val vectors = HashMap<Symbol, ImageVector>()

/** This icon as a 24 dp [ImageVector] (built once, then cached). */
val Symbol.vector: ImageVector
    get() = synchronized(vectors) { vectors.getOrPut(this) { buildVector(this) } }

private fun buildVector(s: Symbol): ImageVector {
    val dy = -Symbol.MIN_Y
    val nodes = s.commands.map { c ->
        when (c) {
            is PathCmd.MoveTo -> PathNode.MoveTo(c.x, c.y + dy)
            is PathCmd.LineTo -> PathNode.LineTo(c.x, c.y + dy)
            is PathCmd.CubicTo -> PathNode.CurveTo(c.x1, c.y1 + dy, c.x2, c.y2 + dy, c.x, c.y + dy)
            is PathCmd.QuadTo -> PathNode.QuadTo(c.x1, c.y1 + dy, c.x, c.y + dy)
            PathCmd.Close -> PathNode.Close
        }
    }
    return ImageVector.Builder(
        name = s.name,
        defaultWidth = Components.ICON.dp,
        defaultHeight = Components.ICON.dp,
        viewportWidth = Symbol.GRID,
        viewportHeight = Symbol.GRID,
        autoMirror = s.autoMirror,
    ).addPath(pathData = nodes, fill = SolidColor(Color.Black)).build()
}
