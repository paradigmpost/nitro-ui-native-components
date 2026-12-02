// The Picker component: SwiftUI's `Picker` with `.pickerStyle(.menu)` or `.wheel`. A menu is
// as wide as its title and a wheel as wide as its box, so the variant picks the sizing policy.

import NitroModules
import SwiftUI
import UIKit
// The model and content are in `shared/apple/components/Picker/PickerContent.swift`.

final class HybridNitroUiPicker: HybridNitroUiPickerSpec, RecyclableView {
  private let host: NitroSwiftUIHost<PickerContent>

  /// Must match the component name in the generated C++ and Kotlin.
  private static let sizingComponentName = "NitroUiPicker"

  private static let declaresFallback: Bool = {
    NitroUiSizing.setFallback(sizingComponentName, fallbackSize.width, fallbackSize.height, NitroUiSizingPolicy.intrinsic.rawValue)
    return true
  }()

  /// Registers the fallback once per process. Called at startup, because Fabric measures a
  /// shadow node before it creates any view; `init` calls it as a backstop.
  static func declareFallback() {
    _ = Self.declaresFallback
  }

  /// In points. The menu variant's size for short titles, with the height rounded up: a
  /// fallback smaller than the control makes SwiftUI paint outside its box. A wheel takes
  /// its width from its box.
  private static let fallbackSize = (width: 72.0, height: 35.0)

  override init() throws {
    host = NitroSwiftUIHost(model: PickerModel())
    try super.init()
    host.wantsContentSize = true
    host.sizingPolicy = .intrinsic
    // A `.menu` Picker shows a popup, and a hosting controller that is nobody's child has no
    // view controller to present it from.
    host.needsContainment = true
    model.holdSizeReports = { [weak host] in host?.holdSizingReports() }
    Self.declareFallback()
  }

  var view: NitroSwiftUIHost<PickerContent> {
    return host
  }

  // MARK: - Props
  // Setters only store and mark dirty; everything is applied in `afterUpdate()`.

  var options: [String] {
    get { model.options }
    set {
      guard newValue != model.options else { return }
      model.options = newValue
      host.markDirty()
      // The titles decide the menu's width, and no bounds or trait change follows to trigger
      // a new measure.
      host.noteContentSizeMayHaveChanged()
    }
  }

  var selectedIndex: Variant_NullType_Double {
    get {
      guard let js = model.state.js else { return .first(.null) }
      // The normalised index, not the number React sent.
      return .second(PickerModel.clamp(js, to: model.options.count))
    }
    set {
      // Not visual on its own: `afterUpdate()` normalises it against `options`, which can be
      // in this same batch, and shows it once the event count says JS has caught up.
      model.state.js = newValue.asType(Double.self)
    }
  }

  var defaultSelectedIndex: Double {
    get { model.defaultSelectedIndex }
    set {
      // Stored raw: `options`, which it is normalised against, may arrive after it.
      model.defaultSelectedIndex = newValue
    }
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
      // The variant changes the sizing policy as well as the size.
      host.sizingPolicy = PickerModel.isWheel(next) ? .fillWidth : .intrinsic
      host.markDirty()
      host.noteContentSizeMayHaveChanged()
    }
  }

  var label: Variant_NullType_String {
    get { model.label.map { .second($0) } ?? .first(.null) }
    set {
      let next = newValue.asType(String.self)
      guard next != model.label else { return }
      model.label = next
      host.markDirty()
      // No iOS style draws the label: the sizing key, which carries it, is what
      // decides the control's box.
      host.noteContentSizeMayHaveChanged()
    }
  }

  var disabled: Bool {
    get { model.disabled }
    set {
      guard newValue != model.disabled else { return }
      model.disabled = newValue
      // Repaints only: a disabled control is the same size.
      host.markDirty()
    }
  }

  var tintColor: Variant_NullType_Double {
    get {
      guard let tint = model.tint else { return .first(.null) }
      return .second(tint.nitroUiARGBValue)
    }
    set {
      let next = newValue.asType(Double.self).flatMap(UIColor.init(nitroUiARGB:))
      guard next != model.tint else { return }
      model.tint = next
      host.markDirty()
    }
  }

  var testID: Variant_NullType_String {
    get { model.testID.map { .second($0) } ?? .first(.null) }
    set {
      // Nothing to apply: React Native already puts `testID` on the component view as
      // `accessibilityIdentifier`.
      model.testID = newValue.asType(String.self)
    }
  }

  var accessibilityLabel: Variant_NullType_String {
    get {
      guard let label = model.accessibilityLabel else { return .first(.null) }
      return .second(label)
    }
    set {
      // The label is on the hosted element, so it needs a commit to reach VoiceOver.
      let next = newValue.asType(String.self)
      guard next != model.accessibilityLabel else { return }
      model.accessibilityLabel = next
      host.markDirty()
    }
  }

  var nuiPerfId: Variant_NullType_Double {
    get {
      guard host.perfInstanceId >= 0 else { return .first(.null) }
      return .second(Double(host.perfInstanceId))
    }
    set { host.perfInstanceId = newValue.asType(Double.self).map { Int32($0) } ?? nitroUiPerfNoInstance }
  }

  var nuiSizingKey: String {
    get { model.sizingKey }
    set {
      guard newValue != model.sizingKey else { return }
      model.sizingKey = newValue
      // A new key may measure exactly what the old one did, and the host would drop that
      // report as a duplicate. Guarded, because React re-sends an unchanged key every render.
      host.noteSizingKeyChanged()
    }
  }

  var nuiSizingId: Double {
    get { Double(host.sizingInstanceId) }
    set { host.sizingInstanceId = Int64(newValue) }
  }

  private var onValueChangeCallback: (any Callback<(Double, Double), Void>)?
  var onValueChange: (any Callback<(Double, Double), Void>)? {
    get { onValueChangeCallback }
    set {
      onValueChangeCallback = newValue
      model.onChange = nitroUiFunction(newValue)
    }
  }

  // MARK: - Lifecycle

  func afterUpdate() {
    let optionCount = model.options.count
    // The index as the previous batch left it, to tell at the end whether the shown title
    // moved.
    let beforeShown = model.state.displayed
    // `options`, `selectedIndex` and `defaultSelectedIndex` can land in one batch in any
    // order, so nothing is interpreted until the batch is complete.
    if let js = model.state.js {
      let clamped = PickerModel.clamp(js, to: optionCount)
      if clamped != js { model.state.js = clamped }
    }
    if model.state.js == nil, !model.didApplyDefault, optionCount > 0 {
      model.didApplyDefault = true
      let seeded = PickerModel.clamp(model.defaultSelectedIndex, to: optionCount)
      if seeded != model.state.displayed {
        model.state.displayed = seeded
        host.markDirty()
      }
    }
    // The event counts decide whether React's index wins over what the user just chose.
    if model.state.reconcile() {
      host.markDirty()
    }
    // A choice list that shrank can leave the shown index past the end.
    let shown = PickerModel.clamp(model.state.displayed, to: optionCount)
    if shown != model.state.displayed {
      model.state.displayed = shown
      host.markDirty()
    }

    // The hold a pick arms releases only to a batch that has seen it: an earlier batch's key
    // predates the pick and would file one title's width under another's. The stamp clears with
    // the hold, so a batch that has not caught up leaves both for the next.
    let stamped = model.pickStamp
    if stamped == nil || model.state.jsEvents >= model.state.nativeEvents {
      model.pickStamp = nil
      host.releaseSizingReports(heldSizeBelongsToBatch: model.pickIsStillShown(stamped))
    }
    // A menu shows one title, so any move of the shown index can change the width. Flagged
    // before `commit()`, the only place the measure may run: measuring here would answer for
    // content that has not been drawn yet.
    if shown != beforeShown {
      host.noteContentSizeMayHaveChanged()
    }
    host.commit()
  }

  func prepareForRecycle() {
    model.options = []
    model.state = NitroUiControlledValue<Double>(displayed: 0)
    model.defaultSelectedIndex = 0
    model.didApplyDefault = false
    model.variant = "menu"
    model.label = nil
    model.disabled = false
    model.tint = nil
    model.testID = nil
    model.accessibilityLabel = nil
    model.sizingKey = ""
    model.onChange = nil
    model.pickStamp = nil
    // The policy is per-host state, not model state: a recycled host that stayed
    // `fillWidth` would answer a menu's next measure with the box's width.
    host.sizingPolicy = .intrinsic
    host.prepareForRecycle()
  }

  func onDropView() {
    model.onChange = nil
    host.drop()
  }

  // MARK: - Methods

  /// Reads the host's cache: this can be called from JS, and SwiftUI may only be measured
  /// on main.
  func measureContent() throws -> NitroUiPickerSize {
    guard let size = host.contentSize else {
      return NitroUiPickerSize(width: 0, height: 0)
    }
    return NitroUiPickerSize(width: Double(size.width), height: Double(size.height))
  }

  /// Test-only: picks the row for `index` through the same path as a real pick, on main.
  func nuiTestSelect(index: Double) throws {
    let model = host.model
    let run = { model.applyUserSelection(index) }
    if Thread.isMainThread {
      run()
    } else {
      DispatchQueue.main.async { run() }
    }
  }

  /// Test-only. A SwiftUI `Picker` hands its menu to the system's presentation, so there is
  /// no popup to measure: every field answers `-1` ("not measurable here").
  func nuiTestMenuReport() throws -> String {
    return
      "expanded=-1;live=-1;anchor=-1,-1,-1,-1;windows=-1;opens=-1;menu=-1,-1,-1,-1;rows=-1;drawn=-1"
  }

  private var model: PickerModel {
    return host.model
  }
}
