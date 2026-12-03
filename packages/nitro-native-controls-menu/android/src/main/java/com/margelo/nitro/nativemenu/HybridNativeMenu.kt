package com.margelo.nitro.nativemenu

import com.margelo.nitro.nativecontrols.NitroComposeControlHost
import com.margelo.nitro.nativecontrols.NitroControlSizing
import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.nitroui.ButtonScale
import com.margelo.nitro.nitroui.ButtonVariant
import com.margelo.nitro.nitroui.MenuContent
import com.margelo.nitro.nitroui.MenuModel
import com.margelo.nitro.nitroui.MenuRowData
import com.margelo.nitro.nitroui.MenuUi
import com.margelo.nitro.nitroui.NitroUiAppIconArtwork
import com.margelo.nitro.nitroui.parseMenuRows
import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/**
 * The Menu in NitroUI: react-native-nitro-ui's Material 3 button and `DropdownMenu` in a NitroUI
 * view. The menu opens in a popup window of its own.
 */
class HybridNativeMenu private constructor(
  private val host: NitroComposeControlHost<MenuModel>,
  override val nativeState: ViewState,
) : HybridNativeMenuSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
    host.markLayoutDirty = { nativeState.layoutNode.markDirty() }
  }

  private val model: MenuModel
    get() = host.model

  private var sizeMayHaveChanged = false

  private val iconArtwork = NitroUiAppIconArtwork(AndroidHost.context)

  override var title: String
    get() = model.title
    set(next) {
      if (next == model.title) return
      model.title = next
      sizeMayHaveChanged = true
    }

  override var variant: String
    get() = model.variant.wireName
    set(next) {
      val resolved = ButtonVariant.from(next)
      if (resolved == model.variant) return
      model.variant = resolved
      sizeMayHaveChanged = true
    }

  override var size: String
    get() = model.scale.wireName
    set(next) {
      val resolved = ButtonScale.from(next)
      if (resolved == model.scale) return
      model.scale = resolved
      sizeMayHaveChanged = true
    }

  override var disabled: Boolean
    get() = !model.enabled
    set(next) {
      model.enabled = !next
      if (next) model.setOpen(false)
    }

  private var rawRows: Array<NativeMenuRow> = emptyArray()
  override var rows: Array<NativeMenuRow>
    get() = rawRows
    set(next) {
      if (next.contentEquals(rawRows)) return
      rawRows = next
      model.rows =
        next.map { row ->
          MenuRowData(
            id = row.id,
            kind = row.kind,
            title = row.title,
            parentId = row.parentId,
            disabled = row.disabled,
            destructive = row.destructive,
            systemImage = row.systemImage,
            androidIcon = row.androidIcon,
            subtitle = row.subtitle,
            checked = row.checked,
          )
        }
      model.entries = parseMenuRows(model.rows)
    }

  private var tintRGBA: Double? = null
  override var tintColor: Double?
    get() = tintRGBA
    set(next) {
      tintRGBA = next
      model.tintColor = next?.let { ViewState.colorToArgb(it) }
    }

  /** iOS only; stored for the getter. */
  override var systemImage: String?
    get() = model.systemImage
    set(next) {
      model.systemImage = next
    }

  override var androidIcon: String?
    get() = model.androidIcon
    set(next) {
      if (next == model.androidIcon) return
      model.androidIcon = next
      sizeMayHaveChanged = true
    }

  override var hasPrimaryAction: Boolean
    get() = model.hasPrimaryAction
    set(next) {
      if (next == model.hasPrimaryAction) return
      model.hasPrimaryAction = next
      sizeMayHaveChanged = true
    }

  override var accessibilityLabel: String?
    get() = model.accessibilityLabel
    set(next) {
      model.accessibilityLabel = next
    }

  override var onSelect: Callback<(id: String) -> Unit>? = null
    set(next) {
      field = next
      model.onSelect = next?.asFunction()
    }

  override var onOpen: Callback<() -> Unit>? = null
    set(next) {
      field = next
      model.onOpen = next?.asFunction()
    }

  override var onClose: Callback<() -> Unit>? = null
    set(next) {
      field = next
      model.onClose = next?.asFunction()
    }

  override var primaryAction: Callback<() -> Unit>? = null
    set(next) {
      field = next
      model.primaryAction = next?.asFunction()
    }

  override var onNativeSizeChange: Callback<() -> Unit>? = null
    set(next) {
      field = next
      host.onSizeChange = next?.let { callback -> { callback.callAndForget() } }
    }

  override fun afterUpdate() {
    nativeState.afterUpdate()
    // Icons are resolved once per batch, not in a setter: a lookup can take a lock or open a socket.
    model.resolveAndroidIcon(iconArtwork)
    model.resolveRowIcons(iconArtwork)
    if (sizeMayHaveChanged) {
      sizeMayHaveChanged = false
      host.noteSizeMayHaveChanged()
    }
  }

  companion object : HybridNativeMenuSpec.Companion {
    override fun constructor(): HybridNativeMenu {
      val model = MenuModel()
      val ui = MenuUi(model)
      val host = NitroComposeControlHost(AndroidHost.context, model) { MenuContent(ui) }
      host.sizing = NitroControlSizing.INTRINSIC
      return HybridNativeMenu(host, ViewState(host, host.measure))
    }
  }
}
