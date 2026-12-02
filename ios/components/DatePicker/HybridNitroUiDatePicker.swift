// The DatePicker component: SwiftUI's `DatePicker`. The `compact` variant is a field that
// opens a popover presented through UIKit, so its host needs view-controller containment.

import NitroModules
import SwiftUI
import UIKit
// The model and content are in `shared/apple/components/DatePicker/DatePickerContent.swift`.

final class HybridNitroUiDatePicker: HybridNitroUiDatePickerSpec, RecyclableView {
  private let host: NitroSwiftUIHost<DatePickerContent>
  private let popover: NitroUiDatePickerPresentation

  /// Must match the component name in the generated C++ and Kotlin.
  private static let sizingComponentName = "NitroUiDatePicker"

  private static let declaresFallback: Bool = {
    NitroUiSizing.setFallback(sizingComponentName, fallbackSize.width, fallbackSize.height, NitroUiSizingPolicy.intrinsic.rawValue)
    return true
  }()

  /// Registers the fallback once per process. Called at startup, because Fabric measures a
  /// shadow node before it creates any view; `init` calls it as a backstop.
  static func declareFallback() {
    _ = Self.declaresFallback
  }

  /// In points. The engine keeps one fallback per component, so this is the most common
  /// configuration: a `compact` `date` field in `en_US` at the default text size. The width
  /// varies with the locale; the height does not.
  private static let fallbackSize = (width: 107.0, height: 36.33)

  override init() throws {
    let host = NitroSwiftUIHost<DatePickerContent>(model: DatePickerModel())
    let model = host.model
    popover = NitroUiDatePickerPresentation(
      model: model,
      anchor: host,
      presenterProvider: { [weak host] in host?.containingViewController }
    )
    self.host = host
    try super.init()
    host.wantsContentSize = true
    // `compact`, the default, is intrinsic; the `variant` setter changes the policy for the
    // other two.
    host.sizingPolicy = .intrinsic
    // `compact` presents a popover, and a presentation needs a view controller to present
    // from.
    host.needsContainment = true
    // Weak: the popover keeps the model alive through its SwiftUI content, and the model
    // must not own what it presents.
    model.presentationHandler = { [weak popover] next in
      next ? popover?.present() : popover?.dismiss()
    }
    Self.declareFallback()
  }

  var view: NitroSwiftUIHost<DatePickerContent> {
    return host
  }

  // MARK: - Props
  // Setters only store and mark dirty; everything is applied in `afterUpdate()`.

  var valueMillis: Variant_NullType_Double {
    get {
      guard let js = model.state.js else { return .first(.null) }
      // The clamped instant, not the number React sent.
      return .second(DatePickerModel.clamp(js, minimum: model.minimum, maximum: model.maximum))
    }
    set {
      // Not visual on its own: `afterUpdate()` clamps it against the bounds, which can be in
      // this same batch, and shows it once the event count says JS has caught up.
      model.state.js = newValue.asType(Double.self)
    }
  }

  var defaultValueMillis: Double {
    get { model.defaultValueMillis }
    set {
      // Stored raw: it has to be clamped against bounds that may arrive after it.
      model.defaultValueMillis = newValue
    }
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
      host.markDirty()
      // The mode changes the control's size, and no bounds or trait change follows to
      // trigger a new measure.
      host.noteContentSizeMayHaveChanged()
    }
  }

  var variant: String {
    get { model.variant }
    set {
      guard newValue != model.variant else { return }
      model.variant = newValue
      host.markDirty()
      // The variant changes both the size and how it is decided.
      host.sizingPolicy = newValue == "compact" ? .intrinsic : .fillWidth
      host.noteContentSizeMayHaveChanged()
    }
  }

  var minimumMillis: Variant_NullType_Double {
    get {
      guard let minimum = model.minimum else { return .first(.null) }
      return .second(minimum)
    }
    set {
      let next = newValue.asType(Double.self)
      guard next != model.minimum else { return }
      model.minimum = next
      // Can move the displayed instant, which `afterUpdate()` applies. Not a size change.
      host.markDirty()
    }
  }

  var maximumMillis: Variant_NullType_Double {
    get {
      guard let maximum = model.maximum else { return .first(.null) }
      return .second(maximum)
    }
    set {
      let next = newValue.asType(Double.self)
      guard next != model.maximum else { return }
      model.maximum = next
      host.markDirty()
    }
  }

  var disabled: Bool {
    get { model.disabled }
    set {
      guard newValue != model.disabled else { return }
      model.disabled = newValue
      // Repaints only: a disabled picker is the same size.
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
      // The label is on the hosted element and the `DatePicker`'s title, so it needs a
      // commit to reach VoiceOver.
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
    let minimum = model.minimum
    let maximum = model.maximum
    // The value, the default and the bounds can land in one batch in any order, so nothing
    // is interpreted until the batch is complete.
    if let js = model.state.js {
      let clamped = DatePickerModel.clamp(js, minimum: minimum, maximum: maximum)
      if clamped != js { model.state.js = clamped }
    }
    if model.state.js == nil, !model.didApplyDefault {
      model.didApplyDefault = true
      let seeded = DatePickerModel.clamp(model.defaultValueMillis, minimum: minimum, maximum: maximum)
      if seeded != model.state.displayed {
        model.state.displayed = seeded
        host.markDirty()
      }
    }
    // The event counts decide whether React's instant wins over what the user just picked.
    if model.state.reconcile() {
      host.markDirty()
    }
    // Bounds that arrived after the displayed instant can leave it outside them.
    let shown = DatePickerModel.clamp(model.state.displayed, minimum: minimum, maximum: maximum)
    if shown != model.state.displayed {
      model.state.displayed = shown
      host.markDirty()
    }
    // A batch can move the displayed instant without a rendered change, and the report must
    // not go stale.
    model.publishReport()
    host.commit()
  }

  func prepareForRecycle() {
    // First, before the value resets: an open popover belongs to the previous mount.
    model.setPresented(false)
    model.state = NitroUiControlledValue<Double>(displayed: 0)
    model.defaultValueMillis = 0
    model.didApplyDefault = false
    model.mode = "date"
    model.variant = "compact"
    model.minimum = nil
    model.maximum = nil
    model.clearBuiltBounds()
    model.disabled = false
    model.tint = nil
    model.testID = nil
    model.accessibilityLabel = nil
    model.sizingKey = ""
    model.onChange = nil
    // A recycled instance must not keep a `fillWidth` policy from an `inline` previous mount.
    host.sizingPolicy = .intrinsic
    model.publishReport()
    host.prepareForRecycle()
  }

  func onDropView() {
    model.onChange = nil
    // A presentation must not outlive the mount that opened it.
    model.setPresented(false)
    host.drop()
  }

  // MARK: - Methods

  /// Reads the host's cache: this can be called from JS, and SwiftUI may only be measured
  /// on main.
  func measureContent() throws -> NitroUiDatePickerSize {
    guard let size = host.contentSize else {
      return NitroUiDatePickerSize(width: 0, height: 0)
    }
    return NitroUiDatePickerSize(width: Double(size.width), height: Double(size.height))
  }

  /// Test-only: drives one selection through the same path as a user's.
  func nuiTestSelect(year: Double, month: Double, day: Double, hour: Double, minute: Double) throws {
    let run = { [weak self] in
      self?.performTestSelect(year: year, month: month, day: day, hour: hour, minute: minute)
    }
    if Thread.isMainThread {
      run()
    } else {
      DispatchQueue.main.async { run() }
    }
  }

  /// Test-only: opens the `compact` field's presentation through the same entry point as
  /// the press.
  func nuiTestPresent() throws {
    let run = { [weak self] in
      guard let self, !self.model.disabled, self.model.variant == "compact" else { return }
      self.model.setPresented(true)
    }
    if Thread.isMainThread {
      run()
    } else {
      DispatchQueue.main.async { run() }
    }
  }

  /// Safe from any thread.
  func nuiTestStateReport() throws -> String {
    return model.readReport()
  }

  /// Fields the current `mode` does not show keep the displayed value, as the platform
  /// control does: the graphical calendar writes the day and leaves the hour alone.
  private func performTestSelect(year: Double, month: Double, day: Double, hour: Double, minute: Double) {
    nitroUiAssertMainThread()
    let calendar = Calendar.current
    var components = calendar.dateComponents(
      [.year, .month, .day, .hour, .minute, .second],
      from: DatePickerModel.date(model.state.displayed)
    )
    if model.mode != "time" {
      if year.isFinite { components.year = Int(year.rounded(.down)) }
      if month.isFinite { components.month = min(12, max(1, Int(month.rounded(.down)))) }
      if day.isFinite {
        let requested = max(1, Int(day.rounded(.down)))
        // A day the target month does not have is clamped to its last day rather than
        // rolled into the next month.
        var probe = components
        probe.day = 1
        if let probeDate = calendar.date(from: probe),
          let daysInMonth = calendar.range(of: .day, in: .month, for: probeDate)?.count {
          components.day = min(requested, daysInMonth)
        } else {
          components.day = requested
        }
      }
    }
    if model.mode != "date" {
      if hour.isFinite { components.hour = min(23, max(0, Int(hour.rounded(.down)))) }
      if minute.isFinite { components.minute = min(59, max(0, Int(minute.rounded(.down)))) }
    }
    // Neither picker has seconds, so the displayed ones survive.
    guard let date = calendar.date(from: components) else { return }
    model.applyUserSelection(DatePickerModel.millis(date))
  }

  private var model: DatePickerModel {
    return host.model
  }
}
