// The Switch in NitroUI: react-native-nitro-ui's SwiftUI `Toggle` (`SwitchContent`, shared) in a
// NitroUI view.

import NitroLayout
import NitroModules
import NitroUIRenderer
import SwiftUI
import UIKit

final class HybridNativeSwitch: HybridNativeSwitchSpec {
  typealias AllowedChildrenType = Never

  let view = NitroControlHost<SwitchContent>(model: SwitchModel())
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
  }

  private var model: SwitchModel { view.model }

  // MARK: - Props
  // Setters only store and mark dirty; everything is applied in `afterUpdate()`.

  var value: Bool? {
    get { model.state.js }
    // Not visual on its own: `displayed` follows only once the event count says JS has caught up.
    set { model.state.js = newValue }
  }

  var defaultValue: Bool? {
    get { model.defaultValue }
    set {
      model.defaultValue = newValue
      guard model.state.js == nil, !model.didApplyDefault, let initial = newValue else { return }
      model.didApplyDefault = true
      guard initial != model.state.displayed else { return }
      model.state.displayed = initial
      isDirty = true
    }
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

  private var onValueChangeCallback: (any Callback<(Bool, Double), Void>)?
  var onValueChange: (any Callback<(Bool, Double), Void>)? {
    get { onValueChangeCallback }
    set {
      onValueChangeCallback = newValue
      model.onChange = newValue.map { callback in { value, count in callback.callAndForget((value, count)) } }
    }
  }

  var onNativeSizeChange: (any Callback<(), Void>)? {
    didSet {
      let callback = onNativeSizeChange
      view.onSizeChange = callback.map { callback in { callback.callAndForget(()) } }
    }
  }

  // MARK: - Lifecycle

  func afterUpdate() throws {
    // The event-count handshake decides whether React's `value` wins over what the user just did,
    // including a change JS rejected.
    if model.state.reconcile() {
      isDirty = true
    }
    guard isDirty else { return }
    isDirty = false
    view.commit()
  }
}
