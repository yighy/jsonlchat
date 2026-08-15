package com.yighy.jsonlchat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import kotlinx.coroutines.delay

/**
 * A large illustrative container whose silhouette drifts between two expressive polygons.
 *
 * Empty states and the first-run screen have nothing to show yet, so the shape itself carries
 * the motion — the "shape morphing" half of M3 Expressive, rather than a static blob.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MorphingHero(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 140.dp,
    iconSize: Dp = 56.dp,
    startShape: RoundedPolygon = MaterialShapes.Cookie9Sided,
    endShape: RoundedPolygon = MaterialShapes.Clover4Leaf,
) {
    var morphed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2_600)
            morphed = !morphed
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(rememberMorphingShape(start = startShape, end = endShape, morphed = morphed))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = contentColor,
        )
    }
}
