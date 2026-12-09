package com.margelo.nitro.datepicker

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.text.TextUtils
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.DatePicker
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.TimePicker
import androidx.core.view.ViewCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.DynamicColors
import java.text.DateFormatSymbols
import java.text.NumberFormat
import java.util.Calendar
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

private const val DISABLED_ALPHA = 0.38f

/**
 * The DatePicker's Android views. One control at a time, chosen by variant and mode:
 * - `compact`: a Material outlined button showing the value, which opens [DatePickerPresentation];
 * - `inline`/`wheel` with `date` or `datetime`: the platform calendar (`android.widget.DatePicker`);
 * - `inline` with `time`: the platform clock (`android.widget.TimePicker`);
 * - `wheel` with `time`: one `NumberPicker` per field (hour, minute, and AM/PM on a 12-hour device).
 *
 * [sync] pushes the model into the control; the control's listeners report picks to the model. A
 * write the model makes is told from the user's by [pushing].
 */
internal class DatePickerUi(
  private val model: DatePickerModel,
  baseContext: Context,
  private val host: NitroViewControlHost,
) {
  /**
   * Material 3 Expressive over dynamic colour (Android 12+), as the Compose version used. The
   * inline widgets get it from this context; the dialogs take the activity's theme.
   */
  private val context: Context =
    DynamicColors.wrapContextIfAvailable(
      ContextThemeWrapper(baseContext, com.google.android.material.R.style.Theme_Material3Expressive_DayNight_NoActionBar),
    )

  /** A device setting, read once: a change reaches a mounted picker when it is next built. */
  private val twentyFourHour: Boolean = android.text.format.DateFormat.is24HourFormat(baseContext)

  val presentation = DatePickerPresentation(model, twentyFourHour)

  private var kind: Kind? = null
  private var compactField: MaterialButton? = null
  private var calendar: DatePicker? = null
  private var clock: TimePicker? = null
  private var wheels: TimeWheelRow? = null
  private var frame: ControlFrame? = null

  /** True while [sync] writes into a widget, whose listeners must not take it for a pick. */
  private var pushing = false

  /** The hour and minute last written into the wheels; a rest on that pair is not a pick. */
  private var wheelPushed: Pair<Int, Int>? = null

  private enum class Kind { COMPACT, CALENDAR, CLOCK, WHEEL }

  private fun wantedKind(): Kind =
    when {
      model.variant != "inline" && model.variant != "wheel" -> Kind.COMPACT
      model.mode != "time" -> Kind.CALENDAR
      model.variant == "wheel" -> Kind.WHEEL
      else -> Kind.CLOCK
    }

  /** Builds the control the variant and mode call for, and shows the model in it. */
  fun sync() {
    val wanted = wantedKind()
    if (wanted != kind) build(wanted)
    val enabled = model.enabled
    val value = DatePickerFieldText.format(model.mode, model.displayed)
    host.getChildAt(0)?.alpha = if (enabled) 1f else DISABLED_ALPHA
    compactField?.let { syncCompact(it, value) }
    calendar?.let { syncCalendar(it) }
    clock?.let { syncClock(it) }
    wheels?.let { syncWheels(it) }
    frame?.applySemantics(model.accessibilityLabel, value, enabled)
    presentation.sync()
  }

  // MARK: - Building

  private fun build(next: Kind) {
    kind = next
    compactField = null
    calendar = null
    clock = null
    wheels = null
    frame = null
    wheelPushed = null
    compactProbeMode = null
    compactTint = null
    val view: View =
      when (next) {
        Kind.COMPACT -> buildCompact().also { compactField = it }
        Kind.CALENDAR -> ControlFrame(context, buildCalendar().also { calendar = it }).also { frame = it }
        Kind.CLOCK -> ControlFrame(context, buildClock().also { clock = it }).also { frame = it }
        Kind.WHEEL -> ControlFrame(context, buildWheels().also { wheels = it }).also { frame = it }
      }
    host.setContent(view)
  }

  private fun buildCompact(): MaterialButton {
    val button = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
    button.maxLines = 1
    button.ellipsize = TextUtils.TruncateAt.END
    button.setOnClickListener {
      if (model.enabled) model.setPresented(true)
    }
    compactDefaults = CompactDefaults(button.textColors, button.rippleColor, button.minWidth)
    return button
  }

  private class CompactDefaults(val text: ColorStateList, val ripple: ColorStateList?, val minWidth: Int)

  private var compactDefaults: CompactDefaults? = null
  private var compactProbeMode: String? = null
  private var compactTint: Int? = null

  private fun buildCalendar(): DatePicker {
    val picker = DatePicker(context)
    picker.setOnDateChangedListener { _, year, month, day ->
      if (pushing) return@setOnDateChangedListener
      model.applyUserSelection(model.fromLocalDayKeepingTimeOfDay(year, month, day, model.displayed))
      // A pick the model refused must not stay on the calendar.
      syncCalendar(picker)
    }
    return picker
  }

  private fun buildClock(): TimePicker {
    val picker = TimePicker(context)
    picker.setIs24HourView(twentyFourHour)
    picker.setOnTimeChangedListener { _, hour, minute ->
      if (pushing) return@setOnTimeChangedListener
      model.applyUserSelection(model.fromTimeOfDay(hour, minute, model.displayed))
      syncClock(picker)
    }
    return picker
  }

  private fun buildWheels(): TimeWheelRow {
    val locale = context.resources.configuration.locales[0]
    val padded = NumberFormat.getInstance(locale).apply {
      minimumIntegerDigits = 2
      isGroupingUsed = false
    }
    val plain = NumberFormat.getInstance(locale).apply { isGroupingUsed = false }
    // 00..23 in 24-hour form; 12, 1, ... 11, unpadded, in 12-hour form.
    val hours =
      Array(if (twentyFourHour) 24 else 12) { index ->
        when {
          twentyFourHour -> padded.format(index.toLong())
          index == 0 -> plain.format(12L)
          else -> plain.format(index.toLong())
        }
      }
    val minutes = Array(60) { index -> padded.format(index.toLong()) }
    val amPm = DateFormatSymbols.getInstance(locale).amPmStrings
    val columns =
      buildList {
        add(wheel(hours, context.getString(com.google.android.material.R.string.material_hour_selection), wrap = true))
        add(wheel(minutes, context.getString(com.google.android.material.R.string.material_minute_selection), wrap = true))
        // Material has no description for this column, so it is named by its two values.
        if (!twentyFourHour) add(wheel(arrayOf(amPm[0], amPm[1]), "${amPm[0]}/${amPm[1]}", wrap = false))
      }
    return TimeWheelRow(context, columns) { onWheelsRest() }
  }

  private fun wheel(values: Array<String>, label: String, wrap: Boolean): NumberPicker =
    NumberPicker(context).apply {
      displayedValues = null
      minValue = 0
      maxValue = values.size - 1
      displayedValues = values
      wrapSelectorWheel = wrap
      contentDescription = label
      // Rolled only: no keyboard entry, as Material's scroll fields have none.
      descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
    }

  // MARK: - Syncing

  private fun syncCompact(button: MaterialButton, value: String) {
    val defaults = compactDefaults ?: return
    if (compactProbeMode != model.mode) {
      // As wide as the mode's widest text, so a new value never moves the field's width.
      compactProbeMode = model.mode
      val probe = DatePickerFieldText.probe(model.mode)
      val probeWidth = ceil(button.paint.measureText(probe)).toInt() + button.paddingLeft + button.paddingRight
      button.minWidth = max(defaults.minWidth, probeWidth)
      button.minimumWidth = button.minWidth
    }
    if (button.text?.toString() != value) button.text = value
    // A disabled Material button calls no click listener, so the dialog cannot open.
    button.isEnabled = model.enabled
    // The label replaces the button's text for TalkBack; the value is its state.
    button.contentDescription = model.accessibilityLabel
    ViewCompat.setStateDescription(button, value)
    val tint = model.tintColor
    if (tint != compactTint) {
      compactTint = tint
      if (tint == null) {
        button.setTextColor(defaults.text)
        button.rippleColor = defaults.ripple
      } else {
        val disabled = defaults.text.getColorForState(intArrayOf(-android.R.attr.state_enabled), defaults.text.defaultColor)
        button.setTextColor(
          ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
            intArrayOf(disabled, tint),
          ),
        )
        button.rippleColor = ColorStateList.valueOf(Color.argb(0x1f, Color.red(tint), Color.green(tint), Color.blue(tint)))
      }
    }
  }

  private fun syncCalendar(picker: DatePicker) {
    val shown = model.localFields(model.displayed)
    val years = model.dateYearRange()
    // Bounds by day: the calendar compares days. Absent bounds are the year range's ends.
    val minimum = model.minimum?.toLong() ?: localDay(years.first, Calendar.JANUARY, 1)
    val maximum = max(model.maximum?.toLong() ?: localDay(years.last, Calendar.DECEMBER, 31), minimum)
    pushing = true
    try {
      // Ordered so the minimum is never after the maximum in between.
      if (minimum > picker.maxDate) {
        if (picker.maxDate != maximum) picker.maxDate = maximum
        if (picker.minDate != minimum) picker.minDate = minimum
      } else {
        if (picker.minDate != minimum) picker.minDate = minimum
        if (picker.maxDate != maximum) picker.maxDate = maximum
      }
      val year = shown.get(Calendar.YEAR)
      val month = shown.get(Calendar.MONTH)
      val day = shown.get(Calendar.DAY_OF_MONTH)
      // Also turns the calendar to the value's month.
      if (picker.year != year || picker.month != month || picker.dayOfMonth != day) {
        picker.updateDate(year, month, day)
      }
      picker.isEnabled = model.enabled
    } finally {
      pushing = false
    }
  }

  private fun syncClock(picker: TimePicker) {
    val (hour, minute) = model.timeOfDayOf(model.displayed)
    pushing = true
    try {
      if (picker.hour != hour) picker.hour = hour
      if (picker.minute != minute) picker.minute = minute
      picker.isEnabled = model.enabled
    } finally {
      pushing = false
    }
  }

  private fun syncWheels(row: TimeWheelRow) {
    row.setWheelsEnabled(model.enabled)
    row.setTint(model.tintColor)
    seatWheels(row)
  }

  /**
   * Moves the wheels to the instant the control shows. Skipped while a wheel is touched or
   * turning: it would cancel the roll. The rest that ends it seats them.
   */
  private fun seatWheels(row: TimeWheelRow) {
    if (row.active) return
    val wanted = model.timeOfDayOf(model.displayed)
    wheelPushed = wanted
    row.seat(wanted.first, wanted.second, twentyFourHour)
  }

  /** One report per rest. A pair the model refuses is not reported, and the wheels go back. */
  private fun onWheelsRest() {
    val row = wheels ?: return
    val rolled = row.read(twentyFourHour)
    if (rolled != wheelPushed) {
      model.applyUserSelection(model.fromTimeOfDay(rolled.first, rolled.second, model.displayed))
    }
    seatWheels(row)
  }

  private fun localDay(year: Int, month: Int, day: Int): Long =
    Calendar.getInstance().apply {
      clear()
      set(year, month, day)
    }.timeInMillis
}

/**
 * Wraps an inline control. The label, value and disabled state go here, once: Android's
 * `DatePicker` and `TimePicker` take no description of their own. A disabled control's subtree is
 * hidden from accessibility behind this one disabled node, and its touches are blocked.
 */
@SuppressLint("ViewConstructor")
internal class ControlFrame(context: Context, private val control: View) : FrameLayout(context) {
  private var blocksInput = false

  init {
    addView(control, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
  }

  fun applySemantics(label: String?, value: String, enabled: Boolean) {
    blocksInput = !enabled
    isEnabled = enabled
    ViewCompat.setStateDescription(this, value)
    if (enabled) {
      contentDescription = label
      importantForAccessibility =
        if (label != null) View.IMPORTANT_FOR_ACCESSIBILITY_YES else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
      control.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
    } else {
      contentDescription = label ?: value
      importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
      control.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
  }

  override fun onInterceptTouchEvent(event: MotionEvent): Boolean = blocksInput || super.onInterceptTouchEvent(event)

  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(event: MotionEvent): Boolean = blocksInput || super.onTouchEvent(event)
}

/**
 * The `wheel` variant of `mode="time"`: one `NumberPicker` per field. Each wheel is at most 100 dp
 * wide, they share the row's width, 16 dp apart, centred, and the row is 120 dp tall: three rows,
 * the middle one selected. A value is read when every wheel has come to rest.
 *
 * `NumberPicker` asks its ancestors not to intercept a touch that starts on it, so a scroll
 * container around the control does not steal the roll.
 */
@SuppressLint("ViewConstructor")
internal class TimeWheelRow(
  context: Context,
  private val columns: List<NumberPicker>,
  private val onRest: () -> Unit,
) : LinearLayout(context) {
  private val scrolling = BooleanArray(columns.size)
  private var touching = false
  private var restPending = false
  private val defaultTextColors: List<Int>

  init {
    orientation = HORIZONTAL
    gravity = Gravity.CENTER
    columns.forEachIndexed { index, wheel ->
      addView(wheel, LayoutParams(0, 0))
      wheel.setOnScrollListener { _, state ->
        scrolling[index] = state != NumberPicker.OnScrollListener.SCROLL_STATE_IDLE
        scheduleRest()
      }
      // A tap on a neighbouring row, or an accessibility action, changes the value without a scroll.
      wheel.setOnValueChangedListener { _, _, _ -> scheduleRest() }
    }
    defaultTextColors =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) columns.map { it.textColor } else emptyList()
  }

  /** A finger on a wheel, or any wheel still turning. */
  val active: Boolean
    get() = touching || scrolling.any { it }

  override fun dispatchTouchEvent(event: MotionEvent): Boolean {
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> touching = true
      MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
        touching = false
        scheduleRest()
      }
    }
    return super.dispatchTouchEvent(event)
  }

  /** Reports once the wheels are at rest, after the events of this frame. */
  private fun scheduleRest() {
    if (active || restPending) return
    restPending = true
    post {
      restPending = false
      if (!active) onRest()
    }
  }

  fun seat(hour: Int, minute: Int, twentyFourHour: Boolean) {
    val wantedHour = if (twentyFourHour) hour else hour % 12
    if (columns[0].value != wantedHour) columns[0].value = wantedHour
    if (columns[1].value != minute) columns[1].value = minute
    columns.getOrNull(2)?.let { period ->
      val wantedPeriod = if (hour >= 12) 1 else 0
      if (period.value != wantedPeriod) period.value = wantedPeriod
    }
  }

  /**
   * In 12-hour form the hour column's index is the hour modulo 12 and the AM/PM column carries
   * the other half; 0 is midnight and 12 is noon.
   */
  fun read(twentyFourHour: Boolean): Pair<Int, Int> {
    val hour =
      if (twentyFourHour) {
        columns[0].value
      } else {
        val half = columns.getOrNull(2)?.value ?: 0
        (columns[0].value % 12) + if (half == 1) 12 else 0
      }
    return Pair(hour, columns[1].value)
  }

  fun setWheelsEnabled(enabled: Boolean) {
    if (!enabled) {
      // The prop can turn off while a finger is down; the wheel must not stay "touched".
      touching = false
    }
    for (wheel in columns) wheel.isEnabled = enabled
  }

  /** The tint colours the wheels' numbers (Android 10+, where `NumberPicker` takes a colour). */
  fun setTint(tint: Int?) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
    columns.forEachIndexed { index, wheel ->
      val color = tint ?: defaultTextColors[index]
      if (wheel.textColor != color) wheel.textColor = color
    }
  }

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    val density = resources.displayMetrics.density
    val gap = (GAP_DP * density).toInt()
    val maxWheel = (MAX_WHEEL_DP * density).toInt()
    val height = (HEIGHT_DP * density).toInt()
    val count = columns.size
    val available =
      if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) {
        Int.MAX_VALUE
      } else {
        MeasureSpec.getSize(widthMeasureSpec)
      }
    val wheelWidth = min(maxWheel.toLong(), (available.toLong() - gap * (count - 1)) / count).coerceAtLeast(0).toInt()
    columns.forEachIndexed { index, wheel ->
      // Written directly: `setLayoutParams` would request another layout from inside this one.
      val params = wheel.layoutParams as LayoutParams
      params.width = wheelWidth
      params.height = height
      params.marginStart = if (index == 0) 0 else gap
    }
    super.onMeasure(widthMeasureSpec, heightMeasureSpec)
  }

  private companion object {
    const val MAX_WHEEL_DP = 100
    const val HEIGHT_DP = 120
    const val GAP_DP = 16
  }
}
