// AlertDialog and ConfirmationDialog: one native view behind both, presenting UIKit's
// `UIAlertController`. No SwiftUI host: the view React Native lays out is a 0 x 0 anchor, so a
// closed dialog costs only a view.

import NitroModules
import NitroUiNative
import UIKit

private typealias NitroUiDialogPerf = margelo.nitro.nitroui.NitroUiPerf

final class HybridNitroUiDialog: HybridNitroUiDialogSpec, RecyclableView {
  static var live: NitroUiPresentationCounter { DialogController.live }
  private let controller = DialogController()


  // MARK: Props, stored raw (setters only store; `afterUpdate()` applies)

  /// Kept for the getter: the controller holds them as `DialogActionData`.
  private var actionsValue: [NitroUiDialogAction] = []
  private var perfInstanceId: Int32 = nitroUiPerfNoInstance

  /// Whether the dialog is up, behind the event-count handshake: `js` is `presented` as React sent
  /// it, `displayed` is what native shows.

  // MARK: What is on screen

  /// The controller on screen, or the last one (until the next presentation).
  /// The ids of `alert`'s actions, in order; `nil` for the implicit Cancel.
  /// Whether this mount has ended (`onDropView`) - the deferred window-loss check and
  /// the transition retry both stand down once it has.
  /// How many times this mount presented (test read-out).
  /// What the app had presented on top when this dialog last presented (an RN
  /// `Modal`'s controller, say) - the dialog itself is always in a window of its own.
  private var lifetimeDrops = 0
  private var lifetimeRecycles = 0

  private let reportLock = NSLock()
  private var report = ""

  override init() throws {
    try super.init()
    controller.onStateChange = { [weak self] in self?.publishReport() }
    publishReport()
  }

  var view: UIView {
    return controller.anchor
  }

  // MARK: - Props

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

  var message: Variant_NullType_String {
    get { controller.message.map { .second($0) } ?? .first(.null) }
    set { controller.message = newValue.asType(String.self) }
  }

  var titleVisibility: String {
    get { controller.titleVisibility }
    set { controller.titleVisibility = newValue }
  }

  var actions: [NitroUiDialogAction] {
    get { actionsValue }
    set {
      actionsValue = newValue
      controller.actions = newValue.map {
        DialogActionData(id: $0.id, title: $0.title, role: $0.role, disabled: $0.disabled)
      }
    }
  }

  var dismissible: Bool {
    get { controller.dismissible }
    set { controller.dismissible = newValue }
  }

  var tintColor: Variant_NullType_Double {
    get { controller.tint.map { .second($0.nitroUiARGBValue) } ?? .first(.null) }
    set { controller.tint = newValue.asType(Double.self).flatMap(UIColor.init(nitroUiARGB:)) }
  }

  var testID: Variant_NullType_String {
    get { controller.testID.map { .second($0) } ?? .first(.null) }
    set { controller.testID = newValue.asType(String.self) }
  }

  var nuiPerfId: Variant_NullType_Double {
    get { perfInstanceId >= 0 ? .second(Double(perfInstanceId)) : .first(.null) }
    set { perfInstanceId = newValue.asType(Double.self).map { Int32($0) } ?? nitroUiPerfNoInstance }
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

  // MARK: - Lifecycle

  func afterUpdate() {
    controller.afterUpdate()
    mark(.propsApplied)
    publishReport()
  }

  func prepareForRecycle() {
    lifetimeRecycles += 1
    mark(.recycled)
    // First, before the props reset: an open dialog belongs to the *previous* mount.
    controller.presentation.dismissForTeardown()
    // The helper finishes the old controller's dismissal on its own; this mount must
    // not see it, update it or run its actions.
    controller.detachAlert()
    controller.alert = nil
    controller.builtActionIds = []
    controller.state = NitroUiControlledValue<Bool>(displayed: false)
    controller.variant = "alert"
    controller.title = ""
    controller.message = nil
    controller.titleVisibility = "automatic"
    actionsValue = []
    controller.dismissible = true
    controller.tint = nil
    controller.testID = nil
    controller.presentedChange = nil
    controller.actionHandler = nil
    controller.presentCount = 0
    controller.appTopClass = "-"
    perfInstanceId = nitroUiPerfNoInstance
    // The next mount starts live: `dropped` belonged to the mount that just ended.
    controller.dropped = false
    publishReport()
  }

  func onDropView() {
    lifetimeDrops += 1
    mark(.dropped)
    controller.dropped = true
    // A presentation must not outlive the mount that opened it. Callbacks go first, so
    // nothing this teardown causes can reach JS for a mount React has finished with.
    controller.presentedChange = nil
    controller.actionHandler = nil
    if controller.state.displayed || controller.presentation.isOnScreen {
      controller.state.displayed = false
      controller.presentation.dismissForTeardown()
    }
    controller.detachAlert()
    controller.alert = nil
    controller.builtActionIds = []
    publishReport()
  }

  // MARK: - Methods

  func nuiTestStateReport() throws -> String {
    // Refresh on main for the next read, never wait for it: tests poll this.
    DispatchQueue.main.async { [weak self] in self?.publishReport() }
    reportLock.lock()
    defer { reportLock.unlock() }
    return report
  }

  func nuiTestPerformAction(id: String) throws {
    runOnMain { [weak self] in
      guard let self, let alert = self.controller.alert, self.controller.state.displayed else { return }
      guard let index = self.controller.builtActionIds.firstIndex(of: id), index < alert.actions.count else {
        return
      }
      // A disabled action does nothing, as a tap on it would.
      guard alert.actions[index].isEnabled else { return }
      // Do what a tap does: the alert dismisses itself (a dismissal UIKit runs, not one the helper
      // asked for), and the handler runs in the same turn.
      if alert.presentingViewController != nil, !alert.isBeingDismissed {
        alert.dismiss(animated: true)
      }
      self.controller.performAction(id, from: alert)
    }
  }

  func nuiTestDismiss() throws {
    runOnMain { [weak self] in
      guard let self, let alert = self.controller.alert, self.controller.state.displayed,
        self.controller.dismissible
      else {
        return
      }
      self.controller.userDismissed(from: alert)
    }
  }

  private func runOnMain(_ action: @escaping () -> Void) {
    if Thread.isMainThread {
      action()
    } else {
      DispatchQueue.main.async(execute: action)
    }
  }

  // MARK: - Report

  /// Snapshot what is on screen for ``nuiTestStateReport()``. Main thread only.
  private func publishReport() {
    var fields: [String] = []
    fields.append("presented=\(controller.state.displayed ? 1 : 0)")
    fields.append("js=\(controller.state.js == true ? 1 : 0)")
    fields.append("live=\(Self.live.value)")
    fields.append("presentCount=\(controller.presentCount)")
    let onScreen = controller.alertIsUp
    fields.append("onScreen=\(onScreen ? 1 : 0)")
    if let alert = controller.alert, onScreen {
      fields.append("kind=\(alert.preferredStyle == .actionSheet ? "sheet" : "alert")")
      fields.append("title=\(alert.title ?? "-")")
      fields.append("message=\(alert.message ?? "-")")
      fields.append("actions=\(controller.builtActionIds.compactMap { $0 }.count)")
      fields.append("ids=\(controller.builtActionIds.map { $0 ?? "*cancel" }.joined(separator: ","))")
      fields.append("enabled=\(alert.actions.map { $0.isEnabled ? "1" : "0" }.joined(separator: ","))")
      fields.append("implicitCancel=\(controller.builtActionIds.contains(where: { $0 == nil }) ? 1 : 0)")
    } else {
      fields.append("kind=none")
    }
    fields.append("appTop=\(controller.appTopClass)")
    fields.append("ownWindow=\(controller.alert.map { controller.presentation.isInOwnWindow($0) } == true ? 1 : 0)")
    fields.append("topPresented=\(DialogController.topPresentedClass(in: controller.anchor.window))")
    fields.append("windows=\(DialogController.visibleWindowCount(near: controller.anchor.window))")
    // The dialog's window is above the app's, so its root is the one UIKit asks about the status
    // bar and orientations while the dialog is up.
    if let controller.alert, let root = controller.presentation.ownWindowRoot(of: controller.alert) {
      fields.append("chrome=\(DialogController.chrome(of: root))")
    } else {
      fields.append("chrome=-")
    }
    fields.append("appChrome=\(DialogController.appTopController(in: controller.anchor.window).map(DialogController.chrome(of:)) ?? "-")")
    fields.append("key=\(DialogController.keyWindowOwner(near: controller.anchor.window))")
    fields.append("drops=\(lifetimeDrops)")
    fields.append("recycles=\(lifetimeRecycles)")
    let line = fields.joined(separator: ";")
    reportLock.lock()
    report = line
    reportLock.unlock()
  }

  private func mark(_ kind: NitroUiPerfKind) {
    guard perfInstanceId >= 0 else { return }
    NitroUiDialogPerf.mark(perfInstanceId, kind.rawValue)
  }

}
