package com.yighy.jsonlchat.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yighy.jsonlchat.ui.theme.spacing

/** Gap between the rows of a group. */
val GroupGap = 2.dp

/** Behind the groups: a tone darker than their rows, which then stand out without a shadow. */
val groupedBackground: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun groupedTopBarColors(): TopAppBarColors = TopAppBarDefaults.topAppBarColors(
    containerColor = groupedBackground,
    scrolledContainerColor = groupedBackground
)

/**
 * Corner treatment for a row at [index] in a group of [count]: the outer edges of the group
 * keep the full radius while the seams between rows tighten, so that it reads as one container
 * split into slats.
 */
fun groupedShape(index: Int, count: Int): Shape {
    val outer = 24.dp
    val seam = 6.dp
    val top = if (index == 0) outer else seam
    val bottom = if (index == count - 1) outer else seam
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun groupedListItemShapes(index: Int, count: Int): ListItemShapes =
    ListItemDefaults.shapes(shape = groupedShape(index, count))

@Composable
fun groupedListItemColors(): ListItemColors =
    ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceBright)

/** A row of a group that holds something else than a list item. */
@Composable
fun GroupedSurface(index: Int, count: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceBright,
        shape = groupedShape(index, count),
        modifier = modifier.fillMaxWidth(),
        content = content
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GroupTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmallEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = MaterialTheme.spacing.large, bottom = MaterialTheme.spacing.small)
            .semantics { heading() }
    )
}
