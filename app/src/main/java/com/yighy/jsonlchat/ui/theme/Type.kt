package com.yighy.jsonlchat.ui.theme

import androidx.compose.material3.Typography

// The M3 Expressive type scale — 15 baseline styles plus the 15 emphasized variants that
// carry the heavier weight used for selected states, unread content and primary actions —
// already ships as the default `Typography()`. Overriding individual styles by hand (as
// this file used to do for bodyLarge) only restates the defaults while risking drift from
// the spec, so the scale is taken wholesale.
//
// Roboto stays: it is the Material typeface, and MD3 only expects a swap when a product
// deliberately customises the type scale.
val Typography = Typography()
