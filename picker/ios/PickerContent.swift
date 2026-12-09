// The Picker's model and SwiftUI content, shared by the React Native and NitroUI hosts.

import Combine
import SwiftUI
import UIKit

final class PickerModel: NitroUiModel {
  /// The choices, in order.
  var options: [String] = []
  /// The selected index. A raw `Double` rather than an `Int` because it cannot be normalised
  /// until `options` is known, and that may arrive later in the same batch; `afterUpdate()`
  /// normalises it.
  var state = NitroUiControlledValue<Double>(displayed: 0)
  /// Uncontrolled seed. Applied once, in `afterUpdate()`.
  var defaultSelectedIndex: Double = 0
  var didApplyDefault = false
  /// `'menu'` or `'wheel'`. Never `'radio'`: iOS has no radio-group picker style, so that
  /// name resolves to the menu.
  var variant = "menu"
  /// The picker's label. Neither iOS picker style draws it; it is the accessibility
  /// label when the caller did not give a better one.
  var label: String?
  var disabled = false
  var tint: UIColor?
  var testID: String?
  var accessibilityLabel: String?
  /// The sizing engine reads the key from Fabric state; the host only needs to hear that it
  /// changed.
  var sizingKey = ""
  var onChange: ((_ index: Double, _ eventCount: Double) -> Void)?
  /// The host's "hold size reports", wired by the Hybrid View at init: a pick is applied in the
  /// hosted SwiftUI binding, which is given the model and not the host.
  var holdSizeReports: (() -> Void)?
  /// What the last pick painted, or `nil`. Set by ``applyUserSelection(_:)`` and cleared by the
  /// first `afterUpdate()` whose batch has seen that pick; earlier batches leave it.
  var pickStamp: PickerPickStamp?
  override init() {
    super.init()
  }

  /// Whether this instance lays out as a wheel (`fillWidth`) or a menu (`intrinsic`).
  static func isWheel(_ variant: String) -> Bool {
    return NitroUiPickerVariant.isWheel(variant)
  }

  /// The control a variant name means on this platform. The wrapper resolves the variant
  /// before sending it, so this is a guard.
  static func resolvedVariant(_ variant: String) -> String {
    return NitroUiPickerVariant.resolved(variant)
  }

  /// A choice index that exists in `options`, as a whole number in range. Runs in
  /// `afterUpdate()`, never in a setter: `options` and the selection arrive in one batch in
  /// no particular order. A non-number goes to the first choice, and a number past the end
  /// to the last.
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

  /// The user chose `requested`: show it and emit it. The one place a pick is applied.
  ///
  /// A pick that changes nothing reports nothing, so both platforms report the same events.
  /// The index is clamped and a disabled control is inert, because a menu that stays open
  /// while `disabled` flips or `options` shrinks can still write the binding.
  func applyUserSelection(_ requested: Double) {
    guard !disabled else { return }
    let index = Self.clamp(requested, to: options.count)
    guard index != state.displayed else { return }
    let eventCount = state.user(index)
    pickStamp = PickerPickStamp(index: index, options: options, variant: variant, label: label)
    // Held before the repaint, whose width follows the title: the sizing key naming it only
    // arrives with a batch that has seen the pick, and until then the engine would file what is
    // measured under the key of the title this one replaced.
    holdSizeReports?()
    objectWillChange.send()
    onChange?(index, Double(eventCount))
  }

  /// Whether `stamp` is still what this model shows. A pick, new `options` and a new label can
  /// arrive in one batch, and a size measured for the pick must not be filed under them.
  func pickIsStillShown(_ stamp: PickerPickStamp?) -> Bool {
    guard let stamp else { return false }
    return state.displayed == stamp.index
      && variant == stamp.variant
      && label == stamp.label
      && options == stamp.options
  }
}

/// What a pick painted, in the terms that decide the control's size.
struct PickerPickStamp {
  let index: Double
  let options: [String]
  let variant: String
  let label: String?
}

struct PickerContent: NitroUIContent {
  @ObservedObject private var model: PickerModel

  init(model: PickerModel) {
    self.model = model
  }

  var body: some View {
    // Two branches, because the two styles are different concrete types and SwiftUI has no
    // type-erased picker style.
    Group {
      if PickerModel.isWheel(model.variant) {
        optionsPicker.pickerStyle(.wheel)
      } else {
        optionsPicker.pickerStyle(.menu)
      }
    }
    .disabled(model.disabled)
    .modifier(OptionalPickerTint(color: model.tint))
    .modifier(OptionalPickerAccessibility(label: model.accessibilityLabel ?? model.label))
  }

  @ViewBuilder private var optionsPicker: some View {
    Picker(selection: selection) {
      // `id: \.offset` and an index `tag`, not the text: two choices may carry the same label.
      ForEach(Array(model.options.enumerated()), id: \.offset) { index, label in
        Text(label)
          .tag(index)
      }
    } label: {
      // Not `Text(model.label)`: neither picker style draws a label on iOS, and SwiftUI puts a
      // menu Picker's label content *into* its element's name, beside any `accessibilityLabel`,
      // which makes a screen reader say the name twice. The modifier below carries the name.
      EmptyView()
    }
  }

  /// Optimistic: the setter shows the new choice before JS has seen the event.
  private var selection: Binding<Int> {
    Binding(
      get: { Int(model.state.displayed) },
      set: { requested in model.applyUserSelection(Double(requested)) }
    )
  }
}

/// `.tint()` has no "unset" form, so it is applied only when a colour is set. The menu style
/// paints its title and chevron with it; the wheel ignores it.
private struct OptionalPickerTint: ViewModifier {
  let color: UIColor?

  func body(content: Content) -> some View {
    if let color {
      content.tint(Color(color))
    } else {
      content
    }
  }
}

/// An empty `accessibilityLabel(_:)` would silence the control's own label, so it is applied
/// only when there is one. `testID` is not applied here: React Native already puts it on the
/// component view, and a second copy would match a testID query twice.
private struct OptionalPickerAccessibility: ViewModifier {
  let label: String?

  func body(content: Content) -> some View {
    if let label {
      content.accessibilityLabel(label)
    } else {
      content
    }
  }
}
