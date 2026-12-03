// The DatePicker in NitroUI: react-native-nitro-ui's SwiftUI `DatePicker` (`DatePickerContent`,
// shared) in a NitroUI view. The compact variant presents a popover from the view controller this
// host is contained in.

import NitroLayout
import NitroModules
import NitroUIRenderer
import SwiftUI
import UIKit

final class HybridNativeDatePicker: HybridNativeDatePickerSpec {
  typealias AllowedChildrenType = Never

  let view = NitroControlHost<DatePickerContent>(model: DatePickerModel())
  let layoutNode = LayoutNode()
  var parentReference: (any HybridViewSpec)?
  var gestureRecognizers: [any HybridGestureRecognizerSpec] = []
  private var measureContext: NitroControlMeasure?
  private let popover: NitroUiDatePickerPresentation
  private var isDirty = true

  override init() throws {
    let host = view
    popover = NitroUiDatePickerPresentation(
      model: host.model,
      anchor: host,
      presenterProvider: { [weak host] in host?.containingViewController }
    )
    try super.init()
    host.sizing = .intrinsic
    // The popover is presented from the view controller this host is contained in.
    host.needsContainment = true
    measureContext = NitroControlMeasure(node: layoutNode) { width, widthMode, height, heightMode in
      host.measure(width: width, widthMode: widthMode, height: height, heightMode: heightMode)
    }
    let node = layoutNode.ref
    host.markLayoutDirty = { NLMarkDirty(node) }
    host.model.presentationHandler = { [weak popover] next in
      next ? popover?.present() : popover?.dismiss()
    }
    // A picker taken off screen keeps no popover open.
    host.onWindowChange = { [weak host] inWindow in
      if !inWindow { host?.model.setPresented(false) }
    }
  }

  private var model: DatePickerModel { view.model }

  var valueMillis: Double? {
    get { model.state.js.map { DatePickerModel.clamp($0, minimum: model.minimum, maximum: model.maximum) } }
    set { model.state.js = newValue }
  }

  var defaultValueMillis: Double {
    get { model.defaultValueMillis }
    set { model.defaultValueMillis = newValue }
  }

  var mostRecentEventCount: Double {
    get { Double(model.state.jsEvents) }
    set { model.state.jsEvents = Int(newValue) }
  }

  var mode: String {
    get { model.mode }
    set {
      guard newValue != model.mode else { return }
      model.mode = newValue
      view.noteSizeMayHaveChanged()
      isDirty = true
    }
  }

  var variant: String {
    get { model.variant }
    set {
      guard newValue != model.variant else { return }
      model.variant = newValue
      view.sizing = newValue == "compact" ? .intrinsic : .fillWidth
      view.noteSizeMayHaveChanged()
      isDirty = true
    }
  }

  var minimumMillis: Double? {
    get { model.minimum }
    set {
      guard newValue != model.minimum else { return }
      model.minimum = newValue
      isDirty = true
    }
  }

  var maximumMillis: Double? {
    get { model.maximum }
    set {
      guard newValue != model.maximum else { return }
      model.maximum = newValue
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
    let minimum = model.minimum
    let maximum = model.maximum
    let shownBefore = model.state.displayed
    if let js = model.state.js {
      let clamped = DatePickerModel.clamp(js, minimum: minimum, maximum: maximum)
      if clamped != js { model.state.js = clamped }
    }
    if model.state.js == nil, !model.didApplyDefault {
      model.didApplyDefault = true
      let seeded = DatePickerModel.clamp(model.defaultValueMillis, minimum: minimum, maximum: maximum)
      if seeded != model.state.displayed {
        model.state.displayed = seeded
        isDirty = true
      }
    }
    if model.state.reconcile() {
      isDirty = true
    }
    let shown = DatePickerModel.clamp(model.state.displayed, minimum: minimum, maximum: maximum)
    if shown != model.state.displayed {
      model.state.displayed = shown
      isDirty = true
    }
    // The compact field shows the date as text, so another date can be another width.
    if model.state.displayed != shownBefore {
      view.noteSizeMayHaveChanged()
    }
    guard isDirty else { return }
    isDirty = false
    view.commit()
  }
}
