// The Picker in NitroUI: react-native-nitro-ui's SwiftUI `Picker` (`PickerContent`, shared) in a
// NitroUI view. The menu variant presents UIKit's menu from this view's window.

import NitroLayout
import NitroModules
import NitroUIRenderer
import SwiftUI
import UIKit

final class HybridNativePicker: HybridNativePickerSpec {
  typealias AllowedChildrenType = Never

  let view = NitroControlHost<PickerContent>(model: PickerModel())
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
    // A pick shows another title, so another width, possibly with no commit to follow
    // (an uncontrolled picker).
    model.holdSizeReports = { [weak host] in host?.requestRelayout() }
  }

  private var model: PickerModel { view.model }

  var options: [String] {
    get { model.options }
    set {
      guard newValue != model.options else { return }
      model.options = newValue
      view.noteSizeMayHaveChanged()
      isDirty = true
    }
  }

  var selectedIndex: Double? {
    get { model.state.js.map { PickerModel.clamp($0, to: model.options.count) } }
    set { model.state.js = newValue }
  }

  var defaultSelectedIndex: Double {
    get { model.defaultSelectedIndex }
    set { model.defaultSelectedIndex = newValue }
  }

  var mostRecentEventCount: Double {
    get { Double(model.state.jsEvents) }
    set { model.state.jsEvents = Int(newValue) }
  }

  var variant: String {
    get { model.variant }
    set {
      let next = PickerModel.resolvedVariant(newValue)
      guard next != model.variant else { return }
      model.variant = next
      view.sizing = PickerModel.isWheel(next) ? .fillWidth : .intrinsic
      view.noteSizeMayHaveChanged()
      isDirty = true
    }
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

  private var onValueChangeCallback: (any Callback<(Double, Double), Void>)?
  var onValueChange: (any Callback<(Double, Double), Void>)? {
    get { onValueChangeCallback }
    set {
      onValueChangeCallback = newValue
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
    let optionCount = model.options.count
    let shownBefore = model.state.displayed
    if let js = model.state.js {
      let clamped = PickerModel.clamp(js, to: optionCount)
      if clamped != js { model.state.js = clamped }
    }
    if model.state.js == nil, !model.didApplyDefault, optionCount > 0 {
      model.didApplyDefault = true
      let seeded = PickerModel.clamp(model.defaultSelectedIndex, to: optionCount)
      if seeded != model.state.displayed {
        model.state.displayed = seeded
        isDirty = true
      }
    }
    if model.state.reconcile() {
      isDirty = true
    }
    let shown = PickerModel.clamp(model.state.displayed, to: optionCount)
    if shown != model.state.displayed {
      model.state.displayed = shown
      isDirty = true
    }
    // The size-report hold is react-native-nitro-ui's sizing cache; there is none here.
    model.pickStamp = nil
    if model.state.displayed != shownBefore {
      view.noteSizeMayHaveChanged()
    }
    guard isDirty else { return }
    isDirty = false
    view.commit()
  }
}
