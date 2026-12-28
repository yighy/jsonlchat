package com.yighy.jsonlchat.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.currentCoroutineContext

private const val TURN_MS = 5_000

/** Mixes the bits of the hash (MurmurHash3's last step), as those of like names are close. */
private fun seedOf(name: String): Int {
    var h = name.lowercase().hashCode()
    h = (h xor (h ushr 16)) * 0x85ebca6b.toInt()
    h = (h xor (h ushr 13)) * 0xc2b2ae35.toInt()
    return (h xor (h ushr 16)) and Int.MAX_VALUE
}

/**
 * The initial of a conversation on a shape and a colour of its own, always the same for a given
 * name. While [active], that is while an answer is being written, the shape changes and turns.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChannelAvatar(name: String, active: Boolean, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val colors = MaterialTheme.colorScheme
    val seed = remember(name) { seedOf(name) }
    val (container, content) = when (seed % 4) {
        0 -> colors.primaryFixedDim to colors.onPrimaryFixed
        1 -> colors.tertiaryContainer to colors.onTertiaryContainer
        2 -> colors.secondaryFixedDim to colors.onSecondaryFixed
        else -> colors.tertiaryFixedDim to colors.onTertiaryFixed
    }
    val shapes = remember {
        listOf(
            MaterialShapes.Cookie6Sided, MaterialShapes.Cookie4Sided,
            MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf
        )
    }
    val shape = rememberMorphingShape(
        start = shapes[seed / 4 % shapes.size],
        end = MaterialShapes.SoftBurst,
        morphed = active
    )

    val turn = remember { Animatable(0f) }
    val settle = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(active) {
        // With animations off in the system settings, each turn would last a single frame
        if (currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        while (active) {
            val left = 360f - turn.value
            turn.animateTo(360f, tween((TURN_MS * left / 360f).toInt(), easing = LinearEasing))
            turn.snapTo(0f)
        }
        if (turn.value != 0f) {
            turn.animateTo(360f, settle)
            turn.snapTo(0f)
        }
    }

    // The name is always written next to it
    Box(modifier = modifier.size(size).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = turn.value }
                .background(container, shape)
        )
        Text(
            name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#",
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = content
        )
    }
}
