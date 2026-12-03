// The Checkbox in NitroUI: react-native-nitro-ui's SwiftUI checkbox toggle (`CheckboxContent`,
// shared) in a NitroUI view.

import NitroLayout
import NitroModules
import NitroUIRenderer
import SwiftUI
import UIKit

final class HybridNativeCheckbox: HybridNativeCheckboxSpec {
  typealias AllowedChildrenType = Never

  let view = NitroControlHost<CheckboxContent>(model: CheckboxModel())
  let layoutNode = LayoutNode()
  var parentReference: (any HybridViewSpec)?
  var gestureRecognizers: [any HybridGestureRecognizerSpec] = []
  private var measureContext: NitroControlMeasure?
  private var isDirty = true

  override init() throws {
    try super.init()
    view.sizing = .intrinsic
    let host = view
    measureContext = NitroControlMeasure(node: layoutNode) { width, widthMode, height, heightMode in
      host.measure(width: width, widthMode: widthMode, height: height, heightMode: heightMode)
    }
    let node = layoutNode.ref
    view.markLayoutDirty = { NLMarkDirty(node) }
  }

  private var model: CheckboxModel { view.model }

  var checked: Bool? {
    get { model.state.js }
    set { model.state.js = newValue }
  }

  var defaultChecked: Bool? {
    get { model.defaultChecked }
    set {
      model.defaultChecked = newValue
      guard model.state.js == nil, !model.didApplyDefault, let seed = newValue else { return }
      model.didApplyDefault = true
      guard seed != model.state.displayed else { return }
      model.state.displayed = seed
      isDirty = true
    }
  }

  var indeterminate: Bool {
    get { model.indeterminate }
    set {
      guard newValue != model.indeterminate else { return }
      model.indeterminate = newValue
      isDirty = true
    }
  }

  var iosStyle: String {
    get { model.iosStyle.rawValue }
    set {
      let next = NitroUiCheckboxStyle.resolve(newValue)
      guard next != model.iosStyle else { return }
      model.iosStyle = next
      view.noteSizeMayHaveChanged()
      isDirty = true
    }
  }

  var mostRecentEventCount: Double {
    get { Double(model.state.jsEvents) }
    set { model.state.jsEvents = Int(newValue) }
  }

  var label: String? {
    get { model.label }
    set {
      guard newValue != model.label else { return }
      model.label = newValue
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

  var accessibilityLabel: String? {
    get { model.accessibilityLabel }
    set {
      guard newValue != model.accessibilityLabel else { return }
      model.accessibilityLabel = newValue
      isDirty = true
    }
  }

  private var onCheckedChangeCallback: (any Callback<(Bool, Double), Void>)?
  var onCheckedChange: (any Callback<(Bool, Double), Void>)? {
    get { onCheckedChangeCallback }
    set {
      onCheckedChangeCallback = newValue
      model.onChange = nitroUiFunction(newValue)
    }
  }

  var onNativeSizeChange: (any Callback<(), Void>)? {
    didSet {
      let callback = onNativeSizeChange
      view.onSizeChange = callback.map { callback in { callback.callAndForget(()) } }
    }
  }

  func afterUpdate() throws {
    if model.state.reconcile() {
      isDirty = true
    }
    guard isDirty else { return }
    isDirty = false
    view.commit()
  }
}
