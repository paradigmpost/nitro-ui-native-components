package com.margelo.nitro.datepicker

import android.content.Context
import android.content.res.ColorStateList
import android.os.Parcel
import android.os.Parcelable
import android.view.View
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.CompositeDateValidator
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.DayViewDecorator
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.margelo.nitro.renderer.AndroidHost
import java.util.Calendar
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/**
 * The dialogs behind the `compact` field: Material's `MaterialDatePicker`, then (for `datetime`)
 * `MaterialTimePicker`, one at a time. A dialog's selection is provisional until OK. Opened and
 * closed only through [DatePickerModel.setPresented].
 */
internal class DatePickerPresentation(
  private val model: DatePickerModel,
  private val twentyFourHour: Boolean,
) {
  private val tag = "$TAG_PREFIX${serial.incrementAndGet()}"

  private var datePicker: MaterialDatePicker<Long>? = null
  private var timePicker: MaterialTimePicker? = null

  /** What the open date dialog was built with: the selected day and the bounds' days. */
  private var dateDialogKey: List<Long?>? = null

  /** Opens the first dialog of the mode. `model.presented` is already `true`. */
  fun present() {
    if (model.mode == "time") showTime() else showDate()
  }

  /** Closes whatever is open. `model.presented` is already `false`. */
  fun dismiss() {
    val date = datePicker
    val time = timePicker
    // Cleared first, so their dismiss listeners see they are no longer current.
    datePicker = null
    timePicker = null
    dateDialogKey = null
    date?.dismissAllowingStateLoss()
    time?.dismissAllowingStateLoss()
    liveTags.remove(tag)
  }

  /**
   * After a prop batch, while open: a value React sends moves the dialog. Material's date dialog
   * cannot change its selection or bounds once built, so it is rebuilt; the clock is moved.
   */
  fun sync() {
    if (!model.presented) return
    val date = datePicker
    val time = timePicker
    if (date != null) {
      if (model.mode == "time") {
        model.setPresented(false)
        return
      }
      if (dateDialogKey != dateKey()) {
        datePicker = null
        date.dismissAllowingStateLoss()
        showDate()
      }
    } else if (time != null) {
      if (model.mode == "date") {
        model.setPresented(false)
        return
      }
      val (hour, minute) = model.timeOfDayOf(model.displayed)
      if (time.hour != hour) time.hour = hour
      if (time.minute != minute) time.minute = minute
    }
  }

  private fun dateKey(): List<Long?> =
    listOf(
      model.toUtcMidnightOfLocalDay(model.displayed),
      model.minimum?.let { model.toUtcMidnightOfLocalDay(it) },
      model.maximum?.let { model.toUtcMidnightOfLocalDay(it) },
    )

  /** The activity's fragment manager, or `null` (and the presentation closed) if it can't show one. */
  private fun fragmentActivity(): FragmentActivity? {
    val activity =
      try {
        AndroidHost.activity
      } catch (_: IllegalStateException) {
        null
      }
    if (activity == null || activity.supportFragmentManager.isStateSaved) {
      model.setPresented(false)
      return null
    }
    removeStaleDialogs(activity)
    liveTags.add(tag)
    return activity
  }

  private fun showDate() {
    val activity = fragmentActivity() ?: return
    val selection = model.toUtcMidnightOfLocalDay(model.displayed)
    val minimumDay = model.minimum?.let { model.toUtcMidnightOfLocalDay(it) }
    val maximumDay = model.maximum?.let { model.toUtcMidnightOfLocalDay(it) }
    val years = model.dateYearRange()
    val validators = buildList<CalendarConstraints.DateValidator> {
      minimumDay?.let { add(DateValidatorPointForward.from(it)) }
      maximumDay?.let { add(DateValidatorPointBackward.before(it)) }
    }
    val constraints =
      CalendarConstraints.Builder()
        .setStart(utcMonthStart(years.first, Calendar.JANUARY))
        .setEnd(utcMonthStart(years.last, Calendar.DECEMBER))
        // Named: left out, the dialog opens on today's month.
        .setOpenAt(model.toUtcMonthStartOfLocalDay(model.displayed))
        .apply { if (validators.isNotEmpty()) setValidator(CompositeDateValidator.allOf(validators)) }
        .build()
    val builder =
      MaterialDatePicker.Builder.datePicker()
        .setSelection(selection)
        .setCalendarConstraints(constraints)
        .setInputMode(MaterialDatePicker.INPUT_MODE_CALENDAR)
        .setPositiveButtonText(android.R.string.ok)
        .setNegativeButtonText(android.R.string.cancel)
    model.tintColor?.let { builder.setDayViewDecorator(SelectedDayTint(it)) }
    val picker = builder.build()
    picker.addOnPositiveButtonClickListener { picked ->
      if (datePicker !== picker) return@addOnPositiveButtonClickListener
      // No longer current before the pick, whose sync would otherwise rebuild this dialog.
      datePicker = null
      dateDialogKey = null
      model.applyUserSelection(
        if (picked == null) model.displayed else model.fromUtcMidnightKeepingTimeOfDay(picked, model.displayed),
      )
      if (model.mode == "datetime" && model.presented) {
        // The date is committed first, so dismissing the time dialog keeps it.
        showTime()
      } else {
        model.setPresented(false)
      }
    }
    picker.addOnDismissListener {
      if (datePicker === picker) {
        datePicker = null
        model.setPresented(false)
      }
    }
    // No mode toggle: it would switch the calendar to a text-entry form.
    decorateWhenShown(picker, listOf(com.google.android.material.R.id.mtrl_picker_header_toggle)) { root ->
      listOf(com.google.android.material.R.id.confirm_button, com.google.android.material.R.id.cancel_button)
        .mapNotNull { root.findViewById<TextView>(it) }
    }
    datePicker = picker
    dateDialogKey = listOf(selection, minimumDay, maximumDay)
    picker.show(activity.supportFragmentManager, tag)
  }

  private fun showTime() {
    val activity = fragmentActivity() ?: return
    val (hour, minute) = model.timeOfDayOf(model.displayed)
    val picker =
      MaterialTimePicker.Builder()
        .setTimeFormat(if (twentyFourHour) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
        .setInputMode(MaterialTimePicker.INPUT_MODE_CLOCK)
        .setHour(hour)
        .setMinute(minute)
        .setPositiveButtonText(android.R.string.ok)
        .setNegativeButtonText(android.R.string.cancel)
        .build()
    picker.addOnPositiveButtonClickListener {
      if (timePicker !== picker) return@addOnPositiveButtonClickListener
      timePicker = null
      model.applyUserSelection(model.fromTimeOfDay(picker.hour, picker.minute, model.displayed))
      model.setPresented(false)
    }
    picker.addOnDismissListener {
      if (timePicker === picker) {
        timePicker = null
        model.setPresented(false)
      }
    }
    // No keyboard-entry toggle, as the date dialog has no text-entry one.
    decorateWhenShown(picker, listOf(com.google.android.material.R.id.material_timepicker_mode_button)) { root ->
      listOf(
        com.google.android.material.R.id.material_timepicker_ok_button,
        com.google.android.material.R.id.material_timepicker_cancel_button,
      ).mapNotNull { root.findViewById<TextView>(it) }
    }
    timePicker = picker
    picker.show(activity.supportFragmentManager, tag)
  }

  /**
   * Once the dialog's view exists: hides [hidden] and gives the buttons [buttons] finds the tint.
   * Material's dialogs take colours only from a theme resource, so the buttons are the part a
   * runtime colour can reach (and, for the calendar, the selected day: [SelectedDayTint]).
   */
  private fun decorateWhenShown(
    dialog: DialogFragment,
    hidden: List<Int>,
    buttons: (View) -> List<TextView>,
  ) {
    dialog.lifecycle.addObserver(
      LifecycleEventObserver { _, event ->
        if (event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
        val root = dialog.view ?: return@LifecycleEventObserver
        for (id in hidden) root.findViewById<View>(id)?.visibility = View.GONE
        val tint = model.tintColor ?: return@LifecycleEventObserver
        for (button in buttons(root)) button.setTextColor(tint)
      },
    )
  }

  private fun utcMonthStart(year: Int, month: Int): Long =
    DatePickerModel.utcCalendar().apply {
      clear()
      set(year, month, 1)
    }.timeInMillis

  companion object {
    private const val TAG_PREFIX = "nitro-date-picker:"
    private val serial = AtomicInteger(0)

    /** Tags of dialogs a live presentation owns. */
    private val liveTags: MutableSet<String> = Collections.synchronizedSet(HashSet())

    /**
     * A dialog restored by the fragment manager after the activity was recreated has lost its
     * listeners, and no picker owns it: close it rather than leave a dialog that does nothing.
     */
    private fun removeStaleDialogs(activity: FragmentActivity) {
      for (fragment in activity.supportFragmentManager.fragments) {
        val fragmentTag = fragment.tag ?: continue
        if (fragment is DialogFragment && fragmentTag.startsWith(TAG_PREFIX) && fragmentTag !in liveTags) {
          fragment.dismissAllowingStateLoss()
        }
      }
    }
  }
}

/** Paints the dialog calendar's selected day in the tint (the role Material's `primary` plays). */
internal class SelectedDayTint(private val tint: Int) : DayViewDecorator() {
  override fun getBackgroundColor(
    context: Context,
    year: Int,
    month: Int,
    day: Int,
    valid: Boolean,
    selected: Boolean,
  ): ColorStateList? = if (selected && valid) ColorStateList.valueOf(tint) else null

  override fun describeContents(): Int = 0

  override fun writeToParcel(dest: Parcel, flags: Int) {
    dest.writeInt(tint)
  }

  companion object CREATOR : Parcelable.Creator<SelectedDayTint> {
    override fun createFromParcel(source: Parcel): SelectedDayTint = SelectedDayTint(source.readInt())

    override fun newArray(size: Int): Array<SelectedDayTint?> = arrayOfNulls(size)
  }
}
