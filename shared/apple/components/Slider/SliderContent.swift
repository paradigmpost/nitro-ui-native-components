// The Slider's model and SwiftUI content, shared by the React Native and NitroUI hosts.

import Combine
import SwiftUI
import UIKit

/// `CADisplayLink` retains its target, so the target is this proxy, which holds the pump
/// weakly: a link that outlived its control must not keep the model and the view alive.
private final class NitroUiFrameProxy: NSObject {
  private weak var pump: NitroUiFramePump?

  init(_ pump: NitroUiFramePump) {
    self.pump = pump
  }

  @objc func tick() {
    pump?.deliverFrame()
  }
}

/// Emits at most one `onValueChange` per display frame: touches sample faster than the
/// display draws, and every event is a JS call, a render and a props commit. The link exists
/// only while a drag is in flight.
///
/// It is scheduled for `.common` run loop modes: during a drag the run loop is in
/// `UITrackingRunLoopMode`, where a `.default` link does not fire.
private final class NitroUiFramePump {
  var onFrame: (() -> Void)?

  private var link: CADisplayLink?
  private var proxy: NitroUiFrameProxy?
  /// Whether the link is scheduled, copied behind a lock so it can be read off the main
  /// thread; `link` itself is main-thread-only.
  private var armed = false
  private let armedLock = NSLock()

  func start() {
    guard link == nil else { return }
    let proxy = NitroUiFrameProxy(self)
    let link = CADisplayLink(target: proxy, selector: #selector(NitroUiFrameProxy.tick))
    link.add(to: .main, forMode: .common)
    self.proxy = proxy
    self.link = link
    setArmed(true)
  }

  /// Whether a display link is scheduled for this control. The link is kept for the whole
  /// drag rather than armed per sample.
  var isArmed: Bool {
    armedLock.lock()
    defer { armedLock.unlock() }
    return armed
  }

  func stop() {
    link?.invalidate()
    link = nil
    proxy = nil
    setArmed(false)
  }

  fileprivate func deliverFrame() {
    onFrame?()
  }

  private func setArmed(_ value: Bool) {
    armedLock.lock()
    defer { armedLock.unlock() }
    armed = value
  }

  deinit {
    // The link retains the proxy, not the pump, so this can run while a link is still
    // ticking.
    link?.invalidate()
  }
}

final class SliderModel: NitroUiModel {
  var state = NitroUiControlledValue<Double>(displayed: 0)
  var minimumValue = 0.0
  var maximumValue = 1.0
  var step = 0.0
  var defaultValue: Double?
  var didApplyDefault = false
  var disabled = false
  var tint: UIColor?
  var testID: String?
  var accessibilityLabel: String?
  /// What VoiceOver reads as this control's value: the number itself, not a percentage,
  /// because the range is in the app's units. An integer drops its decimal point.
  var accessibilityValueText: String {
    let value = state.displayed
    if value.isFinite, value == value.rounded(), abs(value) < 1e15 {
      return String(Int(value))
    }
    return String(value)
  }
  /// The element UIKit vends to a screen reader for this control. Weak: the view owns both
  /// the element and this model.
  weak var a11yElement: NitroUiSliderAccessibilityElement?

  /// `UIAccessibilityElement` stores its label, value and traits rather than asking for
  /// them, so they are pushed whenever one changes.
  func refreshAccessibility() {
    a11yElement?.refresh()
  }
  /// The size configuration React sent. Nothing native reads it.
  var sizingKey = ""
  var onChange: ((Double, Double) -> Void)?
  var onSlidingStart: ((Double, Double) -> Void)?
  var onSlidingComplete: ((Double, Double) -> Void)?

  // The un-emitted drag sample is `state.unreported`, so a React write cannot overtake a
  // value JS has not been told about. The `Binding` reads `state.displayed`, which a drag
  // writes at sample time, so a re-render mid-drag cannot show an older value.

  var dragging = false

  /// Bumped whenever an in-flight drag is abandoned, so work queued for that drag (a test
  /// drag's delayed moves) can recognise itself and stop.
  private(set) var dragGeneration = 0

  private let pump = NitroUiFramePump()
  /// What the last accessibility step probe did, as one line. The probe runs on main and a
  /// Nitro method may not block for main, so the result is stored here for JS to read.
  private var a11yStepReport = ""
  /// Numbers the reports. Same lock.
  private var a11yStepCount = 0
  private let a11yStepReportLock = NSLock()

  override init() {
    super.init()
    pump.onFrame = { [weak self] in
      self?.deliverUnreported()
    }
  }
}

// MARK: - Drag

extension SliderModel {
  func quantize(_ raw: Double) -> Double {
    return NitroUiSliderValue.quantize(raw: raw, minimum: minimumValue, maximum: maximumValue, step: step)
  }

  /// The range to hand the platform control. Always valid: a `ClosedRange` with inverted
  /// bounds traps at runtime, and a `maximumValue` below `minimumValue` is app data.
  var trackBounds: ClosedRange<Double> {
    guard minimumValue.isFinite, maximumValue.isFinite else {
      return 0...1
    }
    if maximumValue > minimumValue {
      return minimumValue...maximumValue
    }
    return Swift.min(minimumValue, maximumValue)...Swift.max(minimumValue, maximumValue)
  }

  /// Whether the platform control can draw this range's steps itself. Only when the range
  /// ends on a step: SwiftUI's `step:` stops at `minimum + n * step`, so otherwise the
  /// maximum would be unreachable. Other ranges stay continuous and are quantised here.
  var isStepped: Bool {
    guard let division = NitroUiSliderValue.division(minimum: minimumValue, maximum: maximumValue, step: step) else {
      return false
    }
    return division.endsOnStep && division.wholeSteps >= 1
  }

  /// A drag began. Idempotent: SwiftUI's `onEditingChanged(true)` and the first `Binding`
  /// write have no defined order.
  func beginDrag() {
    guard !dragging else { return }
    dragging = true
    pump.start()
    onSlidingStart?(state.displayed, Double(state.nativeEvents))
  }

  /// The finger moved: display at once, emit on the next frame. The quantised value is
  /// written now, so the thumb has no latency and a re-render reads the same value back.
  func drag(to raw: Double) {
    if !dragging {
      beginDrag()
    }
    state.displayed = quantize(raw)
    state.unreported = state.displayed
    refreshAccessibility()
    pump.start()
  }

  /// The finger lifted; the final value always reaches JS. Idempotent: only a drag that
  /// started may end, because SwiftUI's `onEditingChanged(false)` has no defined order with
  /// the `Binding` writes and may arrive more than once.
  func endDrag() {
    guard dragging else {
      return
    }
    deliverUnreported()
    dragging = false
    pump.stop()
    onSlidingComplete?(state.displayed, Double(state.nativeEvents))
  }

  /// Abandons an in-flight drag without reporting it: the view is being recycled or dropped,
  /// and its callbacks belong to the previous owner.
  func cancelDrag() {
    state.unreported = nil
    dragging = false
    pump.stop()
    dragGeneration += 1
    refreshAccessibility()
  }

  /// The next legal value above (or below) the one on screen.
  func stepped(from value: Double, up: Bool) -> Double {
    return NitroUiSliderValue.stepped(
      from: value,
      up: up,
      minimum: minimumValue,
      maximum: maximumValue,
      step: step
    )
  }

  /// A screen reader asked for the next value up or down. Emits one gesture's worth of
  /// callbacks (start, one change, complete), opened and closed here because SwiftUI does
  /// not wrap such a `Binding` write in an `onEditingChanged` pair.
  ///
  /// At a bound nothing is emitted. While a finger is on the track this is a sample of that
  /// drag, so the drag is not ended here.
  func accessibilityStep(up: Bool) {
    guard !disabled else { return }
    let from = state.displayed
    let to = stepped(from: from, up: up)
    guard to != from else { return }
    if dragging {
      drag(to: to)
      return
    }
    beginDrag()
    drag(to: to)
    endDrag()
  }

  /// Whether the frame pump is alive. Readable from any thread.
  var isFramePumpArmed: Bool {
    return pump.isArmed
  }

  /// What the last a11y step probe did. Readable from any thread.
  var accessibilityStepReport: String {
    a11yStepReportLock.lock()
    defer { a11yStepReportLock.unlock() }
    return a11yStepReport
  }

  func noteAccessibilityStepReport(_ report: String) {
    nitroUiAssertMainThread()
    a11yStepReportLock.lock()
    defer { a11yStepReportLock.unlock() }
    a11yStepCount += 1
    // The number makes every report a new string, so a test can tell a step that changed
    // nothing from a probe that has not run yet.
    a11yStepReport = "#\(a11yStepCount) \(report)"
  }

  /// The frame tick: one event for everything the finger did since the last one.
  private func deliverUnreported() {
    guard let value = state.unreported else { return }
    state.unreported = nil
    refreshAccessibility()
    // Invalidate once per frame, with the emit, not once per touch sample.
    objectWillChange.send()
    // Exactly once per emitted event: JS echoes the count back, and an increment nobody
    // emitted would leave the handshake permanently behind.
    let eventCount = state.user(value)
    onChange?(value, Double(eventCount))
  }
}

struct SliderContent: NitroUIContent {
  @ObservedObject private var model: SliderModel

  init(model: SliderModel) {
    self.model = model
  }

  var body: some View {
    let value = Binding<Double>(
      get: { model.state.displayed },
      set: { requested in model.drag(to: requested) }
    )
    let bounds = model.trackBounds
    let editing: (Bool) -> Void = { editing in
      if editing {
        model.beginDrag()
      } else {
        model.endDrag()
      }
    }

    // Two different view types, so switching between them rebuilds the slider. The condition
    // reads only min/max/step, so nothing else can flip it.
    Group {
      if model.isStepped {
        Slider(value: value, in: bounds, step: model.step, onEditingChanged: editing)
      } else {
        Slider(value: value, in: bounds, onEditingChanged: editing)
      }
    }
    .disabled(model.disabled)
    .modifier(OptionalTint(color: model.tint))
    // The authoritative accessibility element is `NitroUiSliderAccessibilityElement`, vended
    // by the view; these modifiers say the same thing to SwiftUI. Hiding the children leaves
    // no element that can write the `Binding` directly, which would open a drag with no end.
    // The adjust action steps on this Slider's own grid: SwiftUI's increment is a fraction
    // of the range, which on a range that does not end on a step quantises back to where it
    // started.
    .accessibilityElement(children: .ignore)
    .accessibilityValue(Text(model.accessibilityValueText))
    .accessibilityAdjustableAction { direction in
      model.accessibilityStep(up: direction == .increment)
    }
    .modifier(OptionalAccessibility(label: model.accessibilityLabel))
  }
}

/// `.tint()` has no "unset" form, so it is applied only when a colour is set.
private struct OptionalTint: ViewModifier {
  let color: UIColor?

  func body(content: Content) -> some View {
    if let color {
      content.tint(Color(color))
    } else {
      content
    }
  }
}

/// An empty `accessibilityLabel(_:)` would silence the Slider's own label, so it is applied
/// only when set. VoiceOver reads the label from `NitroUiSliderAccessibilityElement`; this
/// one is what SwiftUI's own traversal would use.
private struct OptionalAccessibility: ViewModifier {
  let label: String?

  func body(content: Content) -> some View {
    if let label {
      content.accessibilityLabel(label)
    } else {
      content
    }
  }
}

/// The hosted element a screen reader would adjust, or nil. Breadth-first over subviews and
/// `accessibilityElements`: SwiftUI vends its elements there, not as subviews.
///
/// Matched by the `.adjustable` trait, not `responds(to:)`: `accessibilityIncrement` is an
/// `NSObject` category method, so every node responds to it. `dump` collects what was
/// walked, for the failure report.

/// The accessibility element this control answers a screen reader with, vended through the
/// component view's `accessibilityElements`.
///
/// A SwiftUI hosting view reports no accessibility elements unless an accessibility client
/// is attached, so an element built from `.accessibility*` modifiers cannot be found or
/// tested in-process. Vending it here also makes it the only focus stop (UIKit does not
/// descend into a view that vends its own elements) and makes increments step on this
/// Slider's own grid rather than by a fraction of the range.
final class NitroUiSliderAccessibilityElement: UIAccessibilityElement {
  private weak var model: SliderModel?
  private weak var anchor: UIView?

  init(model: SliderModel, anchor: UIView) {
    self.model = model
    super.init(accessibilityContainer: anchor)
    self.anchor = anchor
    refresh()
  }

  /// In screen coordinates, computed rather than stored so the element follows the control.
  override var accessibilityFrame: CGRect {
    get {
      guard let anchor, let window = anchor.window else { return .zero }
      return anchor.convert(anchor.bounds, to: window)
    }
    set {}
  }

  /// `UIAccessibilityElement` stores these three, so the model calls this when they change.
  func refresh() {
    guard let model else { return }
    accessibilityLabel = model.accessibilityLabel
    accessibilityValue = model.accessibilityValueText
    accessibilityTraits = model.disabled ? [.adjustable, .notEnabled] : .adjustable
  }

  /// VoiceOver's swipe-up on the focused control.
  override func accessibilityIncrement() {
    model?.accessibilityStep(up: true)
  }

  /// VoiceOver's swipe-down on the focused control.
  override func accessibilityDecrement() {
    model?.accessibilityStep(up: false)
  }
}
