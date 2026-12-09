// Per-instance state of a hosted control: one model per Hybrid View, created with it and
// never replaced.

import Combine

/// Base class for component models.
///
/// Subclasses use plain stored properties and mark the host dirty when they change; the host
/// sends `objectWillChange` once per `afterUpdate`. `@Published` would notify once per
/// property instead. Main thread only.
class NitroUiModel: ObservableObject {
  /// A `let`, so the publisher's identity never changes.
  let objectWillChange = ObservableObjectPublisher()

  /// Whether a `Form.Row`'s cell owns this component's press, making its view the row's content.
  /// Only an item drawn inside a row hands its press up to the cell; a control that answers its
  /// own taps leaves this `false`.
  var pressOwnedByRow: Bool { false }

  init() { }
}
