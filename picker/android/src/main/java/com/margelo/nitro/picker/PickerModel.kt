package com.margelo.nitro.picker

/**
 * The Picker's state: what the props set and what the user picked. Plain fields, written on the
 * UI thread; [PickerHostView] paints the views from them.
 */
internal class PickerModel {
  /** The choices: what the popup, wheel or radio group lists. */
  var options: Array<String> = emptyArray()

  /** [state]'s `displayed` as an `Int`, clamped to [options]. The two are written together. */
  var displayed = 0

  /** `'menu'`, `'wheel'` or `'radio'`. Only `'menu'` is a popup. */
  var variant = "menu"

  /** The picker's label: the menu field's floating label, and the others' accessibility name. */
  var label: String? = null

  var enabled = true

  /** ARGB colour of the accent, or `null` for the theme's own colours. */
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

  /** What screen readers call the control: an explicit `accessibilityLabel` wins over `label`. */
  val spokenLabel: String?
    get() = accessibilityLabel ?: label

  /** The chosen option's text, or `''` while [options] is empty. */
  val title: String
    get() = options.getOrNull(displayed) ?: ""

  /**
   * [index] as a whole number inside [options]: not-a-number goes to the first choice, past
   * the end to the last. Call it from `afterUpdate()`: `options` and the selection arrive in
   * one batch in no particular order.
   */
  fun clamp(index: Double): Int {
    val count = options.size
    if (count <= 0 || !index.isFinite()) return 0
    val rounded = index.toInt()
    if (rounded < 0) return 0
    return if (rounded > count - 1) count - 1 else rounded
  }

  /** [clamp] for the raw handshake value, which is what gets stored back. */
  fun clampToDouble(index: Double): Double = clamp(index).toDouble()

  /**
   * The one place a pick is applied. A disabled control, or a pick of the row already shown,
   * reports nothing and returns false.
   */
  fun applyUserSelection(index: Int): Boolean {
    if (!enabled) return false
    val chosen = clamp(index.toDouble())
    if (chosen == displayed) return false
    // Optimistic: show the new choice before React has seen the event.
    val eventCount = state.user(chosen.toDouble())
    displayed = chosen
    onChange?.invoke(chosen.toDouble(), eventCount.toDouble())
    return true
  }

  companion object {
    /** Any name other than `wheel` or `radio` is the menu. */
    fun resolvedVariant(variant: String): String =
      when (variant) {
        "wheel" -> "wheel"
        "radio" -> "radio"
        else -> "menu"
      }

    fun isRadio(variant: String): Boolean = variant == "radio"

    fun isWheel(variant: String): Boolean = variant == "wheel"
  }
}
