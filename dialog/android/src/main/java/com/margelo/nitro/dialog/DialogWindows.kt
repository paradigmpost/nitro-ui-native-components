package com.margelo.nitro.dialog

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDialog
import androidx.core.graphics.ColorUtils
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.widget.TextViewCompat
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDragHandleView
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel
import kotlin.math.roundToInt
import androidx.appcompat.R as AppCompatR
import com.google.android.material.R as MaterialR

/** Material's alpha for disabled content. */
private const val DISABLED_CONTENT_ALPHA = 0.38f

/** Material 3's pressed state layer. */
private const val PRESSED_STATE_ALPHA = 0.10f

/** The Material 3 theme dialogs are built in, and the colours and type they read from it. */
internal object DialogStyle {
  /** Material 3, light or dark with the system, over dynamic colour where the device has it. */
  fun themed(context: Context): Context =
    DynamicColors.wrapContextIfAvailable(
      ContextThemeWrapper(context, MaterialR.style.Theme_Material3_DayNight_NoActionBar),
    )

  fun color(context: Context, attr: Int): Int = MaterialColors.getColor(context, attr, "nitro-ui dialog")

  fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density).roundToInt()

  fun textAppearance(view: TextView, attr: Int) {
    val value = TypedValue()
    if (view.context.theme.resolveAttribute(attr, value, true) && value.resourceId != 0) {
      TextViewCompat.setTextAppearance(view, value.resourceId)
    }
  }

  /** [enabled] while enabled, the theme's disabled content colour otherwise. */
  fun contentColors(context: Context, enabled: Int): ColorStateList {
    val disabled = ColorUtils.setAlphaComponent(
      color(context, MaterialR.attr.colorOnSurface),
      (DISABLED_CONTENT_ALPHA * 255).roundToInt(),
    )
    return ColorStateList(
      arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
      intArrayOf(disabled, enabled),
    )
  }

  fun pressedColor(content: Int): ColorStateList =
    ColorStateList.valueOf(ColorUtils.setAlphaComponent(content, (PRESSED_STATE_ALPHA * 255).roundToInt()))
}

/** One presentation: a dialog window built for the controller's props, and kept in step with them. */
internal abstract class DialogWindow(
  protected val controller: DialogController,
  /** The variant this window shows; another variant replaces it. */
  val variant: String,
) {
  protected abstract val dialog: AppCompatDialog

  /** Applies the controller's current props. */
  abstract fun bind()

  fun show() {
    dialog.show()
  }

  /** Takes the window down. Its listeners still run, and the controller ignores them. */
  abstract fun close(animated: Boolean)

  protected fun listen() {
    dialog.setOnCancelListener { controller.userDismissed(this) }
    dialog.setOnDismissListener { controller.windowDismissed(this) }
  }
}

/**
 * `alert`: a Material 3 alert dialog. Its content is built here rather than from the dialog's own
 * title, message and three buttons, so every action gets a button and every prop applies while it
 * is up: title, message, then the buttons, laid out as Compose Material 3's `AlertDialog` does.
 */
internal class AlertWindow(context: Context, controller: DialogController) : DialogWindow(controller, "alert") {
  private val builder = MaterialAlertDialogBuilder(context)
  private val content = LinearLayout(builder.context)
  private val titleView = TextView(builder.context)
  private val messageView = TextView(builder.context)
  private val buttons = DialogButtonRow(builder.context)
  override val dialog: AlertDialog

  init {
    val themed = builder.context
    val padding = DialogStyle.dp(themed, 24)
    content.orientation = LinearLayout.VERTICAL
    content.setPadding(padding, padding, padding, padding)
    DialogStyle.textAppearance(titleView, MaterialR.attr.textAppearanceHeadlineSmall)
    titleView.setTextColor(DialogStyle.color(themed, MaterialR.attr.colorOnSurface))
    ViewCompat.setAccessibilityHeading(titleView, true)
    content.addView(
      titleView,
      LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { bottomMargin = DialogStyle.dp(themed, 16) },
    )
    DialogStyle.textAppearance(messageView, MaterialR.attr.textAppearanceBodyMedium)
    messageView.setTextColor(DialogStyle.color(themed, MaterialR.attr.colorOnSurfaceVariant))
    content.addView(
      messageView,
      LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { bottomMargin = DialogStyle.dp(themed, 24) },
    )
    content.addView(buttons, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    dialog = builder.setView(content).create()
    listen()
  }

  override fun bind() {
    val themed = builder.context
    titleView.text = controller.title
    ViewCompat.setAccessibilityPaneTitle(content, controller.title)
    val message = controller.message
    messageView.text = message
    messageView.visibility = if (message == null) View.GONE else View.VISIBLE
    dialog.setCancelable(controller.dismissible)
    dialog.setCanceledOnTouchOutside(controller.dismissible)

    // The cancel action, then the others in order; the row puts them at the end and wraps them.
    val actions = controller.actions
    val cancel = actions.firstOrNull { it.role == "cancel" }
    val ordered = listOfNotNull(cancel) + actions.filter { it !== cancel }
    buttons.removeAllViews()
    for (action in ordered) {
      val content =
        when {
          action.role == "destructive" -> DialogStyle.color(themed, AppCompatR.attr.colorError)
          controller.tintColor != null -> controller.tintColor!!
          else -> DialogStyle.color(themed, AppCompatR.attr.colorPrimary)
        }
      val button = MaterialButton(themed, null, AppCompatR.attr.borderlessButtonStyle)
      button.text = action.title
      button.isEnabled = !action.disabled
      button.setTextColor(DialogStyle.contentColors(themed, content))
      button.rippleColor = DialogStyle.pressedColor(content)
      button.setOnClickListener { controller.performAction(this, action.id) }
      buttons.addView(button)
    }
  }

  override fun close(animated: Boolean) {
    if (!animated) dialog.window?.setWindowAnimations(0)
    dialog.dismiss()
  }
}

/**
 * `confirmation`: a Material 3 modal bottom sheet with a drag handle, the title and message, and one
 * row per action in a segmented group, the cancel action last. It opens fully or not at all.
 */
internal class ConfirmationSheet(context: Context, controller: DialogController) :
  DialogWindow(controller, "confirmation") {
  override val dialog = BottomSheetDialog(context)
  private val themed = dialog.context
  private val content = LinearLayout(themed)
  private val titleView = TextView(themed)
  private val messageView = TextView(themed)
  private val rows = LinearLayout(themed)

  init {
    content.orientation = LinearLayout.VERTICAL
    content.setPadding(0, 0, 0, DialogStyle.dp(themed, 8))
    content.addView(BottomSheetDragHandleView(themed), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    DialogStyle.textAppearance(titleView, MaterialR.attr.textAppearanceTitleMedium)
    titleView.setTextColor(DialogStyle.color(themed, MaterialR.attr.colorOnSurface))
    ViewCompat.setAccessibilityHeading(titleView, true)
    titleView.setPadding(DialogStyle.dp(themed, 24), DialogStyle.dp(themed, 8), DialogStyle.dp(themed, 24), DialogStyle.dp(themed, 8))
    content.addView(titleView, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    DialogStyle.textAppearance(messageView, MaterialR.attr.textAppearanceBodyMedium)
    messageView.setTextColor(DialogStyle.color(themed, MaterialR.attr.colorOnSurfaceVariant))
    messageView.setPadding(DialogStyle.dp(themed, 24), 0, DialogStyle.dp(themed, 24), DialogStyle.dp(themed, 8))
    content.addView(messageView, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    // 16 dp inset, the radius of the group's outer corners: flush to the sheet they would cut
    // wedges against its edge.
    rows.orientation = LinearLayout.VERTICAL
    rows.setPadding(DialogStyle.dp(themed, 16), 0, DialogStyle.dp(themed, 16), 0)
    content.addView(rows, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    dialog.setContentView(content)
    dialog.dismissWithAnimation = true
    dialog.behavior.skipCollapsed = true
    dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
    listen()
  }

  override fun bind() {
    val title = controller.title
    titleView.text = title
    titleView.visibility = if (controller.titleVisibility == "hidden") View.GONE else View.VISIBLE
    dialog.setTitle(title)
    ViewCompat.setAccessibilityPaneTitle(content, title)
    val message = controller.message
    messageView.text = message
    messageView.visibility = if (message == null) View.GONE else View.VISIBLE
    val dismissible = controller.dismissible
    dialog.setCancelable(dismissible)
    dialog.setCanceledOnTouchOutside(dismissible)
    dialog.behavior.isDraggable = dismissible

    val ordered = controller.actions.sortedBy { if (it.role == "cancel") 1 else 0 }
    rows.removeAllViews()
    ordered.forEachIndexed { index, action ->
      val row = row(action, index, ordered.size)
      rows.addView(
        row,
        LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
          if (index > 0) topMargin = DialogStyle.dp(themed, SEGMENTED_GAP_DP)
        },
      )
    }
  }

  private fun row(action: DialogActionData, index: Int, count: Int): TextView {
    val onSurface = DialogStyle.color(themed, MaterialR.attr.colorOnSurface)
    // `tintColor` and the destructive role replace only the enabled content colour, so a disabled
    // row is still drawn disabled.
    val content =
      when {
        action.role == "destructive" -> DialogStyle.color(themed, AppCompatR.attr.colorError)
        controller.tintColor != null -> controller.tintColor!!
        else -> onSurface
      }
    val outer = DialogStyle.dp(themed, OUTER_CORNER_DP).toFloat()
    val inner = DialogStyle.dp(themed, INNER_CORNER_DP).toFloat()
    val top = if (index == 0) outer else inner
    val bottom = if (index == count - 1) outer else inner
    val shape =
      ShapeAppearanceModel.builder()
        .setTopLeftCornerSize(top)
        .setTopRightCornerSize(top)
        .setBottomLeftCornerSize(bottom)
        .setBottomRightCornerSize(bottom)
        .build()
    val container = MaterialShapeDrawable(shape)
    container.fillColor = ColorStateList.valueOf(DialogStyle.color(themed, MaterialR.attr.colorSurface))
    val row = TextView(themed)
    DialogStyle.textAppearance(row, MaterialR.attr.textAppearanceBodyLarge)
    row.text = action.title
    row.gravity = Gravity.CENTER_VERTICAL or Gravity.START
    row.minHeight = DialogStyle.dp(themed, 56)
    row.setPadding(DialogStyle.dp(themed, 16), DialogStyle.dp(themed, 8), DialogStyle.dp(themed, 16), DialogStyle.dp(themed, 8))
    row.background = RippleDrawable(DialogStyle.pressedColor(onSurface), container, null)
    row.setTextColor(DialogStyle.contentColors(themed, content))
    row.isEnabled = !action.disabled
    row.isClickable = true
    row.isFocusable = true
    row.announceAsButton()
    row.setOnClickListener { controller.performAction(this, action.id) }
    return row
  }

  override fun close(animated: Boolean) {
    if (animated && dialog.isShowing) {
      // `cancel()` slides the sheet out and then dismisses it; a sheet that is not dismissible is
      // not hideable, so make it hideable first.
      dialog.behavior.isHideable = true
      dialog.cancel()
    } else {
      dialog.dismissWithAnimation = false
      dialog.dismiss()
    }
  }

  private companion object {
    // Material 3's segmented list: outer and inner corners, and the gap between rows.
    const val OUTER_CORNER_DP = 16
    const val INNER_CORNER_DP = 4
    const val SEGMENTED_GAP_DP = 2
  }
}

/** Rows are buttons to accessibility services. */
private fun TextView.announceAsButton() {
  ViewCompat.setAccessibilityDelegate(
    this,
    object : AccessibilityDelegateCompat() {
      override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
        super.onInitializeAccessibilityNodeInfo(host, info)
        info.className = Button::class.java.name
      }
    },
  )
}

/**
 * The alert's buttons, laid out as Compose Material 3's `AlertDialogFlowRow`: in order at the end of
 * the line, 8 dp apart; a button that does not fit starts a new line 12 dp above, so the confirming
 * actions sit above the dismissive one.
 */
internal class DialogButtonRow(context: Context) : ViewGroup(context) {
  private val mainSpacing = DialogStyle.dp(context, 8)
  private val crossSpacing = DialogStyle.dp(context, 12)
  private var lines: List<List<View>> = emptyList()
  private var lineHeights = IntArray(0)

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    val widthMode = MeasureSpec.getMode(widthMeasureSpec)
    val available = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
    val bounded = widthMode != MeasureSpec.UNSPECIFIED
    val childWidthSpec =
      if (bounded) MeasureSpec.makeMeasureSpec(available.coerceAtLeast(0), MeasureSpec.AT_MOST)
      else MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
    val childHeightSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)

    val built = ArrayList<List<View>>()
    var current = ArrayList<View>()
    var currentWidth = 0
    var widest = 0
    for (index in 0 until childCount) {
      val child = getChildAt(index)
      if (child.visibility == View.GONE) continue
      child.measure(childWidthSpec, childHeightSpec)
      if (current.isNotEmpty() && bounded && currentWidth + mainSpacing + child.measuredWidth > available) {
        // Ensures that confirming actions appear above dismissive actions.
        built.add(0, current)
        widest = maxOf(widest, currentWidth)
        current = ArrayList()
        currentWidth = 0
      }
      currentWidth += (if (current.isEmpty()) 0 else mainSpacing) + child.measuredWidth
      current.add(child)
    }
    if (current.isNotEmpty()) {
      built.add(0, current)
      widest = maxOf(widest, currentWidth)
    }
    lines = built
    lineHeights = IntArray(built.size) { line -> built[line].maxOf { it.measuredHeight } }
    val height = lineHeights.sum() + crossSpacing * (built.size - 1).coerceAtLeast(0)
    val width = if (bounded) available else widest
    setMeasuredDimension(
      resolveSize(width + paddingLeft + paddingRight, widthMeasureSpec),
      resolveSize(height + paddingTop + paddingBottom, heightMeasureSpec),
    )
  }

  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    val rtl = layoutDirection == View.LAYOUT_DIRECTION_RTL
    val contentWidth = right - left - paddingLeft - paddingRight
    var y = paddingTop
    lines.forEachIndexed { line, views ->
      val lineWidth = views.sumOf { it.measuredWidth } + mainSpacing * (views.size - 1)
      // Arrangement.End: flush right in LTR; in RTL flush left, in reverse order.
      var x = if (rtl) paddingLeft + lineWidth else paddingLeft + contentWidth - lineWidth
      for (view in views) {
        if (rtl) {
          view.layout(x - view.measuredWidth, y, x, y + view.measuredHeight)
          x -= view.measuredWidth + mainSpacing
        } else {
          view.layout(x, y, x + view.measuredWidth, y + view.measuredHeight)
          x += view.measuredWidth + mainSpacing
        }
      }
      y += lineHeights[line] + crossSpacing
    }
  }
}
