// The Dialog in NitroUI: react-native-nitro-ui's UIAlertController presentation (`DialogController`,
// shared) behind a 0 x 0 NitroUI view.

import NitroLayout
import NitroModules
import NitroUIRenderer
import UIKit

final class HybridNativeDialog: HybridNativeDialogSpec {
  typealias AllowedChildrenType = Never

  private let controller = DialogController()
  let layoutNode = LayoutNode()
  var parentReference: (any HybridViewSpec)?
  var gestureRecognizers: [any HybridGestureRecognizerSpec] = []
  private var rawActions: [NativeDialogAction] = []

  override init() throws {
    try super.init()
  }

  /// The anchor: the dialog is presented in a window of its own while this view is in one.
  var view: UIView { controller.anchor }

  var variant: String {
    get { controller.variant }
    set { controller.variant = newValue }
  }

  var presented: Bool {
    get { controller.state.js ?? false }
    set { controller.state.js = newValue }
  }

  var mostRecentEventCount: Double {
    get { Double(controller.state.jsEvents) }
    set { controller.state.jsEvents = Int(newValue) }
  }

  var title: String {
    get { controller.title }
    set { controller.title = newValue }
  }

  var message: String? {
    get { controller.message }
    set { controller.message = newValue }
  }

  var titleVisibility: String {
    get { controller.titleVisibility }
    set { controller.titleVisibility = newValue }
  }

  var actions: [NativeDialogAction] {
    get { rawActions }
    set {
      rawActions = newValue
      controller.actions = newValue.map {
        DialogActionData(id: $0.id, title: $0.title, role: $0.role, disabled: $0.disabled)
      }
    }
  }

  var dismissible: Bool {
    get { controller.dismissible }
    set { controller.dismissible = newValue }
  }

  private var tintRGBA: Double?
  var tintColor: Double? {
    get { tintRGBA }
    set {
      tintRGBA = newValue
      controller.tint = newValue.map { UIColor(rgba: UInt32($0)) }
    }
  }

  private var onPresentedChangeCallback: (any Callback<(Bool, Double), Void>)?
  var onPresentedChange: (any Callback<(Bool, Double), Void>)? {
    get { onPresentedChangeCallback }
    set {
      onPresentedChangeCallback = newValue
      controller.presentedChange = nitroUiFunction(newValue)
    }
  }

  private var onActionCallback: (any Callback<(String), Void>)?
  var onAction: (any Callback<(String), Void>)? {
    get { onActionCallback }
    set {
      onActionCallback = newValue
      controller.actionHandler = nitroUiFunction(newValue)
    }
  }

  func afterUpdate() throws {
    controller.afterUpdate()
  }
}
