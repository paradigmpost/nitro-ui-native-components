// The SegmentedControl's model and SwiftUI content, copied from react-native-nitro-ui (`shared/apple`).

import Combine
import SwiftUI
import UIKit

final class SegmentedControlModel: NitroUiModel {
  var options: [String] = []
  /// The selected index, behind the event-count handshake. A `Double` because it is stored raw as
  /// React sent it: `options` may arrive later in the same batch, so `afterUpdate()` normalises it
  /// against them.
  var state = NitroUiControlledValue<Double>(displayed: 0)
  /// Uncontrolled seed. Applied once, in `afterUpdate()`.
  var defaultSelectedIndex: Double = 0
  var didApplyDefault = false
  var disabled = false
  var tint: UIColor?
  var testID: String?
  var accessibilityLabel: String?
  /// The size configuration React sent. The sizing engine takes the key from Fabric state; the host
  /// only needs to hear that it changed.
  var sizingKey = ""
  var onChange: ((_ index: Double, _ eventCount: Double) -> Void)?

  override init() {
    super.init()
  }

  // MARK: - Pixel probe (test-only)

  /// What the last pixel probe saw, as one line. Written on main, read from the JS thread, so it is
  /// lock-guarded and never published.
  private var pixelReport = ""
  /// How many reports have been made, so a test can tell a fresh one from a repeat.
  private var pixelProbes = 0
  private let pixelReportLock = NSLock()

  /// Store what a probe found. Safe from any thread.
  func publishPixelReport(_ report: String) {
    pixelReportLock.lock()
    pixelProbes += 1
    pixelReport = "n=\(pixelProbes) \(report)"
    pixelReportLock.unlock()
  }

  /// The last probe's report. Safe from any thread.
  func readPixelReport() -> String {
    pixelReportLock.lock()
    defer { pixelReportLock.unlock() }
    return pixelReport
  }

  /// What the row of segments last drew as its selection: `displayed=<index>`, or `displayed=none`
  /// before the body has run. Written from the body, so it reports the hosted control and not the
  /// `selectedIndex` prop.
  private var drawnIndexReport = "displayed=none"

  /// Record what the drawing code was handed. Never `@Published`: publishing from the body would
  /// ask for the update that has just happened.
  func recordDrawnIndex(_ index: Int) {
    pixelReportLock.lock()
    drawnIndexReport = "displayed=\(index)"
    pixelReportLock.unlock()
  }

  /// What the row displays, as one line. Safe from any thread.
  func readDrawnIndex() -> String {
    pixelReportLock.lock()
    defer { pixelReportLock.unlock() }
    return drawnIndexReport
  }

  /// Forget the last probe, so a recycled view does not report another owner's pixels.
  func clearPixelReport() {
    pixelReportLock.lock()
    pixelReport = ""
    pixelReportLock.unlock()
  }

  /// Forget the last drawn index, for recycling.
  func clearDrawnIndex() {
    pixelReportLock.lock()
    drawnIndexReport = "displayed=none"
    pixelReportLock.unlock()
  }

  /// A segment index that exists in `options`, as a whole number in range. `options` and the
  /// selection arrive in one batch in no particular order, so this runs in `afterUpdate()`. A
  /// non-number goes to the first segment, a number past the end to the last.
  static func clamp(_ index: Double, to optionCount: Int) -> Double {
    guard optionCount > 0, index.isFinite else {
      return 0
    }
    let rounded = index.rounded(.down)
    if rounded < 0 {
      return 0
    }
    return rounded > Double(optionCount - 1) ? Double(optionCount - 1) : rounded
  }
}

struct SegmentedControlContent: NitroUIContent {
  @ObservedObject private var model: SegmentedControlModel

  init(model: SegmentedControlModel) {
    self.model = model
  }

  var body: some View {
    // Test read-out of the selection handed to the `Picker` (the same expression as the binding
    // below). The explicit `return` is what lets these statements sit in the body.
    let drawn = Int(model.state.displayed)
    model.recordDrawnIndex(drawn)

    return Picker(selection: selection) {
      // `id: \.offset` and the index as `tag`, not the label: two options may carry the same text.
      ForEach(Array(model.options.enumerated()), id: \.offset) { index, label in
        Text(label)
          .tag(index)
      }
    } label: {
      // A `Picker` always takes a label argument; this style draws none.
      EmptyView()
    }
    .pickerStyle(.segmented)
    .labelsHidden()
    .disabled(model.disabled)
    .modifier(OptionalSegmentedTint(color: model.tint))
    .modifier(OptionalSegmentedAccessibility(label: model.accessibilityLabel))
  }

  /// The selection, native-owned and optimistic: the setter paints the new segment before JS has
  /// seen the event, then emits `(index, eventCount)`. If React disagrees, the handshake reverts
  /// `displayed`.
  private var selection: Binding<Int> {
    Binding(
      get: { Int(model.state.displayed) },
      set: { requested in
        let eventCount = model.state.user(Double(requested))
        model.objectWillChange.send()
        model.onChange?(Double(requested), Double(eventCount))
      }
    )
  }
}

/// `.tint()` has no "unset" form, so it is applied only when set. On a segmented `Picker` a
/// per-instance `.tint(_:)` has no visible effect on iOS 27. Writing `selectedSegmentTintColor` on
/// the underlying `UISegmentedControl` paints the segment, but the colour is lost on the first
/// change of selection, so that workaround is not used.
private struct OptionalSegmentedTint: ViewModifier {
  let color: UIColor?

  func body(content: Content) -> some View {
    if let color {
      // `tint(_:)` takes a `ShapeStyle`, and `UIColor` is not one.
      content.tint(Color(color))
    } else {
      content
    }
  }
}

/// An empty `accessibilityLabel(_:)` would silence the segments' own labels, so it is applied only
/// when set. `testID` is not applied here: RN already puts it on the component view, and a second
/// copy would match a testID query twice.
private struct OptionalSegmentedAccessibility: ViewModifier {
  let label: String?

  func body(content: Content) -> some View {
    if let label {
      content.accessibilityLabel(label)
    } else {
      content
    }
  }
}
