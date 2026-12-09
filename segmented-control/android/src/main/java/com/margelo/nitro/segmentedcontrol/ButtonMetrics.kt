package com.margelo.nitro.segmentedcontrol

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The few pieces of react-native-nitro-ui's Button (`ButtonContent.kt`) that the segments are
// measured against, copied here so this package does not carry the whole Button.

/** The library's size names against Material's container heights. Segments use [Medium]. */
internal enum class ButtonScale {
  Medium;

  /** The Material container height that padding, label style and corner are read from. */
  val height: Dp
    get() = ButtonDefaults.MinHeight

  /** The height the box is laid out at: the container token, never below the touch target. */
  val layoutHeight: Dp
    get() = if (height > MinTouchTargetHeight) height else MinTouchTargetHeight
}

/** Material 3's minimum interactive component size, which `Button` applies itself. */
internal val MinTouchTargetHeight = 48.dp

@Composable
internal fun buttonLabelStyle(scale: ButtonScale): TextStyle = ButtonDefaults.textStyleFor(scale.height)

/** The round resting and pressed shapes at [scale]. */
@Composable
internal fun roundButtonShapes(scale: ButtonScale): ButtonShapes = ButtonDefaults.shapesFor(scale.layoutHeight)
