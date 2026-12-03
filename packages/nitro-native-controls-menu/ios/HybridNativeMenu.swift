// The Menu in NitroUI: react-native-nitro-ui's SwiftUI `Menu` (`MenuContent`, shared) in a NitroUI
// view. UIKit presents the menu from this view's window.

import NitroLayout
import NitroModules
import NitroUIRenderer
import SwiftUI
import UIKit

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

final class HybridNativeMenu: HybridNativeMenuSpec {
  typealias AllowedChildrenType = Never

  let view = NitroControlHost<MenuContent>(model: MenuModel())
  let layoutNode = LayoutNode()
  var parentReference: (any HybridViewSpec)?
  var gestureRecognizers: [any HybridGestureRecognizerSpec] = []
  private var measureContext: NitroControlMeasure?
  private var isDirty = true

  override init() throws {
    try super.init()
    view.sizing = .intrinsic
    // As react-native-nitro-ui's: the menu is presented through the containing view controller.
    view.needsContainment = true
    let host = view
    measureContext = NitroControlMeasure(node: layoutNode) { width, widthMode, height, heightMode in
      host.measure(width: width, widthMode: widthMode, height: height, heightMode: heightMode)
    }
    let node = layoutNode.ref
    view.markLayoutDirty = { NLMarkDirty(node) }
  }

  private var model: MenuModel { view.model }

  var title: String {
    get { model.title }
    set {
      guard newValue != model.title else { return }
      model.title = newValue
      view.noteSizeMayHaveChanged()
      isDirty = true
    }
  }

  var variant: String {
    get { model.variant.rawValue }
    set {
      let next = ButtonVariant(rawValue: newValue) ?? .filled
      guard next != model.variant else { return }
      model.variant = next
      view.noteSizeMayHaveChanged()
      isDirty = true
    }
  }

  var size: String {
    get { model.scale.rawValue }
    set {
      let next = ButtonScale(rawValue: newValue) ?? .medium
      guard next != model.scale else { return }
      model.scale = next
      view.noteSizeMayHaveChanged()
      isDirty = true
    }
  }

  var disabled: Bool {
    get { model.disabled }
    set {
      guard newValue != model.disabled else { return }
      model.disabled = newValue
      isDirty = true
    }
  }

  private var rawRows: [NativeMenuRow] = []
  var rows: [NativeMenuRow] {
    get { rawRows }
    set {
      rawRows = newValue
      model.entries = parseMenuRows(newValue.map(MenuRowData.init))
      // The rows live in the menu, so the button's size does not change.
      isDirty = true
    }
  }

  private var tintRGBA: Double?
  var tintColor: Double? {
    get { tintRGBA }
    set {
      guard newValue != tintRGBA else { return }
      tintRGBA = newValue
      model.tint = newValue.map { UIColor(rgba: UInt32($0)) }
      isDirty = true
    }
  }

  var systemImage: String? {
    get { model.systemImage }
    set {
      // A name that does not resolve would draw the missing-symbol placeholder.
      let next = newValue.flatMap { UIImage(systemName: $0) == nil ? nil : $0 }
      guard next != model.systemImage else { return }
      model.systemImage = next
      view.noteSizeMayHaveChanged()
      isDirty = true
    }
  }

  /// Android only; stored for the getter.
  var androidIcon: String? {
    get { model.androidIcon }
    set { model.androidIcon = newValue }
  }

  var hasPrimaryAction: Bool {
    get { model.hasPrimaryAction }
    set {
      guard newValue != model.hasPrimaryAction else { return }
      model.hasPrimaryAction = newValue
      view.noteSizeMayHaveChanged()
      isDirty = true
    }
  }

  var accessibilityLabel: String? {
    get { model.accessibilityLabel }
    set {
      guard newValue != model.accessibilityLabel else { return }
      model.accessibilityLabel = newValue
      isDirty = true
    }
  }

  private var onSelectCallback: (any Callback<(String), Void>)?
  var onSelect: (any Callback<(String), Void>)? {
    get { onSelectCallback }
    set {
      onSelectCallback = newValue
      model.onSelect = nitroUiFunction(newValue)
    }
  }

  private var onOpenCallback: (any Callback<(), Void>)?
  var onOpen: (any Callback<(), Void>)? {
    get { onOpenCallback }
    set {
      onOpenCallback = newValue
      model.onOpen = nitroUiFunction(newValue)
    }
  }

  private var onCloseCallback: (any Callback<(), Void>)?
  var onClose: (any Callback<(), Void>)? {
    get { onCloseCallback }
    set {
      onCloseCallback = newValue
      model.onClose = nitroUiFunction(newValue)
    }
  }

  private var primaryActionCallback: (any Callback<(), Void>)?
  var primaryAction: (any Callback<(), Void>)? {
    get { primaryActionCallback }
    set {
      primaryActionCallback = newValue
      model.primaryAction = nitroUiFunction(newValue)
    }
  }

  var onNativeSizeChange: (any Callback<(), Void>)? {
    didSet {
      let callback = onNativeSizeChange
      view.onSizeChange = callback.map { callback in { callback.callAndForget(()) } }
    }
  }

  func afterUpdate() throws {
    guard isDirty else { return }
    isDirty = false
    view.commit()
  }
}
