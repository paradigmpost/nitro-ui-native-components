package com.margelo.nitro.picker

import android.content.Context
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.BaseAdapter
import android.widget.Filter
import android.widget.Filterable
import android.widget.RadioButton
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.widget.TextViewCompat
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputLayout

/**
 * The `menu` variant: Material's exposed dropdown menu, a read-only outlined
 * [TextInputLayout] around a [MaterialAutoCompleteTextView] whose popup lists the options,
 * with a check on the chosen one. The field shows the chosen option and `label` floats above
 * it. A tint colours the focused outline, the label and the focused dropdown arrow.
 */
internal class PickerMenuField(
  context: Context,
  tint: Int?,
  private val onPick: (Int) -> Unit,
) : PickerContent {
  private val layout = TextInputLayout(context, null, com.google.android.material.R.attr.textInputOutlinedExposedDropdownMenuStyle)

  // Built in the layout's context, which carries the dropdown style's theme overlay.
  private val field = MaterialAutoCompleteTextView(layout.context)

  private val adapter = OptionsAdapter(layout.context)

  override val view: View
    get() = layout

  init {
    field.setSingleLine(true)
    field.ellipsize = TextUtils.TruncateAt.END
    // Read-only: a tap opens the popup and no keyboard comes up.
    field.inputType = InputType.TYPE_NULL
    field.setAdapter(adapter)
    field.setOnItemClickListener { _, _, position, _ -> onPick(position) }
    layout.addView(field, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    // Material 3's text field minimum, which the Compose `OutlinedTextField` had too; a longer
    // title widens the field.
    field.minWidth = context.dp(MIN_WIDTH_DP)
    if (tint != null) applyTint(context, tint)
  }

  private fun applyTint(context: Context, tint: Int) {
    val onSurface = themeColor(context, com.google.android.material.R.attr.colorOnSurface, 0xFF1D1B20.toInt())
    val onSurfaceVariant = themeColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF49454F.toInt())
    // The focused outline.
    layout.boxStrokeColor = tint
    // The label, focused and not; a disabled label keeps the theme's colour.
    layout.hintTextColor = android.content.res.ColorStateList.valueOf(tint)
    val disabledLabel =
      layout.defaultHintTextColor?.getColorForState(intArrayOf(-android.R.attr.state_enabled), disabledColor(onSurface))
        ?: disabledColor(onSurface)
    layout.defaultHintTextColor = enabledColors(tint, disabledLabel)
    // The arrow, while the field is focused.
    layout.setEndIconTintList(focusedColors(tint, onSurfaceVariant, disabledColor(onSurface)))
  }

  override fun update(model: PickerModel) {
    adapter.update(model.options, model.displayed, model.enabled)
    val title = model.title
    // `false`: setting the text must not filter the popup's list.
    if (field.text.toString() != title) field.setText(title, false)
    if (layout.hint?.toString() != model.label) layout.hint = model.label
    layout.isEnabled = model.enabled
    field.isEnabled = model.enabled
    if (!model.enabled) field.dismissDropDown()
    // The name: `accessibilityLabel`, else `label`; without either, the title is read as the
    // field's text. The title is the state either way.
    field.contentDescription = model.spokenLabel
    ViewCompat.setStateDescription(field, title)
  }

  override fun dismiss() {
    field.dismissDropDown()
  }

  /**
   * The popup's rows. It never filters: the field is read-only, and its text is always one of
   * the options. A row is pickable only while the picker is enabled.
   */
  private class OptionsAdapter(private val context: Context) : BaseAdapter(), Filterable {
    private var options: Array<String> = emptyArray()
    private var selected = 0
    private var enabled = true
    private val rowPaddingPx = context.dp(ROW_PADDING_DP)
    private val rowMinHeightPx = context.dp(ROW_MIN_HEIGHT_DP)
    private val checkSizePx = context.dp(CHECK_SIZE_DP)
    private val checkGapPx = context.dp(CHECK_GAP_DP)
    private val textAppearance = themeTextAppearance(context, com.google.android.material.R.attr.textAppearanceBodyLarge)
    private val textColor = themeColor(context, com.google.android.material.R.attr.colorOnSurface, 0xFF1D1B20.toInt())
    private val selectedTextColor = themeColor(context, com.google.android.material.R.attr.colorOnSecondaryContainer, textColor)
    private val selectedBackground = themeColor(context, com.google.android.material.R.attr.colorSecondaryContainer, 0)

    fun update(options: Array<String>, selected: Int, enabled: Boolean) {
      if (options.contentEquals(this.options) && selected == this.selected && enabled == this.enabled) return
      this.options = options
      this.selected = selected
      this.enabled = enabled
      notifyDataSetChanged()
    }

    override fun getCount(): Int = options.size

    override fun getItem(position: Int): String = options[position]

    override fun getItemId(position: Int): Long = position.toLong()

    override fun areAllItemsEnabled(): Boolean = enabled

    override fun isEnabled(position: Int): Boolean = enabled

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
      val row = (convertView as? TextView) ?: newRow()
      val isSelected = position == selected
      row.text = options[position]
      row.setTextColor(if (isSelected) selectedTextColor else textColor)
      row.setBackgroundColor(if (isSelected) selectedBackground else 0)
      val check = if (isSelected) PickerCheckDrawable(checkSizePx, selectedTextColor) else null
      check?.setBounds(0, 0, checkSizePx, checkSizePx)
      row.setCompoundDrawablesRelative(check, null, null, null)
      row.isEnabled = enabled
      // A row reads as a radio button, checked when it is the chosen option.
      row.tag = isSelected
      return row
    }

    private fun newRow(): TextView =
      TextView(context).apply {
        if (textAppearance != 0) TextViewCompat.setTextAppearance(this, textAppearance)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        minHeight = rowMinHeightPx
        setPaddingRelative(rowPaddingPx, 0, rowPaddingPx, 0)
        compoundDrawablePadding = checkGapPx
        setSingleLine(true)
        ellipsize = TextUtils.TruncateAt.END
        accessibilityDelegate =
          object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
              super.onInitializeAccessibilityNodeInfo(host, info)
              info.className = RadioButton::class.java.name
              info.isCheckable = true
              // The boolean form: the tri-state one is API 36.
              @Suppress("DEPRECATION")
              info.isChecked = host.tag == true
            }
          }
      }

    override fun getFilter(): Filter = everything

    private val everything =
      object : Filter() {
        override fun performFiltering(constraint: CharSequence?): FilterResults =
          FilterResults().apply {
            values = options
            count = options.size
          }

        override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
          notifyDataSetChanged()
        }
      }
  }

  private companion object {
    const val MIN_WIDTH_DP = 280f
    const val ROW_PADDING_DP = 12f
    const val ROW_MIN_HEIGHT_DP = 48f
    const val CHECK_SIZE_DP = 24f
    const val CHECK_GAP_DP = 12f
  }
}
