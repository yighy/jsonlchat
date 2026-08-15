package com.yighy.jsonlchat.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

// M3 Expressive corner scale, nudged one step rounder than the MD3 baseline. The whole app
// reads its containment shapes from here — cards, list items, dialogs, sheets and menus —
// so this is the single place that decides how soft the product feels.
//
// `largeIncreased` / `extraLargeIncreased` / `extraExtraLarge` are the corner tokens the
// Expressive update added; they back the grouped list-item and hero treatments.
val Shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    largeIncreased = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
    extraLargeIncreased = RoundedCornerShape(32.dp),
    extraExtraLarge = RoundedCornerShape(48.dp),
)
