// The Progress's model and SwiftUI content, shared by the React Native and NitroUI hosts.

import Combine
import SwiftUI
import UIKit

final class ProgressModel: NitroUiModel {
  /// `'linear'`, `'circular'` or `'loading'`. SwiftUI has no loading indicator, so
  /// `'loading'` is drawn as a circular `ProgressView`.
  var variant = "linear"
  /// `'flat'` or `'wavy'`. Stored and not painted: SwiftUI has no wavy progress indicator.
  var appearance = "flat"
  /// Material's tonal container for `'loading'`. Stored and not painted: no iOS control has
  /// that form.
  var contained = false
  /// The fraction React sent, unclamped, or `nil` for an indeterminate indicator. Clamped
  /// where it is drawn (`drawnValue`), so the getter answers what was sent.
  var value: Double?
  var tint: UIColor?
  /// Stored and not painted: SwiftUI's `ProgressView` has no API for its track.
  var track: UIColor?
  var testID: String?
  var accessibilityLabel: String?
  /// `''` or `'circular'`. The sizing engine reads the key from Fabric state itself.
  var sizingKey = ""
  /// Whether the hosted view is in a window. An indeterminate indicator animates forever, so
  /// it is only drawn as one while in a window. Main thread only; other threads read
  /// `isAnimating`.
  var inWindow = false {
    didSet {
      if inWindow != oldValue {
        // A window change arrives outside a props commit, so it has to invalidate the view
        // itself.
        objectWillChange.send()
      }
    }
  }
  /// Guards the two values below, which are written on the main thread and read on the JS
  /// thread.
  private let mirrorLock = NSLock()
  /// What the drawing code was last handed, as one line. Written by the body.
  private var drawnReport = "displayed=none"
  /// Whether the control may be animating right now. Never derived on the JS thread:
  /// reading `UIView.window` there would be off-main.
  private var animating = false

  /// The fraction to draw, clamped into range, or `nil` for the indeterminate indicator.
  ///
  /// An indeterminate `ProgressView` runs its own animation, so off-window it would keep
  /// asking for frames. There it is drawn as an empty determinate indicator in the same
  /// style, which needs no motion and measures the same. Android applies the same rule.
  var drawnValue: Double? {
    if let value {
      return value.isFinite ? min(max(value, 0), 1) : 0
    }
    return inWindow ? nil : 0
  }

  func recordDrawn(_ drawn: Double?) {
    mirrorLock.lock()
    drawnReport = drawn.map { "displayed=\($0)" } ?? "displayed=indeterminate"
    animating = drawn == nil && inWindow
    mirrorLock.unlock()
  }

  /// For callers outside the body (the window observer, a recycle).
  func refreshAnimationReport() {
    recordDrawn(drawnValue)
  }

  /// What the control displays, as one line. Thread-safe.
  var displayedReport: String {
    mirrorLock.lock()
    defer { mirrorLock.unlock() }
    return drawnReport
  }

  /// Whether the control is allowed to be animating. Thread-safe.
  var isAnimating: Bool {
    mirrorLock.lock()
    defer { mirrorLock.unlock() }
    return animating
  }

  /// The value as an accessibility percentage: `0...1` to `"0%"..."100%"`.
  static func percent(_ value: Double) -> String {
    "\(Int((min(max(value, 0), 1) * 100).rounded()))%"
  }

  /// Whether the shape measures its own square: a ring, or the loading indicator drawn as
  /// one.
  var isIntrinsicShape: Bool {
    variant == "circular" || variant == "loading"
  }

  override init() {
    super.init()
  }
}

/// A zero-size sibling of the hosted SwiftUI view that reports window membership. The host
/// class is `final`, so a component cannot override its `didMoveToWindow`. It does not
/// affect the measured size, which comes from the hosting controller.
final class NitroUiProgressWindowObserver: UIView {
  var onChange: ((_ inWindow: Bool) -> Void)?

  override func didMoveToWindow() {
    super.didMoveToWindow()
    onChange?(window != nil)
  }
}

/// `.linear` and `.circular` are two different `ProgressViewStyle` types, so the choice is a
/// conditional rather than a ternary.
private struct ProgressVariantStyle: ViewModifier {
  let variant: String

  @ViewBuilder
  func body(content: Content) -> some View {
    // SwiftUI has no loading indicator; a circular `ProgressView` is the closest native
    // control.
    if variant == "circular" || variant == "loading" {
      content.progressViewStyle(.circular)
    } else {
      content.progressViewStyle(.linear)
    }
  }
}

struct ProgressContent: NitroUIContent {
  @ObservedObject private var model: ProgressModel

  init(model: ProgressModel) {
    self.model = model
  }

  var body: some View {
    // Recorded here, not in a prop setter, so the test read-out is what the control was
    // actually handed.
    let drawn = model.drawnValue
    model.recordDrawn(drawn)

    return Group {
      if let drawn {
        ProgressView(value: drawn)
      } else {
        ProgressView()
      }
    }
    .modifier(ProgressVariantStyle(variant: model.variant))
    .modifier(OptionalTint(color: model.tint))
    .modifier(OptionalAccessibility(label: model.accessibilityLabel, drawn: drawn))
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

/// An empty `accessibilityLabel(_:)` would silence the element, so the label and the value
/// are each applied only when present. `testID` is not applied here: React Native already
/// puts it on the component view. There is no public progress-bar trait to add, so the
/// number travels as an `accessibilityValue` percentage.
private struct OptionalAccessibility: ViewModifier {
  let label: String?
  let drawn: Double?

  func body(content: Content) -> some View {
    if let label, let drawn {
      content.accessibilityLabel(label).accessibilityValue(ProgressModel.percent(drawn))
    } else if let label {
      content.accessibilityLabel(label)
    } else if let drawn {
      content.accessibilityValue(ProgressModel.percent(drawn))
    } else {
      content
    }
  }
}
