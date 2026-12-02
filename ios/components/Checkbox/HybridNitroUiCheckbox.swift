// The Checkbox component. iOS has no checkbox (`CheckboxToggleStyle` is unavailable there), so this
// is SwiftUI's `Toggle` with a style that draws Apple's checklist glyph, or the system switch for
// `iosStyle='switch'`.

import NitroModules
import SwiftUI
import UIKit
// The model and content are in `shared/apple/components/Checkbox/CheckboxContent.swift`.

final class HybridNitroUiCheckbox: HybridNitroUiCheckboxSpec, RecyclableView {
  private let host: NitroSwiftUIHost<CheckboxContent>

  /// This component's name in the sizing engine. Must match `HybridNitroUiCheckboxComponentName` in
  /// the generated C++ and `getName()` in the generated Kotlin.
  private static let sizingComponentName = "NitroUiCheckbox"

  /// The size to lay a Checkbox out with before anything has been measured, in points: the default
  /// configuration's box (no label, `'circle'` style). One number for every configuration, because
  /// the engine keys fallbacks by component alone.
  private static let declaresFallback: Bool = {
    NitroUiSizing.setFallback(sizingComponentName, 26.0, 26.0, NitroUiSizingPolicy.intrinsic.rawValue)
    return true
  }()

  /// Hand this control's declared size to the sizing engine, once per process. Called at startup,
  /// because Fabric measures a shadow node before it creates the view; `init` calls it again as a
  /// backstop.
  static func declareFallback() {
    _ = Self.declaresFallback
  }

  override init() throws {
    host = NitroSwiftUIHost(model: CheckboxModel())
    try super.init()
    // A checkbox presents nothing, so it needs no view-controller containment.
    host.needsContainment = false
    host.wantsContentSize = true
    host.sizingPolicy = .intrinsic
    Self.declareFallback()
  }

  var view: NitroSwiftUIHost<CheckboxContent> {
    return host
  }

  private var model: CheckboxModel {
    return host.model
  }

  // MARK: - Props
  // Setters only store and mark dirty; everything is applied in `afterUpdate()`.

  var checked: Variant_Bool_NullType {
    get {
      guard let js = model.state.js else { return .second(.null) }
      return .first(js)
    }
    set {
      // Not visual on its own: `displayed` follows only once the event count says JS has caught up
      // (see `afterUpdate()`).
      model.state.js = newValue.asType(Bool.self)
    }
  }

  var defaultChecked: Variant_Bool_NullType {
    get {
      guard let value = model.defaultChecked else { return .second(.null) }
      return .first(value)
    }
    set {
      model.defaultChecked = newValue.asType(Bool.self)
      guard model.state.js == nil, !model.didApplyDefault, let seed = model.defaultChecked else {
        return
      }
      model.didApplyDefault = true
      guard seed != model.state.displayed else { return }
      model.state.displayed = seed
      host.markDirty()
    }
  }

  /// Stored for every style but drawn only by the two glyph styles. It does not ask for a new
  /// measure: the dash, the check mark and the empty box share one symbol box.
  var indeterminate: Variant_Bool_NullType {
    get { .first(model.indeterminate) }
    set {
      let next = newValue.asType(Bool.self) ?? false
      guard next != model.indeterminate else { return }
      model.indeterminate = next
      host.markDirty()
    }
  }

  /// Each style is a different box, so this prop repaints and asks for a new measure.
  var iosStyle: String {
    get { model.iosStyle.rawValue }
    set {
      let next = NitroUiCheckboxStyle.resolve(newValue)
      guard next != model.iosStyle else { return }
      model.iosStyle = next
      host.markDirty()
      host.noteContentSizeMayHaveChanged()
    }
  }

  var mostRecentEventCount: Double {
    get { Double(model.state.jsEvents) }
    set { model.state.jsEvents = Int(newValue) }
  }

  var label: Variant_NullType_String {
    get { model.label.map { .second($0) } ?? .first(.null) }
    set {
      let next = newValue.asType(String.self)
      guard next != model.label else { return }
      model.label = next
      host.markDirty()
      // A different string is a different width, and no bounds or trait change will say so.
      host.noteContentSizeMayHaveChanged()
    }
  }

  var disabled: Bool {
    get { model.disabled }
    set {
      guard newValue != model.disabled else { return }
      model.disabled = newValue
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
      // Nothing to apply: `RCTViewComponentView` already sets `testID` as the component view's
      // `accessibilityIdentifier`. It is in the spec because Android needs it.
      model.testID = newValue.asType(String.self)
    }
  }

  var accessibilityLabel: Variant_NullType_String {
    get { model.accessibilityLabel.map { .second($0) } ?? .first(.null) }
    set {
      // Rendered, so it needs a commit: the name is on the SwiftUI element.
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
      // A new configuration may measure the same size as the old one, and the host must not dedupe
      // that report away.
      host.noteSizingKeyChanged()
    }
  }

  var nuiSizingId: Double {
    get { Double(host.sizingInstanceId) }
    set { host.sizingInstanceId = Int64(newValue) }
  }

  private var onCheckedChangeCallback: (any Callback<(Bool, Double), Void>)?
  var onCheckedChange: (any Callback<(Bool, Double), Void>)? {
    get { onCheckedChangeCallback }
    set {
      onCheckedChangeCallback = newValue
      model.onChange = nitroUiFunction(newValue)
    }
  }

  // MARK: - Lifecycle

  func afterUpdate() {
    // The event-count handshake decides whether React's `checked` wins over what the user just did,
    // including a change JS rejected.
    if model.state.reconcile() {
      host.markDirty()
    }
    host.commit()
  }

  func prepareForRecycle() {
    model.state = NitroUiControlledValue<Bool>(displayed: false)
    model.defaultChecked = nil
    model.didApplyDefault = false
    model.indeterminate = false
    model.iosStyle = .circle
    model.label = nil
    model.disabled = false
    model.tint = nil
    model.testID = nil
    model.accessibilityLabel = nil
    model.sizingKey = ""
    model.onChange = nil
    model.clearReports()
    host.prepareForRecycle()
  }

  func onDropView() {
    model.onChange = nil
    host.drop()
  }

  // MARK: - Methods

  /// The size SwiftUI wants for this Toggle, from the host's cache. Can be called from the JS
  /// thread, so it must not measure SwiftUI, which is main-thread only.
  func measureContent() throws -> NitroUiCheckboxSize {
    guard let size = host.contentSize else {
      return NitroUiCheckboxSize(width: 0, height: 0)
    }
    return NitroUiCheckboxSize(width: Double(size.width), height: Double(size.height))
  }

  /// Toggle through the tap's path, on the main thread. Returns at once.
  func nuiTestToggle() {
    DispatchQueue.main.async { [host] in
      host.model.press()
    }
  }

  /// Records `unavailable`: a SwiftUI hosting view answers `accessibilityElements == []` to
  /// anything that is not an accessibility client, so there is nothing to read in-process.
  func nuiTestProbeAccessibility() {
    DispatchQueue.main.async { [host] in
      host.model.recordMerged("unavailable")
      host.model.recordAccessibility("unavailable")
    }
  }

  func nuiTestStateReport() throws -> String {
    // The host's lifetime counters are appended: a mount that reports `recycles>=1` is a view the
    // recycle pool handed back.
    return model.stateReport()
      + ";drops=\(host.lifetimeDrops);recycles=\(host.lifetimeRecycles)"
  }
}
