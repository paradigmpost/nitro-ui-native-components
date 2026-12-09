package com.margelo.nitro.segmentedcontrol

/**
 * The SegmentedControl's props as the view last applied them, and the event-count handshake over
 * the selected index. Plain fields: [SegmentedControlHost.render] reads them after each batch.
 */
internal class SegmentedControlModel {
  /** The segment labels: what renders and what decides the control's width. */
  var options = emptyArray<String>()

  /** [state]'s `displayed` as an `Int`; the two are always written together. */
  var displayed = 0

  var enabled = true

  /** ARGB `processColor` int of the selected segment, or `null` for the theme's own colours. */
  var tintColor: Int? = null

  var accessibilityLabel: String? = null

  /**
   * Event-count handshake over the selected index. A `Double` because it stores what React
   * sent raw: an index is only legal once clamped against [options], which may arrive later
   * in the same batch.
   */
  val state = NitroUiControlledValue<Double>(0.0)

  /** Uncontrolled seed, in units of [options]. Applied once, in `afterUpdate()`. */
  var defaultSelectedIndex: Double = 0.0

  var didApplyDefault = false

  var onChange: ((Double, Double) -> Unit)? = null

  /**
   * [index] as a whole number inside [options]: not-a-number goes to the first segment, past
   * the end to the last. Call it from `afterUpdate()`: `options` and the selection arrive in
   * one batch in no particular order.
   */
  fun clamp(index: Double): Int {
    val count = options.size
    if (count <= 0 || !index.isFinite()) {
      return 0
    }
    val rounded = index.toInt()
    if (rounded < 0) {
      return 0
    }
    return if (rounded > count - 1) count - 1 else rounded
  }

  /** [clamp] for the raw handshake value, which is what gets stored back. */
  fun clampToDouble(index: Double): Double = clamp(index).toDouble()
}
