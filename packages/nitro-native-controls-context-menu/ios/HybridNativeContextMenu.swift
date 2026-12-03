// The ContextMenu in NitroUI: a NitroUI container view with react-native-nitro-ui's context menu
// interaction (`ContextMenuController`, shared) on it. NitroUI lays the children out in it.

import NitroLayout
import NitroModules
import NitroUIRenderer
import UIKit

// This module's NativeMenuRow (the same struct as NitroNativeMenu's) as the shared MenuRowData.
extension MenuRowData {
  init(_ row: NativeMenuRow) {
    self.init(
      id: row.id,
      kind: row.kind,
      title: row.title,
      parentId: row.parentId,
      disabled: row.disabled,
      destructive: row.destructive,
      systemImage: row.systemImage,
      androidIcon: row.androidIcon,
      subtitle: row.subtitle,
      checked: row.checked
    )
  }
}

final class HybridNativeContextMenu: HybridNativeContextMenuSpec {
  typealias AllowedChildrenType = any NitroUIRenderer.View

  let view = UIView()
  let layoutNode = LayoutNode()
  var parentReference: (any HybridViewSpec)?
  var gestureRecognizers: [any HybridGestureRecognizerSpec] = []
  private let controller = ContextMenuController()
  private let windowWatch = NitroWindowWatchView()
  private var menuDirty = false
  private var explicitRadius: CGFloat?

  override init() throws {
    try super.init()
    controller.attach(to: view)
    // NitroUI tells a removed view nothing, so leaving the window is where an open menu closes.
    windowWatch.onWindowChange = { [weak self] inWindow in
      guard let self, !inWindow, self.controller.isOpen else { return }
      self.controller.interaction?.dismissMenu()
      self.controller.finishClose(generation: self.controller.openGeneration)
    }
    view.addSubview(windowWatch)
  }

  private var rawRows: [NativeMenuRow] = []
  var rows: [NativeMenuRow] {
    get { rawRows }
    set {
      rawRows = newValue
      controller.entries = parseMenuRows(newValue.map(MenuRowData.init))
      menuDirty = true
    }
  }

  var title: String? {
    get { controller.title }
    set {
      guard newValue != controller.title else { return }
      controller.title = newValue
      menuDirty = true
    }
  }

  var disabled: Bool {
    get { controller.disabled }
    set { controller.disabled = newValue }
  }

  var previewCornerRadius: Double? {
    get { explicitRadius.map(Double.init) }
    set { explicitRadius = newValue.map { CGFloat($0) } }
  }

  private var onSelectCallback: (any Callback<(String), Void>)?
  var onSelect: (any Callback<(String), Void>)? {
    get { onSelectCallback }
    set {
      onSelectCallback = newValue
      controller.select = nitroUiFunction(newValue)
    }
  }

  private var onOpenCallback: (any Callback<(), Void>)?
  var onOpen: (any Callback<(), Void>)? {
    get { onOpenCallback }
    set {
      onOpenCallback = newValue
      controller.open = nitroUiFunction(newValue)
    }
  }

  private var onCloseCallback: (any Callback<(), Void>)?
  var onClose: (any Callback<(), Void>)? {
    get { onCloseCallback }
    set {
      onCloseCallback = newValue
      controller.close = nitroUiFunction(newValue)
    }
  }

  func afterUpdate() throws {
    // NitroUI's corner radius is on the layer, so the preview follows it unless told otherwise.
    controller.previewCornerRadius = explicitRadius ?? view.layer.cornerRadius
    if controller.isOpen {
      if controller.disabled || controller.actionableRowCount == 0 {
        // A disabled or empty control cannot own a live menu; `willEnd` reports the close.
        controller.interaction?.dismissMenu()
      } else if menuDirty {
        controller.interaction?.updateVisibleMenu { [weak controller] current in
          controller?.buildMenu() ?? current
        }
      }
    }
    menuDirty = false
  }
}

/// A hidden, zero-size subview that reports its window: the container's own `didMoveToWindow`
/// belongs to a plain `UIView`.
final class NitroWindowWatchView: UIView {
  var onWindowChange: ((Bool) -> Void)?

  override init(frame: CGRect) {
    super.init(frame: frame)
    isHidden = true
    isUserInteractionEnabled = false
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) {
    fatalError("not used")
  }

  override func didMoveToWindow() {
    super.didMoveToWindow()
    onWindowChange?(window != nil)
  }
}
