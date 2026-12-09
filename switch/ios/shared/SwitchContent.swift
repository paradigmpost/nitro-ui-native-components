// The Switch's model and SwiftUI content, shared by the React Native and NitroUI hosts.

import Combine
import SwiftUI
import UIKit

final class SwitchModel: NitroUiModel {
  var state = NitroUiControlledValue<Bool>(displayed: false)
  var defaultValue: Bool?
  var didApplyDefault = false
  var disabled = false
  var tint: UIColor?
  var testID: String?
  var accessibilityLabel: String?
  /// The size configuration React sent. Nothing native reads it: the sizing engine takes the key
  /// from Fabric state.
  var sizingKey = ""
  /// Test-only control width, in points: see `nuiTestWidth`.
  var testWidth: Double?
  var onChange: ((_ value: Bool, _ eventCount: Double) -> Void)?

  override init() {
    super.init()
  }
}

struct SwitchContent: NitroUIContent {
  @ObservedObject private var model: SwitchModel

  init(model: SwitchModel) {
    self.model = model
  }

  var body: some View {
    Toggle(
      "",
      isOn: Binding(
        get: { model.state.displayed },
        set: { requested in
          // Optimistic: show the new value now, before React has seen the event, so there is no
          // visual latency.
          let eventCount = model.state.user(requested)
          model.objectWillChange.send()
          model.onChange?(requested, Double(eventCount))
        }
      )
    )

    // Test-only: fixes the control's fitting width. `nil`, the default, adds no modifier.
    .modifier(OptionalTestWidth(points: model.testWidth))
    .labelsHidden()
    .toggleStyle(.switch)
    .disabled(model.disabled)
    .modifier(OptionalTint(color: model.tint))
    .modifier(OptionalAccessibility(label: model.accessibilityLabel))
  }
}

/// The test-only width modifier, applied only when set: an unconditional `.frame`
/// would give every Switch in the app an explicit width.
private struct OptionalTestWidth: ViewModifier {
  let points: Double?

  func body(content: Content) -> some View {
    if let points {
      content.frame(width: CGFloat(points))
    } else {
      content
    }
  }
}

/// `.tint()` has no "unset" form, so the default keeps SwiftUI's accent colour.
private struct OptionalTint: ViewModifier {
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

/// An empty `accessibilityLabel(_:)` would silence the Toggle's own label, so it is applied only
/// when set. `testID` is not applied here: RN already puts it on the component view, and a second
/// copy would match a testID query twice.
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
