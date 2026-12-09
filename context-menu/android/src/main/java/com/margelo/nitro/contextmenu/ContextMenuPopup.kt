package com.margelo.nitro.contextmenu

import android.content.Context
import android.graphics.PorterDuff
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.R as AppCompatR
import androidx.appcompat.view.ContextThemeWrapper
import androidx.appcompat.widget.ListPopupWindow
import androidx.core.view.ViewCompat
import androidx.core.widget.TextViewCompat
import com.google.android.material.R as MaterialR
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// The menu ContextMenu opens on Android: a Material 3 `ListPopupWindow` at the press point. Its
// list has the menu's title and each group's label as headings, a divider between groups, and a
// row per action with its icon or check, title, subtitle, destructive and disabled states.

/** One line of the popup's list. */
internal sealed class ContextMenuLine {
  /** The menu's title or a group's label: a heading, never picked. */
  data class Header(
    val title: String,
  ) : ContextMenuLine()

  /** Between two groups. */
  data object Divider : ContextMenuLine()

  data class Row(
    val item: MenuActionItem,
    val enabled: Boolean,
    val icon: NitroUiIconContent,
  ) : ContextMenuLine()
}

/**
 * The lines for [entries]: the menu's [title] above the first group, then each group's label
 * and rows, groups divided. A submenu is drawn inline, as a titled group.
 */
internal fun contextMenuLines(
  entries: List<MenuEntry>,
  title: String?,
  enabled: Boolean,
  icons: MenuRowIcons,
): List<ContextMenuLine> {
  val lines = ArrayList<ContextMenuLine>()
  if (title != null) {
    lines.add(ContextMenuLine.Header(title))
  }
  menuGroupsOf(entries).forEachIndexed { index, group ->
    if (index > 0) {
      lines.add(ContextMenuLine.Divider)
    }
    group.title?.let { lines.add(ContextMenuLine.Header(it)) }
    for (item in group.items) {
      lines.add(ContextMenuLine.Row(item, enabled && !item.disabled, icons.contentOf(item.id)))
    }
  }
  return lines
}

/**
 * Shows the model's menu in a `ListPopupWindow` anchored to [anchor], a zero-size child of the
 * host moved to the press point: the popup opens below the finger, or above it when there is
 * no room below, and scrolls when it is taller than the window.
 */
internal class ContextMenuPopup(
  private val anchor: View,
  private val model: ContextMenuModel,
) : ContextMenuModel.Presenter {
  private var popup: ListPopupWindow? = null
  private var themed: Context? = null
  private var adapter: ContextMenuAdapter? = null

  /** Material 3 over dynamic colour (Android 12+), light or dark with the system. */
  private fun themedContext(): Context =
    themed ?: DynamicColors.wrapContextIfAvailable(
      ContextThemeWrapper(anchor.context, MaterialR.style.Theme_Material3_DayNight_NoActionBar),
    ).also { themed = it }

  private fun lines(): List<ContextMenuLine> =
    contextMenuLines(model.entries, model.title, model.enabled, model.rowIcons)

  override fun show(
    x: Int,
    y: Int,
  ) {
    if (!anchor.isAttachedToWindow) {
      throw IllegalStateException("The anchor has no window")
    }
    dismiss()
    anchor.translationX = x.toFloat()
    anchor.translationY = y.toFloat()
    val context = themedContext()
    val adapter = ContextMenuAdapter(context, lines())
    this.adapter = adapter
    val window = ListPopupWindow(context)
    window.anchorView = anchor
    window.setAdapter(adapter)
    // Focusable: the back gesture dismisses it, and an outside tap dismisses it and is consumed.
    window.isModal = true
    window.setDropDownGravity(Gravity.START)
    window.horizontalOffset = 0
    window.verticalOffset = 0
    window.setContentWidth(adapter.measureContentWidth())
    window.setOnItemClickListener { _, _, position, _ ->
      val line = adapter.getItem(position) as? ContextMenuLine.Row ?: return@setOnItemClickListener
      if (line.enabled) model.applyPick(line.item.id)
    }
    window.setOnDismissListener {
      if (popup === window) {
        popup = null
        this.adapter = null
      }
      // Outside tap, the back gesture, or a close the model asked for: it reports once.
      model.setOpen(false)
    }
    popup = window
    window.show()
    window.listView?.let { list ->
      list.divider = null
      list.dividerHeight = 0
    }
  }

  override fun dismiss() {
    val window = popup ?: return
    popup = null
    adapter = null
    if (window.isShowing) window.dismiss()
  }

  override fun refresh() {
    val window = popup ?: return
    val adapter = adapter ?: return
    adapter.lines = lines()
    window.setContentWidth(adapter.measureContentWidth())
    // Showing again re-measures and moves the open window in place.
    if (window.isShowing) window.show()
  }
}

internal class ContextMenuAdapter(
  private val context: Context,
  lines: List<ContextMenuLine>,
) : BaseAdapter() {
  var lines: List<ContextMenuLine> = lines
    set(next) {
      field = next
      notifyDataSetChanged()
    }

  private val density = context.resources.displayMetrics.density

  private fun dp(value: Float): Int = (value * density).roundToInt()

  private val onSurface = MaterialColors.getColor(context, MaterialR.attr.colorOnSurface, 0xFF1D1B20.toInt())
  private val onSurfaceVariant =
    MaterialColors.getColor(context, MaterialR.attr.colorOnSurfaceVariant, 0xFF49454F.toInt())
  private val error = MaterialColors.getColor(context, AppCompatR.attr.colorError, 0xFFB3261E.toInt())
  private val outlineVariant =
    MaterialColors.getColor(context, MaterialR.attr.colorOutlineVariant, 0xFFCAC4D0.toInt())

  override fun getCount(): Int = lines.size

  override fun getItem(position: Int): Any = lines[position]

  override fun getItemId(position: Int): Long = position.toLong()

  override fun getViewTypeCount(): Int = 3

  override fun getItemViewType(position: Int): Int =
    when (lines[position]) {
      is ContextMenuLine.Header -> TYPE_HEADER
      ContextMenuLine.Divider -> TYPE_DIVIDER
      is ContextMenuLine.Row -> TYPE_ROW
    }

  override fun areAllItemsEnabled(): Boolean = false

  /** Only an enabled row is picked; a disabled one ignores the press and the menu stays open. */
  override fun isEnabled(position: Int): Boolean = (lines[position] as? ContextMenuLine.Row)?.enabled == true

  override fun getView(
    position: Int,
    convertView: View?,
    parent: ViewGroup?,
  ): View =
    when (val line = lines[position]) {
      is ContextMenuLine.Header -> bindHeader(convertView as? TextView ?: makeHeader(), line)
      ContextMenuLine.Divider -> convertView ?: makeDivider()
      is ContextMenuLine.Row -> bindRow(convertView as? RowViews ?: makeRow(), line)
    }

  /**
   * The widest line at its natural size, within Material's menu bounds (112 to 280 dp): a
   * longer title is cut with an ellipsis, a longer subtitle wraps to two lines.
   */
  fun measureContentWidth(): Int {
    val parent = FrameLayout(context)
    val unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    val views = arrayOfNulls<View>(viewTypeCount)
    var widest = 0
    for (index in 0 until count) {
      val type = getItemViewType(index)
      if (type == TYPE_DIVIDER) continue
      val view = getView(index, views[type], parent)
      views[type] = view
      view.measure(unspecified, unspecified)
      widest = max(widest, view.measuredWidth)
    }
    return min(max(widest, dp(MIN_WIDTH_DP)), dp(MAX_WIDTH_DP))
  }

  private fun makeHeader(): TextView =
    TextView(context).apply {
      TextViewCompat.setTextAppearance(this, MaterialR.style.TextAppearance_Material3_LabelLarge)
      setTextColor(onSurfaceVariant)
      isSingleLine = true
      ellipsize = TextUtils.TruncateAt.END
      gravity = Gravity.CENTER_VERTICAL
      minHeight = dp(40f)
      setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
      ViewCompat.setAccessibilityHeading(this, true)
    }

  private fun bindHeader(
    view: TextView,
    line: ContextMenuLine.Header,
  ): View {
    view.text = line.title
    return view
  }

  private fun makeDivider(): View =
    FrameLayout(context).apply {
      setPadding(0, dp(8f), 0, dp(8f))
      importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
      addView(
        View(context).apply { setBackgroundColor(outlineVariant) },
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, max(1, dp(1f))),
      )
    }

  /** A row: the leading icon or check, then the title over the subtitle. */
  internal inner class RowViews : LinearLayout(context) {
    val icon = ImageView(context)
    val title = TextView(context)
    val subtitle = TextView(context)
    var checked: Boolean? = null

    init {
      orientation = HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      minimumHeight = dp(48f)
      setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
      icon.scaleType = ImageView.ScaleType.FIT_CENTER
      addView(icon, LayoutParams(dp(24f), dp(24f)).apply { marginEnd = dp(12f) })
      val texts = LinearLayout(context).apply { orientation = VERTICAL }
      TextViewCompat.setTextAppearance(title, MaterialR.style.TextAppearance_Material3_BodyLarge)
      title.isSingleLine = true
      title.ellipsize = TextUtils.TruncateAt.END
      TextViewCompat.setTextAppearance(subtitle, MaterialR.style.TextAppearance_Material3_BodyMedium)
      subtitle.setTextColor(onSurfaceVariant)
      subtitle.maxLines = 2
      subtitle.ellipsize = TextUtils.TruncateAt.END
      texts.addView(title, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
      texts.addView(subtitle, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
      addView(texts, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
    }

    /** A checkable row reads as a checkbox, checked or not. */
    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
      super.onInitializeAccessibilityNodeInfo(info)
      val checked = checked ?: return
      info.className = CheckBox::class.java.name
      info.isCheckable = true
      info.isChecked = checked
    }
  }

  private fun makeRow(): RowViews = RowViews()

  private fun bindRow(
    view: RowViews,
    line: ContextMenuLine.Row,
  ): View {
    val item = line.item
    view.checked = item.checked
    view.isEnabled = line.enabled
    view.title.text = item.title
    // Material's disabled content is the colour at 38%.
    view.title.setTextColor(if (item.destructive && line.enabled) error else onSurface)
    view.title.alpha = if (line.enabled) 1f else DISABLED_ALPHA
    val subtitle = item.subtitle
    view.subtitle.text = subtitle
    view.subtitle.visibility = if (subtitle == null) View.GONE else View.VISIBLE
    view.subtitle.alpha = if (line.enabled) 1f else DISABLED_ALPHA
    // A checked row draws the check in place of its icon; an unchecked one keeps the slot.
    val drawable =
      if (item.checked == true) {
        NitroUiDrawables.drawable(context, NitroUiDrawables.resourceId(context, CHECK_DRAWABLE))?.mutate()
      } else {
        line.icon.drawable(context)
      }
    view.icon.setImageDrawable(drawable)
    // Tinted as Material tints a menu's icons; the artwork is shared, so a filter, not a tint.
    view.icon.setColorFilter(onSurfaceVariant, PorterDuff.Mode.SRC_IN)
    view.icon.alpha = if (line.enabled) 1f else DISABLED_ALPHA
    val reservesSlot = item.checked != null || line.icon != NitroUiIconContent.Absent
    view.icon.visibility = if (drawable != null || reservesSlot) View.VISIBLE else View.GONE
    return view
  }

  companion object {
    private const val TYPE_HEADER = 0
    private const val TYPE_DIVIDER = 1
    private const val TYPE_ROW = 2
    private const val MIN_WIDTH_DP = 112f
    private const val MAX_WIDTH_DP = 280f
    private const val DISABLED_ALPHA = 0.38f

    /** This package's check drawable, found by name: see [NitroUiDrawables]. */
    private const val CHECK_DRAWABLE = "contextmenu_check"
  }
}
