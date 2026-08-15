package com.yighy.jsonlchat.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The 8dp spacing system Material's expressive layout guidance asks for: margins, padding
 * and gaps come from a shared scale instead of ad-hoc `dp` literals, so density can be
 * tuned in one place rather than screen by screen.
 */
@Immutable
data class Spacing(
    /** Hairline gaps inside a component — icon to its label. */
    val extraSmall: Dp = 4.dp,
    /** Gap between tightly related items — consecutive chat bubbles. */
    val small: Dp = 8.dp,
    /** Default gap between siblings in a list or form. */
    val medium: Dp = 12.dp,
    /** Screen gutter, and padding inside a card. */
    val large: Dp = 16.dp,
    /** Padding inside roomy expressive containers. */
    val extraLarge: Dp = 24.dp,
    /** Separation between whole sections. */
    val section: Dp = 32.dp,
)

val LocalSpacing = staticCompositionLocalOf { Spacing() }

/** Reads as `MaterialTheme.spacing`, alongside `colorScheme` / `typography` / `shapes`. */
val MaterialTheme.spacing: Spacing
    @Composable
    @ReadOnlyComposable
    get() = LocalSpacing.current
