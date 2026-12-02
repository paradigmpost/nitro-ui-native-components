// The Button's model and SwiftUI content, shared by the React Native and NitroUI hosts.

import Combine
import SwiftUI
import UIKit

enum ButtonVariant: String {
  case filled
  case tonal
  case outlined
  case text
  case elevated
}

/// `.controlSize` for the five sizes. iOS has four usable values (`.extraLarge` is iOS 17+),
/// so `xlarge` and `xxlarge` share the largest.
enum ButtonScale: String {
  case small
  case medium
  case large
  case xlarge
  case xxlarge

  var controlSize: ControlSize {
    switch self {
    case .small: return .small
    case .medium: return .regular
    case .large: return .large
    case .xlarge, .xxlarge:
      if #available(iOS 17.0, *) {
        return .extraLarge
      }
      return .large
    }
  }
}

/// The button's corner. Every iOS button style draws a rounded corner, so `square` is the
/// nearest border shape iOS offers rather than a true square.
enum ButtonShape: String {
  case round
  case square

  /// iOS's own default corner for `.roundedRectangle`, in points.
  static let squareCornerRadius: CGFloat = 8
}

final class ButtonModel: NitroUiModel {
  var title: String = ""
  var variant: ButtonVariant = .filled
  var scale: ButtonScale = .medium
  var shape: ButtonShape = .round
  var disabled = false
  var tint: UIColor?
  /// Only ever a name that resolves to an SF Symbol; the setter drops the rest.
  var systemImage: String?

  /// The Android drawable name. Stored so the getter answers; never drawn on iOS.
  var androidIcon: String?
  var testID: String?
  var accessibilityLabel: String?
  /// The sizing engine reads the key from Fabric state; the host only needs to hear that it
  /// changed.
  var sizingKey = ""
  var onPress: (() -> Void)?

  override init() {
    super.init()
  }
}

struct ButtonContent: NitroUIContent {
  @ObservedObject private var model: ButtonModel

  init(model: ButtonModel) {
    self.model = model
  }

  var body: some View {
    // `buttonStyle` takes a concrete style type, so the variant is a switch. Modifiers that
    // apply to every variant stay outside it.
    styledControl
      .controlSize(model.scale.controlSize)
      .disabled(model.disabled)
      .modifier(OptionalTint(color: model.tint))
      .modifier(OptionalAccessibility(label: model.accessibilityLabel))
  }

  @ViewBuilder private var styledControl: some View {
    switch model.variant {
    case .filled:
      control.buttonStyle(.borderedProminent).buttonBorderShape(borderShape)
    case .tonal:
      control.buttonStyle(.bordered).buttonBorderShape(borderShape)
    case .outlined:
      // iOS has no outlined button style: `.bordered` plus a hairline stroke in the separator
      // colour. The stroke follows `shape`, or a square button would show a capsule's corners.
      control
        .buttonStyle(.bordered)
        .buttonBorderShape(borderShape)
        .overlay(outline)
    case .text:
      // `.borderless` draws no border, so `shape` has nothing to act on.
      control.buttonStyle(.borderless)
    case .elevated:
      // iOS has no elevated button style; `.borderedProminent` reads as the primary action.
      control.buttonStyle(.borderedProminent).buttonBorderShape(borderShape)
    }
  }

  /// `.round` keeps each variant's own default corner.
  private var borderShape: ButtonBorderShape {
    switch (model.shape, model.variant) {
    case (.round, .outlined): return .capsule
    case (.round, _): return .automatic
    case (.square, _): return .roundedRectangle(radius: ButtonShape.squareCornerRadius)
    }
  }

  @ViewBuilder private var outline: some View {
    let stroke = AnyShapeStyle(Color(UIColor.separator))
    if model.shape == .square {
      RoundedRectangle(cornerRadius: ButtonShape.squareCornerRadius)
        .strokeBorder(stroke, lineWidth: 1)
    } else {
      Capsule().strokeBorder(stroke, lineWidth: 1)
    }
  }

  private var control: some View {
    Button(action: press) { label }
  }

  /// One line, tail-truncated: in a box narrower than the title, the label truncates instead
  /// of painting outside it.
  @ViewBuilder private var label: some View {
    if let systemImage = model.systemImage {
      Label {
        Text(model.title).lineLimit(1)
      } icon: {
        Image(systemName: systemImage)
      }
      .labelStyle(.titleAndIcon)
    } else {
      Text(model.title)
        .lineLimit(1)
    }
  }

  private func press() {
    model.onPress?()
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

/// An empty `accessibilityLabel(_:)` would silence the Button's own label (its title), so it
/// is applied only when set. `testID` is not applied here: React Native already puts it on
/// the component view, and a second copy would match a testID query twice.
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
