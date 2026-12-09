// The SegmentedControl in NitroUI: react-native-nitro-ui's SwiftUI segmented `Picker`
// (`SegmentedControlContent`, copied here) in a NitroUI view.

import NitroLayout
import NitroModules
import NitroUIRenderer
import SwiftUI
import UIKit

final class HybridSegmentedControlView: HybridSegmentedControlViewSpec {
  typealias AllowedChildrenType = Never

  let view = NitroControlHost<SegmentedControlContent>(model: SegmentedControlModel())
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

  private var model: SegmentedControlModel { view.model }

  var options: [String] {
    get { model.options }
    set {
      guard newValue != model.options else { return }
      model.options = newValue
      // The labels decide the control's width.
      view.noteSizeMayHaveChanged()
      isDirty = true
    }
  }

  var selectedIndex: Double? {
    get { model.state.js.map { SegmentedControlModel.clamp($0, to: model.options.count) } }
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
    if let js = model.state.js {
      let clamped = SegmentedControlModel.clamp(js, to: optionCount)
      if clamped != js { model.state.js = clamped }
    }
    if model.state.js == nil, !model.didApplyDefault, optionCount > 0 {
      model.didApplyDefault = true
      let seeded = SegmentedControlModel.clamp(model.defaultSelectedIndex, to: optionCount)
      if seeded != model.state.displayed {
        model.state.displayed = seeded
        isDirty = true
      }
    }
    if model.state.reconcile() {
      isDirty = true
    }
    // An option list that shrank can leave the shown index past the end.
    let shown = SegmentedControlModel.clamp(model.state.displayed, to: optionCount)
    if shown != model.state.displayed {
      model.state.displayed = shown
      isDirty = true
    }
    guard isDirty else { return }
    isDirty = false
    view.commit()
  }
}
