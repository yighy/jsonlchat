package com.yighy.jsonlchat.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.yighy.jsonlchat.R
import com.yighy.jsonlchat.model.Message
import com.yighy.jsonlchat.model.Reaction
import com.yighy.jsonlchat.ui.theme.spacing
import kotlinx.coroutines.launch

/** What one can answer with a single touch. */
private val Emojis = listOf("👍", "❤️", "😂", "😮", "😢", "🙄")

/** What a long press on a message opens, [mine] being the reaction the user already gave. */
@Composable
internal fun MessageMenu(
    expanded: Boolean,
    reactions: List<Reaction>,
    mine: String?,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onDismiss: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, shape = MaterialTheme.shapes.extraLarge) {
        Row(modifier = Modifier.padding(horizontal = MaterialTheme.spacing.small)) {
            for (emoji in Emojis) {
                val chosen = emoji == mine
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (chosen) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .clickable { onReact(emoji) }
                        .semantics { selected = chosen }
                ) {
                    Text(emoji, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        // Who it was matters in a conversation with several
        for ((emoji, by) in reactions.groupBy { it.reaction }) {
            Text(
                "$emoji  ${by.joinToString { it.user }}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = 264.dp)
                    .padding(horizontal = MaterialTheme.spacing.large, vertical = MaterialTheme.spacing.extraSmall)
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.reply)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null) },
            onClick = onReply
        )
    }
}

private val ChipOverlap = 8.dp

/** The reactions to a message, over the lower edge of its bubble. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReactionChip(reactions: List<Reaction>, onClick: () -> Unit) {
    // Still shown while the last one leaves
    var last by remember { mutableStateOf(reactions) }
    if (reactions.isNotEmpty()) last = reactions
    AnimatedVisibility(
        visible = reactions.isNotEmpty(),
        enter = scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeIn(),
        exit = scaleOut(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(),
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val overlap = ChipOverlap.roundToPx().coerceAtMost(placeable.height)
                layout(placeable.width, placeable.height - overlap) { placeable.place(0, -overlap) }
            }
            .padding(horizontal = MaterialTheme.spacing.medium)
    ) {
        val description = last.joinToString { "${it.user} ${it.reaction}" }
        // Not a Surface with a click: it would take up the 48 dp of a button, far off the bubble.
        // A long press on that one does the same.
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            // Cuts it out of the bubble
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .semantics { contentDescription = description }
        ) {
            val kinds = last.map { it.reaction }.distinct()
            Text(
                kinds.joinToString(" ") + if (last.size > kinds.size) " ${last.size}" else "",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            )
        }
    }
}

/** Slides [content] under the finger, towards the end of the line, and calls [onReply] past a point. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SwipeToReply(onReply: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val reach = with(LocalDensity.current) { 64.dp.toPx() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    var pulled by remember { mutableFloatStateOf(0f) }
    val shift = remember { Animatable(0f) }
    val dragging = rememberDraggableState { delta ->
        val before = pulled
        pulled = (pulled + delta).coerceAtLeast(0f)
        if (before < reach && pulled >= reach) {
            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        }
        // Held back once far enough
        scope.launch { shift.snapTo(if (pulled < reach) pulled else reach + (pulled - reach) * 0.15f) }
    }
    Box(
        modifier = modifier.draggable(
            state = dragging,
            orientation = Orientation.Horizontal,
            reverseDirection = rtl,
            onDragStopped = {
                if (pulled >= reach) onReply()
                pulled = 0f
                shift.animateTo(0f, spring)
            }
        )
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.Reply,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = MaterialTheme.spacing.small)
                .graphicsLayer {
                    val progress = (shift.value / reach).coerceIn(0f, 1f)
                    alpha = progress
                    scaleX = 0.5f + 0.5f * progress
                    scaleY = scaleX
                }
        )
        Box(modifier = Modifier.graphicsLayer { translationX = if (rtl) -shift.value else shift.value }) { content() }
    }
}

/** The beginning of the message that is replied to. */
@Composable
internal fun Quote(message: Message, color: Color, modifier: Modifier = Modifier) {
    Surface(shape = MaterialTheme.shapes.medium, color = color, contentColor = LocalContentColor.current, modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = MaterialTheme.spacing.medium, vertical = 6.dp)) {
            Text(
                message.user,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                remember(message.message) { message.message.take(200).replace('\n', ' ') },
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Above the text field, while what is written replies to [message]. */
@Composable
internal fun ReplyingTo(message: Message, onCancel: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = MaterialTheme.spacing.medium, end = MaterialTheme.spacing.small)
            .padding(top = MaterialTheme.spacing.small)
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.Reply,
            contentDescription = stringResource(R.string.replying),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = MaterialTheme.spacing.small)
        )
        Quote(message, MaterialTheme.colorScheme.surfaceContainerHigh, Modifier.weight(1f))
        IconButton(onClick = onCancel) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.reply_cancel))
        }
    }
}
