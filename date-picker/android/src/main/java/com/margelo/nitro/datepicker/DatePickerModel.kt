package com.margelo.nitro.datepicker

import android.graphics.Typeface
import android.text.TextPaint
import com.margelo.nitro.datepicker.core.NitroUiControlledValue
import com.margelo.nitro.datepicker.core.NitroUiModel
import java.text.DateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * The DatePicker's state. Plain fields: [DatePickerUi.sync] pushes them into the views;
 * `afterUpdate()` calls it once per prop batch, and [onDisplayedChange] after a pick.
 * Everything runs on the main thread.
 */
internal class DatePickerModel : NitroUiModel() {
  /** The selected instant in ms since the epoch: [state]'s `displayed`, clamped. */
  var displayed = 0.0

  var enabled = true

  /** ARGB `processColor` int, or `null` for the theme's own colours. */
  var tintColor: Int? = null

  var accessibilityLabel: String? = null

  /** Whether the `compact` field's dialog is open. Written only through [setPresented]. */
  var presented = false
    private set

  /**
   * Event-count handshake over the selected instant. Stores what React sent raw: it cannot be
   * clamped in the setter, because the bounds may arrive later in the same batch.
   */
  val state = NitroUiControlledValue<Double>(0.0)

  /** Uncontrolled seed, in ms. Applied once, in `afterUpdate()`. */
  var defaultValueMillis: Double = 0.0

  var didApplyDefault = false

  /** `'date'`, `'time'` or `'datetime'`. It can change on a live mount. */
  var mode = "date"

  /** `'compact'`, `'inline'` or `'wheel'`. JS remounts the view when it changes. */
  var variant = "compact"

  /** Lowest selectable instant, or `null` for no lower bound. */
  var minimum: Double? = null

  /** Highest selectable instant, or `null` for no upper bound. */
  var maximum: Double? = null

  var onChange: ((Double, Double) -> Unit)? = null

  /** Opens (`true`) or closes (`false`) the compact field's dialogs. Set by the view. */
  var presentationHandler: ((Boolean) -> Unit)? = null

  /** Called after a user pick moved [displayed], so the views can show it. Set by the view. */
  var onDisplayedChange: (() -> Unit)? = null

  override fun reset() {
    presented = false
    displayed = 0.0
    enabled = true
    tintColor = null
    accessibilityLabel = null
    mode = "date"
    variant = "compact"
    minimum = null
    maximum = null
    defaultValueMillis = 0.0
    didApplyDefault = false
    onChange = null
    state.displayed = 0.0
    state.js = null
    state.unreported = null
    state.nativeEvents = 0
    state.jsEvents = 0
  }

  // MARK: - Bounds

  /**
   * [millis] inside `[minimum, maximum]`. Called from `afterUpdate()`, never a prop setter:
   * value and bounds arrive in one batch in no particular order. With inverted bounds the
   * minimum wins. The JS wrapper clamps the same way.
   */
  fun clamp(millis: Double): Double {
    if (!millis.isFinite()) {
      return 0.0
    }
    var value = millis
    maximum?.let { if (value > it) value = it }
    minimum?.let { if (value < it) value = it }
    return value
  }

  // MARK: - Presentation

  /** The one writer of the dialog's open flag. */
  fun setPresented(next: Boolean) {
    if (next == presented) {
      return
    }
    presented = next
    presentationHandler?.invoke(next)
  }

  // MARK: - Interaction

  /**
   * The user picked [millis]. Optimistic: [displayed] moves before React has seen the event.
   * A pick that does not move the displayed instant reports nothing.
   */
  fun applyUserSelection(millis: Double) {
    if (!enabled) {
      return
    }
    val next = clamp(millis)
    if (next == displayed) {
      return
    }
    val eventCount = state.user(next)
    displayed = next
    onDisplayedChange?.invoke()
    onChange?.invoke(next, eventCount.toDouble())
  }

  // MARK: - Calendar arithmetic

  /**
   * UTC midnight of the local day [millis] falls on. Material's date picker stores a day as UTC
   * midnight; handed a local instant it would read the day in UTC.
   */
  fun toUtcMidnightOfLocalDay(millis: Double): Long {
    val local = localFields(millis)
    return utcCalendar().apply {
      clear()
      set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
  }

  /**
   * The day `utcMidnightMillis` names, at the wall-clock time [millis] already had.
   * [Calendar.set] keeps the wall-clock fields, so the time shown survives a DST boundary.
   */
  fun fromUtcMidnightKeepingTimeOfDay(utcMidnightMillis: Long, millis: Double): Double {
    val utc = utcCalendar().apply { timeInMillis = utcMidnightMillis }
    return fromLocalDayKeepingTimeOfDay(
      utc.get(Calendar.YEAR),
      utc.get(Calendar.MONTH),
      utc.get(Calendar.DAY_OF_MONTH),
      millis,
    )
  }

  /** The local day `year`/`month` (0-based)/`day`, at the wall-clock time [millis] already had. */
  fun fromLocalDayKeepingTimeOfDay(year: Int, month: Int, day: Int, millis: Double): Double {
    val local = localFields(millis).apply { set(year, month, day) }
    return local.timeInMillis.toDouble()
  }

  /** UTC midnight of the first day of the local month [millis] falls in. */
  fun toUtcMonthStartOfLocalDay(millis: Double): Long {
    val local = localFields(millis)
    return utcCalendar().apply {
      clear()
      set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), 1)
    }.timeInMillis
  }

  /** The instant of the *displayed* day at `hour:minute`, for a time pick. */
  fun fromTimeOfDay(hour: Int, minute: Int, millis: Double): Double =
    localFields(millis).apply {
      set(Calendar.HOUR_OF_DAY, hour)
      set(Calendar.MINUTE, minute)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis.toDouble()

  /** Local wall-clock fields of [millis]. */
  fun localFields(millis: Double): Calendar =
    Calendar.getInstance().apply { timeInMillis = millis.toLong() }

  /** The hour-of-day and minute [millis] stands for. */
  fun timeOfDayOf(millis: Double): Pair<Int, Int> {
    val fields = localFields(millis)
    return Pair(fields.get(Calendar.HOUR_OF_DAY), fields.get(Calendar.MINUTE))
  }

  /**
   * The calendar can only be navigated inside a year range. 1900-2100 applies where a bound is
   * absent, widened to include the displayed year, because a calendar cannot show a selection
   * outside its range.
   */
  fun dateYearRange(): IntRange {
    val shownYear = localFields(displayed).get(Calendar.YEAR)
    val start = minOf(minimum?.let { localFields(it).get(Calendar.YEAR) } ?: DEFAULT_YEAR_START, shownYear)
    val end = maxOf(maximum?.let { localFields(it).get(Calendar.YEAR) } ?: DEFAULT_YEAR_END, shownYear)
    return start..end
  }

  companion object {
    const val DEFAULT_YEAR_START = 1900
    const val DEFAULT_YEAR_END = 2100

    fun utcCalendar(): Calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
  }
}

/**
 * The `compact` field's text, and the widest text its mode can produce. The field is as wide as
 * the widest text, so a new value never moves its width. Candidates are ranked by measured
 * width, not string comparison. Process-wide, keyed by (mode, locale).
 */
internal object DatePickerFieldText {
  private val cache = HashMap<String, Pair<DateFormat, String>>()

  fun format(
    mode: String,
    millis: Double,
  ): String = entry(mode).first.format(millis.toLong())

  /** The widest text this mode can produce, in the same format as [format]. */
  fun probe(mode: String): String = entry(mode).second

  @Synchronized
  private fun entry(mode: String): Pair<DateFormat, String> {
    val locale = Locale.getDefault()
    val key = "$mode|${locale.toLanguageTag()}"
    cache[key]?.let { return it }
    val formatter = formatter(mode, locale)
    val widest =
      PROBES.map { probe ->
        val calendar =
          Calendar.getInstance(locale).apply {
            clear()
            set(probe[0], probe[1] - 1, probe[2], probe[3], probe[4])
          }
        formatter.format(calendar.time)
      }.maxBy { text -> WIDEST_MEASURE.measureText(text) }
    // Bounded, so rendering under many locales cannot grow it for the life of the process.
    if (cache.size >= MAX_ENTRIES) {
      cache.clear()
    }
    val built = formatter to widest
    cache[key] = built
    return built
  }

  private fun formatter(
    mode: String,
    locale: Locale,
  ): DateFormat =
    when (mode) {
      "time" -> DateFormat.getTimeInstance(DateFormat.SHORT, locale)
      "datetime" -> DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
      else -> DateFormat.getDateInstance(DateFormat.MEDIUM, locale)
    }

  private const val MAX_ENTRIES = 32

  /**
   * Ranks the candidates in the field's own text style (a Material button's label). Only the
   * order is used; the field measures the winning string at the user's font scale.
   */
  private val WIDEST_MEASURE =
    TextPaint().apply {
      textSize = 40f
      letterSpacing = 0.05f
      typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

  /**
   * Candidates for the widest formatting: every month, a one- and a two-digit day, and hours
   * on both sides of noon. Each is `year, month (1-based), day, hour, minute`.
   */
  private val PROBES: Array<IntArray> =
    Array(12 * 2 * 5) { index ->
      val month = index / 10 + 1
      val day = if (index % 10 < 5) 8 else 28
      val hour = intArrayOf(0, 8, 12, 20, 23)[index % 5]
      intArrayOf(2288, month, day, hour, 8)
    }
}
