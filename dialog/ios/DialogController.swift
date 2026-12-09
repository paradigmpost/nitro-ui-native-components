// AlertDialog and ConfirmationDialog: UIKit's `UIAlertController`, presented in a window of its own
// from a 0 x 0 anchor view. Shared by the React Native and NitroUI hosts, which lay the anchor out.

import UIKit

/// The view the host lays out: nothing to draw, no touches, no accessibility, and
/// one job - say when it gains or loses a window, because a dialog can only be
/// presented from a view that is in one.
final class NitroUiDialogAnchorView: UIView {
  var onWindowChange: ((_ hasWindow: Bool) -> Void)?

  override init(frame: CGRect) {
    super.init(frame: frame)
    isUserInteractionEnabled = false
    isAccessibilityElement = false
    accessibilityElementsHidden = true
    backgroundColor = .clear
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) {
    fatalError("init(coder:) is not supported")
  }

  override func didMoveToWindow() {
    super.didMoveToWindow()
    onWindowChange?(window != nil)
  }
}

/// A `UIAlertController` that says when it went away, whoever took it down. UIKit reports nothing
/// when an alert leaves because of an action tap or because the controller under it was dismissed;
/// `viewDidDisappear` during a dismissal is the one place that always runs.
final class NitroUiAlertController: UIAlertController {
  var onDismissed: (() -> Void)?

  override func viewDidDisappear(_ animated: Bool) {
    super.viewDidDisappear(animated)
    // Another controller presented over this one does not take it off screen for an
    // alert (it is an over-full-screen presentation); a dismissal does.
    if isBeingDismissed || presentingViewController == nil {
      onDismissed?()
    }
  }
}

/// One button of a dialog, as each host's generated action type is read into.
struct DialogActionData {
  var id: String
  var title: String
  /// `default`, `cancel` or `destructive`.
  var role: String
  var disabled: Bool
}

/// Owns the anchor, the alert and its presentation, and the `presented` handshake.
final class DialogController {
  static let live = NitroUiPresentationCounter()
  let anchor = NitroUiDialogAnchorView()
  let presentation = NitroUiPresentation(counter: DialogController.live)

  // Props: the hosts' setters store; `afterUpdate()` applies.
  var variant = "alert"
  var title = ""
  var message: String?
  var titleVisibility = "automatic"
  var actions: [DialogActionData] = []
  var dismissible = true
  var tint: UIColor?
  var testID: String?
  var presentedChange: ((_ presented: Bool, _ eventCount: Double) -> Void)?
  var actionHandler: ((_ id: String) -> Void)?
  var state = NitroUiControlledValue<Bool>(displayed: false)
  /// Called after a state change a test report would show.
  var onStateChange: (() -> Void)?

  // What is on screen.
  var alert: NitroUiAlertController?
  var builtActionIds: [String?] = []
  var dropped = false
  var presentCount = 0
  var appTopClass = "-"

  init() {
    anchor.onWindowChange = { [weak self] hasWindow in
      self?.windowChanged(hasWindow)
    }
  }

  /// Applies a batch of props: the handshake decides whether React's `presented` wins,
  /// including a dismissal JS refused, which presents again.
  func afterUpdate() {
    _ = state.reconcile()
    applyInPlace()
    sync()
  }

  /// The mount is over: nothing may reach JS any more, and nothing it opened may stay up.
  func drop() {
    dropped = true
    presentedChange = nil
    actionHandler = nil
    if state.displayed || presentation.isOnScreen {
      state.displayed = false
      presentation.dismissForTeardown()
    }
    detachAlert()
    alert = nil
    builtActionIds = []
  }

  // MARK: - Presenting

  /// Whether this mount's controller is on screen (or on its way) and not leaving.
  var alertIsUp: Bool {
    guard let alert else { return false }
    return alert.presentingViewController != nil && !alert.isBeingDismissed
  }

  /// Make the screen match `state.displayed`.
  func sync() {
    nitroUiAssertMainThread()
    MainActor.assumeIsolated {
      let onScreen = alertIsUp
      if state.displayed {
        if onScreen {
          // Wanted and up. A JS `false` then `true` inside the entry transition left a
          // dismissal waiting for its completion; the newer write wins.
          presentation.cancelPendingDismissal()
        } else {
          presentIfPossible()
        }
      } else if onScreen {
        // React asked for it to close: animated, and no event - it was not a native
        // interaction.
        presentation.dismissAnimated()
      }
    }
  }

  @MainActor
  func presentIfPossible() {
    guard !dropped, anchor.window != nil else {
      // `didMoveToWindow` calls back here: a dialog presented at mount opens when its view first
      // has a window.
      return
    }
    let controller = buildAlert()
    appTopClass = Self.topPresentedClass(in: anchor.window)
    presentCount += 1
    // A window of its own, never the app's presentation chain, where closing an RN `Modal` under it
    // would take the dialog down and strand the Modal.
    let presented = presentation.presentInOwnWindow(
      controller,
      over: anchor,
      animated: true,
      prepare: { [weak self] root in
        guard let self, let popover = controller.popoverPresentationController else { return }
        // Mandatory on iPad, where UIKit throws for an action sheet with no source; the
        // anchor's box, expressed in the presentation window's coordinates.
        popover.sourceView = root.view
        popover.sourceRect = self.anchor.convert(self.anchor.bounds, to: root.view)
      },
      onShown: { [weak self] in
        self?.onStateChange?()
      }
    )
    if !presented {
      presentCount -= 1
    }
  }

  /// A fresh controller for the current props. `UIAlertController` cannot drop an action, so the
  /// action set is built per presentation.
  @MainActor
  func buildAlert() -> NitroUiAlertController {
    detachAlert()
    let isSheet = variant == "confirmation"
    let showsTitle: Bool
    if isSheet {
      // Like SwiftUI's confirmation dialog, `automatic` hides the title of an iOS action sheet.
      showsTitle = titleVisibility == "visible"
    } else {
      showsTitle = true
    }
    let controller = NitroUiAlertController(
      title: showsTitle ? title : nil,
      message: message,
      preferredStyle: isSheet ? .actionSheet : .alert
    )
    var ids: [String?] = []
    var hasCancel = false
    for action in actions {
      let style: UIAlertAction.Style
      switch action.role {
      case "cancel" where !hasCancel:
        // `UIAlertController` raises for a second `.cancel`.
        style = .cancel
        hasCancel = true
      case "destructive":
        style = .destructive
      default:
        style = .default
      }
      let id = action.id
      let item = UIAlertAction(title: action.title, style: style) { [weak self, weak controller] _ in
        guard let self, let controller else { return }
        self.performAction(id, from: controller)
      }
      item.isEnabled = !action.disabled
      controller.addAction(item)
      ids.append(id)
    }
    if isSheet, !hasCancel, dismissible {
      // Like SwiftUI's confirmation dialog, add a Cancel button when the caller gave none. Its tap
      // is a dismissal without an action.
      let cancel = UIAlertAction(title: Self.cancelTitle, style: .cancel) { [weak self, weak controller] _ in
        guard let self, let controller else { return }
        self.userDismissed(from: controller)
      }
      controller.addAction(cancel)
      ids.append(nil)
    }
    if let tint {
      controller.view.tintColor = tint
    }
    if let testID {
      controller.view.accessibilityIdentifier = "\(testID)-dialog"
    }
    controller.isModalInPresentation = !dismissible
    controller.onDismissed = { [weak self, weak controller] in
      guard let self, let controller else { return }
      self.alertWentAway(controller)
    }
    alert = controller
    builtActionIds = ids
    return controller
  }

  /// Forget the previous controller's witness, so it can no longer report into this
  /// mount (a dropped mount's alert finishing its dismissal, say).
  func detachAlert() {
    alert?.onDismissed = nil
  }

  /// Title, message and `isEnabled` follow the props while the alert is up. The action set does
  /// not: `UIAlertController` cannot drop an action, so a change applies at the next presentation.
  func applyInPlace() {
    guard let alert, alertIsUp else { return }
    let showsTitle = alert.preferredStyle == .alert || titleVisibility == "visible"
    let nextTitle = showsTitle ? title : nil
    if alert.title != nextTitle { alert.title = nextTitle }
    if alert.message != message { alert.message = message }
    let byId = Dictionary(actions.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
    for (index, id) in builtActionIds.enumerated() {
      guard let id, index < alert.actions.count, let action = byId[id] else { continue }
      let enabled = !action.disabled
      if alert.actions[index].isEnabled != enabled {
        alert.actions[index].isEnabled = enabled
      }
    }
    if let tint, alert.view.tintColor != tint {
      alert.view.tintColor = tint
    }
  }

  // MARK: - What the user did

  /// An action was tapped: report the action, then the close, and close it if UIKit is not already
  /// doing so.
  func performAction(_ id: String, from controller: UIAlertController) {
    guard controller === alert, state.displayed else { return }
    actionHandler?(id)
    let count = state.user(false)
    presentedChange?(false, Double(count))
    if presentation.isOnScreen, !controller.isBeingDismissed {
      // A tapped alert is already on its way out; this is for a handler run while it is still up.
      presentation.dismissAnimated()
    }
    onStateChange?()
  }

  /// A close with no action: the implicit Cancel, or `nuiTestDismiss`.
  func userDismissed(from controller: UIAlertController) {
    guard controller === alert, state.displayed else { return }
    let count = state.user(false)
    presentedChange?(false, Double(count))
    if presentation.isOnScreen, !controller.isBeingDismissed {
      presentation.dismissAnimated()
    }
    onStateChange?()
  }

  /// The witness: `controller` left the screen. Brings the count down when UIKit took
  /// it down on its own, and - one turn later, after any action handler UIKit runs in
  /// the same dismissal - reports a close nobody else reported (the controller under
  /// it was dismissed, an iPad popover's outside tap with no Cancel).
  func alertWentAway(_ controller: NitroUiAlertController) {
    if presentation.isDismissingOnRequest(controller) {
      onStateChange?()
      return
    }
    presentation.noteClosedByUIKit(controller)
    DispatchQueue.main.async { [weak self, weak controller] in
      guard let self, let controller, controller === self.alert, !self.dropped,
        self.state.displayed else {
        self?.onStateChange?()
        return
      }
      let count = self.state.user(false)
      self.presentedChange?(false, Double(count))
      self.onStateChange?()
    }
    onStateChange?()
  }

  /// The anchor gained or lost its window. Gained: a dialog React wants up is presented now. Lost
  /// while up: one turn later (after an unmount's `onDropView` in the same mount transaction, or a
  /// reparent that puts the view straight back) the dialog is closed without animation and the
  /// close is reported.
  func windowChanged(_ hasWindow: Bool) {
    if hasWindow {
      sync()
      onStateChange?()
      return
    }
    guard state.displayed || presentation.isOnScreen else { return }
    DispatchQueue.main.async { [weak self] in
      guard let self, !self.dropped, self.anchor.window == nil else { return }
      let wasDisplayed = self.state.displayed
      self.presentation.dismissForTeardown()
      if wasDisplayed {
        let count = self.state.user(false)
        self.presentedChange?(false, Double(count))
      }
      self.onStateChange?()
    }
  }

  /// The app's window: the anchor's, or the scene's key window that is not one of ours.
  static func appWindow(_ window: UIWindow?) -> UIWindow? {
    if let window { return window }
    return UIApplication.shared.connectedScenes
      .compactMap { $0 as? UIWindowScene }
      .flatMap { $0.windows }
      .first { !($0.rootViewController is NitroUiPresentationRootController) && !$0.isHidden }
  }

  /// The class of the top-most controller presented in the app's window, or `-`.
  static func topPresentedClass(in window: UIWindow?) -> String {
    guard let top = appTopController(in: window), top.presentingViewController != nil else {
      return "-"
    }
    return String(describing: type(of: top))
  }

  /// The top-most controller in the app's window: the last one presented there, or its
  /// root when nothing is.
  static func appTopController(in window: UIWindow?) -> UIViewController? {
    guard var top = appWindow(window)?.rootViewController else { return nil }
    while let next = top.presentedViewController {
      top = next
    }
    return top
  }

  /// `hidden,style,orientations`: a controller's status bar and orientation answers, as
  /// numbers.
  static func chrome(of controller: UIViewController) -> String {
    let hidden = controller.prefersStatusBarHidden ? 1 : 0
    let style = controller.preferredStatusBarStyle.rawValue
    let orientations = controller.supportedInterfaceOrientations.rawValue
    return "\(hidden),\(style),\(orientations)"
  }

  /// Whose window is key in the app's scene: `app` (the app's own window), `ours` (a
  /// presentation window), `other` (any other window - one of ours with its root
  /// released, say) or `none`.
  static func keyWindowOwner(near window: UIWindow?) -> String {
    guard let app = appWindow(window), let key = app.windowScene?.keyWindow else {
      return "none"
    }
    if key === app { return "app" }
    return key.rootViewController is NitroUiPresentationRootController ? "ours" : "other"
  }

  /// How many presentation windows (ours) are visible in the app's scene: a leaked
  /// window is one that is still here with nothing in it.
  static func visibleWindowCount(near window: UIWindow?) -> Int {
    guard let scene = appWindow(window)?.windowScene else { return 0 }
    return scene.windows.filter {
      $0.rootViewController is NitroUiPresentationRootController && !$0.isHidden
    }.count
  }

  /// UIKit's own localised "Cancel", which is what SwiftUI's implicit button says.
  static let cancelTitle: String = {
    Bundle(for: UIApplication.self).localizedString(forKey: "Cancel", value: "Cancel", table: nil)
  }()
}
