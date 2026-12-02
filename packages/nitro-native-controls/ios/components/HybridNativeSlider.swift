// The Slider in NitroUI: react-native-nitro-ui's SwiftUI `Slider` (`SliderContent`, shared) in a
// NitroUI view. It takes the width layout gives it.

import NitroLayout
import NitroModules
import NitroUIRenderer
import SwiftUI
import UIKit

final class HybridNativeSlider: HybridNativeSliderSpec {
  typealias AllowedChildrenType = Never

  let view = NitroControlHost<SliderContent>(model: SliderModel())
  let layoutNode = LayoutNode()
  var parentReference: (any HybridViewSpec)?
  var gestureRecognizers: [any HybridGestureRecognizerSpec] = []
  private var measureContext: NitroControlMeasure?
  private lazy var a11yElement = NitroUiSliderAccessibilityElement(model: view.model, anchor: view)
  private var isDirty = true

  override init() throws {
    try super.init()
    view.sizing = .fillWidth
    let host = view
    measureContext = NitroControlMeasure(node: layoutNode) { width, widthMode, height, heightMode in
      host.measure(width: width, widthMode: widthMode, height: height, heightMode: heightMode)
    }
    // VoiceOver adjusts the slider through one element that stands for the whole control.
    view.accessibilityElements = [a11yElement]
    model.a11yElement = a11yElement
  }

  private var model: SliderModel { view.model }

  var value: Double? {
    get { model.state.js }
    set { model.state.js = newValue }
  }

  var defaultValue: Double? {
    get { model.defaultValue }
    set { model.defaultValue = newValue }
  }

  var mostRecentEventCount: Double {
    get { Double(model.state.jsEvents) }
    set { model.state.jsEvents = Int(newValue) }
  }

  var minimumValue: Double {
    get { model.minimumValue }
    set {
      guard newValue != model.minimumValue else { return }
      model.minimumValue = newValue
      isDirty = true
    }
  }

  var maximumValue: Double {
    get { model.maximumValue }
    set {
      guard newValue != model.maximumValue else { return }
      model.maximumValue = newValue
      isDirty = true
    }
  }

  var step: Double {
    get { model.step }
    set {
      guard newValue != model.step else { return }
      model.step = newValue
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

  private var onSlidingStartCallback: (any Callback<(Double, Double), Void>)?
  var onSlidingStart: (any Callback<(Double, Double), Void>)? {
    get { onSlidingStartCallback }
    set {
      onSlidingStartCallback = newValue
      model.onSlidingStart = nitroUiFunction(newValue)
    }
  }

  private var onSlidingCompleteCallback: (any Callback<(Double, Double), Void>)?
  var onSlidingComplete: (any Callback<(Double, Double), Void>)? {
    get { onSlidingCompleteCallback }
    set {
      onSlidingCompleteCallback = newValue
      model.onSlidingComplete = nitroUiFunction(newValue)
    }
  }

  var onNativeSizeChange: (any Callback<(), Void>)? {
    didSet {
      let callback = onNativeSizeChange
      view.onSizeChange = callback.map { callback in { callback.callAndForget(()) } }
    }
  }

  func afterUpdate() throws {
    // `value`, `defaultValue`, the range and `step` can land in one batch in any order, so nothing
    // is interpreted until the batch is complete.
    if let js = model.state.js {
      let quantised = model.quantize(js)
      if quantised != js { model.state.js = quantised }
    }
    if model.state.js == nil, !model.didApplyDefault, let initial = model.defaultValue {
      model.didApplyDefault = true
      model.state.displayed = model.quantize(initial)
      isDirty = true
    }
    // The event counts decide whether React's write wins over what the user just dragged to;
    // mid-drag it does not.
    if model.state.reconcile() {
      isDirty = true
    }
    let shown = model.quantize(model.state.displayed)
    if shown != model.state.displayed {
      model.state.displayed = shown
      isDirty = true
    }
    model.refreshAccessibility()
    guard isDirty else { return }
    isDirty = false
    view.commit()
  }
}
