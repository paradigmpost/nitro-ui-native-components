package com.margelo.nitro.picker

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.NumberPicker
import kotlin.math.abs

/**
 * The `wheel` variant: Android's [NumberPicker] over the options' labels. It names a new row
 * every time it crosses one, so a pick is reported once, when the wheel comes to rest. While a
 * finger is on it or it is still turning, the props don't move it; the row it rests on is
 * reported, and a refused pick puts it back on the model's row.
 */
internal class PickerWheel(
  context: Context,
  tint: Int?,
  private val onPick: (Int) -> Unit,
) : PickerContent {
  private val wheel = Wheel(context)

  override val view: View
    get() = wheel

  private var shownOptions: Array<String>? = null

  /** Whether a finger is on the wheel or it is still turning. */
  private var active = false

  /** Whether the wheel moved while [active], so its resting row is a pick to report. */
  private var movedWhileActive = false

  init {
    // A pick only: no keyboard to type an option into the wheel's text field.
    wheel.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
    wheel.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    if (tint != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      // `NumberPicker` paints every row with one colour, so the tint is on all of them.
      wheel.textColor = tint
    }
    wheel.setOnScrollListener { _, state ->
      val wasActive = active
      active = state != NumberPicker.OnScrollListener.SCROLL_STATE_IDLE
      if (wasActive && !active && movedWhileActive) {
        movedWhileActive = false
        onPick(wheel.value)
      }
    }
    wheel.setOnValueChangedListener { _, _, value ->
      if (active) {
        movedWhileActive = true
      } else {
        // A step with no scroll, such as an accessibility action: it is at rest already.
        onPick(value)
      }
    }
  }

  override fun update(model: PickerModel) {
    val options = model.options
    if (shownOptions?.contentEquals(options) != true) {
      shownOptions = options
      // `displayedValues` must cover the range while it changes: clear it first.
      wheel.displayedValues = null
      wheel.minValue = 0
      if (options.isEmpty()) {
        // An empty list draws no wheel, in the wheel's own height.
        wheel.maxValue = 0
        wheel.displayedValues = arrayOf("")
        wheel.visibility = View.INVISIBLE
      } else {
        wheel.maxValue = options.size - 1
        wheel.displayedValues = options
        wheel.visibility = View.VISIBLE
      }
    }
    // The model's row, unless the user is turning the wheel: setting it would stop the scroll.
    if (!active && wheel.value != model.displayed) wheel.value = model.displayed
    wheel.isEnabled = model.enabled
    // The wheel draws no label, so `label` names it for accessibility.
    wheel.contentDescription = model.spokenLabel
  }

  /**
   * A `NumberPicker` keeps the vertical drags that start on it from the scroll views around it.
   * A drag that leaves sideways first hands the gesture back to them.
   */
  @SuppressLint("ClickableViewAccessibility")
  private class Wheel(context: Context) : NumberPicker(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var handedSideways = false

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          downX = event.x
          downY = event.y
          handedSideways = false
        }
        MotionEvent.ACTION_MOVE ->
          if (!handedSideways) {
            val sideways = abs(event.x - downX)
            val along = abs(event.y - downY)
            if (maxOf(sideways, along) >= slop && sideways > along) {
              handedSideways = true
              parent?.requestDisallowInterceptTouchEvent(false)
            }
          }
      }
      return super.dispatchTouchEvent(event)
    }
  }
}
