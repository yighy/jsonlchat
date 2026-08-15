package com.yighy.jsonlchat.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import kotlin.math.abs

/**
 * The pool of expressive polygons the app draws identity shapes from. Deliberately a stable,
 * ordered list: a conversation keeps the same silhouette across launches because the index is
 * derived from its name.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val IdentityShapes: List<RoundedPolygon>
    get() = listOf(
        MaterialShapes.Cookie9Sided,
        MaterialShapes.Clover4Leaf,
        MaterialShapes.Sunny,
        MaterialShapes.Gem,
        MaterialShapes.Pentagon,
        MaterialShapes.Cookie6Sided,
        MaterialShapes.SoftBurst,
        MaterialShapes.Puffy,
    )

/** The polygon a name always resolves to. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun identityPolygonFor(name: String): RoundedPolygon =
    IdentityShapes[abs(name.hashCode()) % IdentityShapes.size]

/**
 * A [Shape] that renders a [Morph] frozen at [progress].
 *
 * Mirrors what `RoundedPolygon.toShape()` does for a static polygon — scale the normalised
 * path up to the drawing size, then centre it — but re-reads the morph on every frame so the
 * silhouette can animate between two polygons.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class MorphShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path: Path = morph.toPath(progress = progress)
        path.transform(Matrix().apply { scale(x = size.width, y = size.height) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

/**
 * A shape that eases between [start] and [end] as [morphed] flips, using the theme's
 * expressive spatial spring. This is the shape-morphing behaviour M3 Expressive uses to make
 * a container acknowledge a press or a state change.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberMorphingShape(
    start: RoundedPolygon,
    end: RoundedPolygon,
    morphed: Boolean,
): Shape {
    val morph = remember(start, end) { Morph(start, end) }
    val progress by animateFloatAsState(
        targetValue = if (morphed) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "shapeMorph",
    )
    return remember(morph, progress) { MorphShape(morph, progress) }
}
