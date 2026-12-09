package com.margelo.nitro.picker

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import androidx.core.widget.TextViewCompat
import com.google.android.material.radiobutton.MaterialRadioButton

/**
 * The `radio` variant: Material's radio-group pattern, one row per option. The whole row is the
 * one target (a radio button and its label, with the row's ripple), and reads as a radio button
 * in a list of N. `label` is not drawn: it names the group for accessibility. A tint colours the
 * checked button.
 */
internal class PickerRadioGroup(
  private val context: Context,
  tint: Int?,
  private val onPick: (Int) -> Unit,
) : PickerContent {
  private val group = Group(context)

  override val view: View
    get() = group

  private val rows = ArrayList<Row>()
  private var shownOptions: Array<String>? = null

  private val rowMinHeightPx = context.dp(ROW_MIN_HEIGHT_DP)
  private val rowPaddingPx = context.dp(ROW_PADDING_DP)
  private val labelGapPx = context.dp(LABEL_GAP_DP)
  private val textAppearance = themeTextAppearance(context, com.google.android.material.R.attr.textAppearanceBodyLarge)
  private val textColor = themeColor(context, com.google.android.material.R.attr.colorOnSurface, 0xFF1D1B20.toInt())
  private val buttonColors =
    tint?.let {
      val onSurfaceVariant = themeColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF49454F.toInt())
      radioColors(it, onSurfaceVariant, disabledColor(textColor))
    }
  private val rowBackground: Int = run {
    val value = android.util.TypedValue()
    if (context.theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)) value.resourceId else 0
  }

  init {
    group.orientation = LinearLayout.VERTICAL
  }

  override fun update(model: PickerModel) {
    val options = model.options
    if (shownOptions?.contentEquals(options) != true) {
      shownOptions = options
      while (rows.size > options.size) group.removeView(rows.removeAt(rows.size - 1).view)
      while (rows.size < options.size) {
        val row = Row(rows.size)
        rows.add(row)
        group.addView(row.view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
      }
      options.forEachIndexed { index, text -> rows[index].label.text = text }
    }
    rows.forEachIndexed { index, row -> row.show(index == model.displayed, model.enabled) }
    group.contentDescription = model.spokenLabel
    group.optionCount = options.size
  }

  private inner class Row(private val index: Int) {
    val view = LinearLayout(context)
    val button = MaterialRadioButton(context)
    val label = TextView(context)
    private var checked = false

    init {
      view.orientation = LinearLayout.HORIZONTAL
      view.gravity = Gravity.CENTER_VERTICAL
      view.minimumHeight = rowMinHeightPx
      view.setPaddingRelative(rowPaddingPx, 0, rowPaddingPx, 0)
      if (rowBackground != 0) view.setBackgroundResource(rowBackground)
      view.isClickable = true
      view.isFocusable = true
      view.setOnClickListener { onPick(index) }
      view.accessibilityDelegate =
        object : View.AccessibilityDelegate() {
          override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = RadioButton::class.java.name
            info.isCheckable = true
            // The boolean form: the tri-state one is API 36.
            @Suppress("DEPRECATION")
            info.isChecked = checked
            info.text = label.text
            info.collectionItemInfo = AccessibilityNodeInfo.CollectionItemInfo(index, 1, 0, 1, false, checked)
          }
        }

      // The row is the target: the button only draws the state.
      button.isClickable = false
      button.isFocusable = false
      button.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
      button.minWidth = 0
      button.minHeight = 0
      button.minimumWidth = 0
      button.minimumHeight = 0
      button.setPadding(0, 0, 0, 0)
      buttonColors?.let { button.buttonTintList = it }
      view.addView(button, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

      if (textAppearance != 0) TextViewCompat.setTextAppearance(label, textAppearance)
      label.setTextColor(textColor)
      // One line with an ellipsis, so a narrow box truncates the label.
      label.setSingleLine(true)
      label.ellipsize = TextUtils.TruncateAt.END
      label.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
      val labelParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
      labelParams.marginStart = labelGapPx
      view.addView(label, labelParams)
    }

    fun show(checked: Boolean, enabled: Boolean) {
      this.checked = checked
      button.isChecked = checked
      button.isEnabled = enabled
      view.isEnabled = enabled
    }
  }

  /**
   * The rows' column. Measured unbounded it is as wide as its widest row; given a width, each
   * row fills it, so the whole row is pressable.
   */
  private class Group(context: Context) : LinearLayout(context) {
    var optionCount = 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
      if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.EXACTLY) {
        // A weighted label has no width of its own; ask each row for its natural width.
        var widest = 0
        for (i in 0 until childCount) {
          widest = maxOf(widest, naturalWidth(getChildAt(i) as ViewGroup))
        }
        widest += paddingLeft + paddingRight
        val limited =
          if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.AT_MOST) minOf(widest, MeasureSpec.getSize(widthMeasureSpec)) else widest
        super.onMeasure(MeasureSpec.makeMeasureSpec(limited, MeasureSpec.EXACTLY), heightMeasureSpec)
        return
      }
      super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun naturalWidth(row: ViewGroup): Int {
      val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
      var width = row.paddingLeft + row.paddingRight
      for (i in 0 until row.childCount) {
        val child = row.getChildAt(i)
        child.measure(unspecified, unspecified)
        val params = child.layoutParams as MarginLayoutParams
        width += child.measuredWidth + params.marginStart + params.marginEnd
      }
      return width
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
      super.onInitializeAccessibilityNodeInfo(info)
      // What gives TalkBack its "1 of N".
      info.collectionInfo =
        AccessibilityNodeInfo.CollectionInfo(optionCount, 1, false, AccessibilityNodeInfo.CollectionInfo.SELECTION_MODE_SINGLE)
    }
  }

  private companion object {
    /** Material's minimum touch target. */
    const val ROW_MIN_HEIGHT_DP = 48f

    /** How far a row's content sits from each edge of the group. */
    const val ROW_PADDING_DP = 16f

    /** The gap between a row's button and its label. */
    const val LABEL_GAP_DP = 16f
  }
}
