package com.margelo.nitro.picker

import android.content.Context
import android.view.View

/**
 * One variant's views. [PickerHostView] builds one per variant (and again when the tint or the
 * day/night scheme changes, so every colour starts from the theme's), and calls [update] after
 * every prop batch and every pick.
 */
internal interface PickerContent {
  val view: View

  /** Shows [model]: its options, the chosen one, label, enabled state and accessibility. */
  fun update(model: PickerModel)

  /** Closes anything this content has open (the menu's popup). */
  fun dismiss() {}

  companion object {
    /** [onPick] is called with the index the user chose. */
    fun create(context: Context, model: PickerModel, onPick: (Int) -> Unit): PickerContent =
      when {
        PickerModel.isRadio(model.variant) -> PickerRadioGroup(context, model.tintColor, onPick)
        PickerModel.isWheel(model.variant) -> PickerWheel(context, model.tintColor, onPick)
        else -> PickerMenuField(context, model.tintColor, onPick)
      }
  }
}
