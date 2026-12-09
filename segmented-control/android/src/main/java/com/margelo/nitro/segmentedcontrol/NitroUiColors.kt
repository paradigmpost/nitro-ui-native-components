package com.margelo.nitro.segmentedcontrol

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/** A Compose colour as `RRGGBB`, alpha dropped. */
internal fun Color.toRgbHex(): String = String.format("%06X", toArgb() and 0xFFFFFF)
