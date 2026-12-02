// ContextMenu: a `UIContextMenuInteraction` on the Nitro-generated component view, where
// Fabric already mounts the React Native children.

import NitroModules
import NitroUiNative
import UIKit

// Perf ring buffer, shared with C++ and Kotlin.
private typealias NitroUiContextMenuPerf = margelo.nitro.nitroui.NitroUiPerf

// MARK: - The content view

/// The Hybrid View's view: an empty, touch-transparent box whose job is to find the component
/// view it was installed in. React Native mounts the children into that component view, at
/// frames relative to its border box, so they are not mounted here.
final class ContextMenuContentView: UIView {
  var onSuperview: ((UIView?) -> Void)?

  override init(frame: CGRect) {
    super.init(frame: frame)
    backgroundColor = .clear
    // `betterHitTest` walks the subviews top-first, and this view is the last (top) one:
    // an interactive full-size content view would swallow every touch meant for the
    // children.
    isUserInteractionEnabled = false
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) {
    fatalError("not used")
  }

  override func didMoveToSuperview() {
    super.didMoveToSuperview()
    onSuperview?(superview)
  }

  /// `RCTViewComponentView.isAccessibilityElement` answers with its content view's value, so
  /// a plain `false` here would hide an `accessible` ContextMenu from VoiceOver. The value
  /// React Native stored is on the component view, and is read through `UIView`'s own getter
  /// to skip the override that asks this view.
  override var isAccessibilityElement: Bool {
    get {
      guard let host = superview else { return false }
      typealias Getter = @convention(c) (AnyObject, Selector) -> Bool
      let selector = NSSelectorFromString("isAccessibilityElement")
      guard let imp = class_getMethodImplementation(UIView.self, selector) else { return false }
      return unsafeBitCast(imp, to: Getter.self)(host, selector)
    }
    set { _ = newValue }
  }
}

// MARK: - The delegate

// MARK: - React Native's touches

/// Cancels React Native's active touches by toggling the nearest surface touch handler up the
/// tree, so a `Pressable` under the finger gets `onPressOut` and never `onPress`. A recognizer
/// on a descendant view cannot prevent that handler, so UIKit's own gesture arbitration does
/// not do this. The class is looked up by name, so Swift never imports React.
enum NitroUiReactTouches {
  /// Whether a handler was found and toggled.
  @discardableResult
  static func cancel(around view: UIView?) -> Bool {
    var current = view
    while let candidate = current {
      for recognizer in candidate.gestureRecognizers ?? []
      where NSStringFromClass(type(of: recognizer)) == "RCTSurfaceTouchHandler" {
        recognizer.isEnabled = false
        recognizer.isEnabled = true
        return true
      }
      current = candidate.superview
    }
    return false
  }
}

// MARK: - The Hybrid View

final class HybridNitroUiContextMenu: HybridNitroUiContextMenuSpec, RecyclableView {
  private let content = ContextMenuContentView()
  private let controller = ContextMenuController()
  /// The generated component view: the children's parent, and the view the interaction lives
  /// on. Attached once and never detached: every iOS recycle is also a drop, so an
  /// interaction removed at drop would leave the recycled view with no menu.

  // Props, stored raw and applied in `afterUpdate`.
  private var rawRows: [NitroUiMenuRow] = []
  private var menuDirty = false
  private var perfInstanceId: Int32 = nitroUiPerfNoInstance

  // State, main thread only.
  /// Bumped per configuration and written into its `identifier`. Never reset, not even by
  /// a recycle: an end animator that completes after one must not match a new menu.
  /// The `identifier` of the configuration whose menu is up, or `-1`. A close is matched
  /// to it, never to `generation`: UIKit asks for a new configuration as soon as a new
  /// touch begins, which can be during the last menu's dismiss animation.
  private var drawn = "-1"

  private let reportLock = NSLock()
  private var report = "pending"
  /// Whether a test has asked for a report (under `reportLock`). An app never does, so its
  /// ContextMenus never build one.
  private var reportsWanted = false
  /// Reports built (main thread).
  private var reportSeq = 0

  override init() throws {
    try super.init()
    controller.cancelTouches = { NitroUiReactTouches.cancel(around: $0) }
    controller.onStateChange = { [weak self] in self?.publishReport() }
    content.onSuperview = { [weak self] superview in
      self?.attach(to: superview)
    }
  }

  var view: UIView {
    return content
  }

  // MARK: - Props

  var rows: [NitroUiMenuRow] {
    get { rawRows }
    set {
      rawRows = newValue
      controller.entries = parseMenuRows(newValue.map(MenuRowData.init))
      menuDirty = true
    }
  }

  var title: Variant_NullType_String {
    get { controller.title.map { .second($0) } ?? .first(.null) }
    set {
      let next = newValue.asType(String.self)
      guard next != controller.title else { return }
      controller.title = next
      menuDirty = true
    }
  }

  var disabled: Bool {
    get { controller.disabled }
    set { controller.disabled = newValue }
  }

  var previewCornerRadius: Variant_NullType_Double {
    get { controller.previewCornerRadius.map { .second(Double($0)) } ?? .first(.null) }
    set { controller.previewCornerRadius = newValue.asType(Double.self).map { CGFloat($0) } }
  }

  var nuiPerfId: Variant_NullType_Double {
    get { perfInstanceId >= 0 ? .second(Double(perfInstanceId)) : .first(.null) }
    set { perfInstanceId = newValue.asType(Double.self).map { Int32($0) } ?? nitroUiPerfNoInstance }
  }

  private var onSelectCallback: (any Callback<(String), Void>)?
  var onSelect: (any Callback<(String), Void>)? {
    get { onSelectCallback }
    set {
      onSelectCallback = newValue
      controller.select = nitroUiFunction(newValue)
    }
  }

  private var onOpenCallback: (any Callback<(), Void>)?
  var onOpen: (any Callback<(), Void>)? {
    get { onOpenCallback }
    set {
      onOpenCallback = newValue
      controller.open = nitroUiFunction(newValue)
    }
  }

  private var onCloseCallback: (any Callback<(), Void>)?
  var onClose: (any Callback<(), Void>)? {
    get { onCloseCallback }
    set {
      onCloseCallback = newValue
      controller.close = nitroUiFunction(newValue)
    }
  }

  // MARK: - Lifecycle

  func afterUpdate() {
    nitroUiAssertMainThread()
    if controller.isOpen {
      if controller.disabled || controller.actionableRowCount == 0 {
        // A disabled or empty control cannot own a live menu. UIKit ends the menu, and
        // `willEnd` reports the close.
        controller.interaction?.dismissMenu()
      } else if menuDirty {
        // The rows changed while the menu is up: rebuild it in place.
        controller.interaction?.updateVisibleMenu { [weak self] current in
          self?.controller.buildMenu() ?? current
        }
      }
    }
    menuDirty = false
    mark(.propsApplied)
    publishReport()
  }

  func onDropView() {
    nitroUiAssertMainThread()
    // Report the close now, while the app's handler is still connected. The end animator's
    // completion then finds the menu already closed and reports nothing twice.
    if controller.isOpen {
      controller.interaction?.dismissMenu()
      controller.finishClose(generation: controller.openGeneration)
    }
    controller.select = nil
    controller.open = nil
    controller.close = nil
    mark(.dropped)
  }

  func prepareForRecycle() {
    nitroUiAssertMainThread()
    // Close first, ahead of everything else: a recycled view must not come back open.
    controller.interaction?.dismissMenu()
    controller.isOpen = false
    rawRows = []
    controller.entries = []
    controller.title = nil
    controller.disabled = false
    controller.previewCornerRadius = nil
    menuDirty = false
    controller.select = nil
    controller.open = nil
    controller.close = nil
    controller.openGeneration = -1
    controller.opens = 0
    controller.closes = 0
    controller.selects = 0
    controller.configs = 0
    controller.cancels = 0
    controller.lastRadius = -1
    drawn = "-1"
    mark(.recycled)
    perfInstanceId = nitroUiPerfNoInstance
    reportSeq = 0
    reportLock.lock()
    reportsWanted = false
    report = "pending"
    reportLock.unlock()
  }

  // MARK: - Methods

  func nuiTestSelectRow(id: String) throws {
    let run = { [weak self] in self?.controller.applyPick(id) }
    if Thread.isMainThread {
      run()
    } else {
      DispatchQueue.main.async { run() }
    }
  }

  func nuiTestMenuProbe() throws {
    let run = { [weak self] in
      guard let self else { return }
      // Reads what UIKit would be handed, without counting a configuration.
      self.drawn = self.controller.canOpen ? ContextMenuController.describe(self.controller.buildMenu().children) : "nil"
      self.publishReport()
    }
    if Thread.isMainThread {
      run()
    } else {
      DispatchQueue.main.async { run() }
    }
  }

  // MARK: - Pixel probes (test-only)

  private let pixelProbesLock = NSLock()
  private var pixelProbes = 0

  /// The system presents a context menu in a window this process cannot rasterise, so there
  /// is nothing to sample and the report says `no pixels`.
  func nuiTestMenuPixelProbe(color: Double) throws {
    pixelProbesLock.lock()
    pixelProbes += 1
    pixelProbesLock.unlock()
  }

  func nuiTestMenuPixelReport() throws -> String {
    pixelProbesLock.lock()
    let probes = pixelProbes
    pixelProbesLock.unlock()
    return "n=\(probes) no pixels platform=ios"
  }

  func nuiTestContextMenuReport() throws -> String {
    // Nothing builds a report until the first read, which returns the last one built.
    reportLock.lock()
    reportsWanted = true
    let line = report
    reportLock.unlock()
    DispatchQueue.main.async { [weak self] in self?.publishReport() }
    return line
  }

  func nuiTestA11yLongClick() throws {
    // Android only: iOS screen readers reach the menu through UIKit's own action.
  }

  // MARK: - The interaction

  private func attach(to superview: UIView?) {
    guard let superview else { return }
    #if DEBUG
      // Nitro installs this view with `setContentView:` on an `RCTViewComponentView`.
      if let viewClass = NSClassFromString("RCTViewComponentView") {
        assert(superview.isKind(of: viewClass), "ContextMenu: the content view's superview is not a component view")
      }
    #endif
    controller.attach(to: superview)
  }

  // MARK: - Witnesses

  private func mark(_ kind: NitroUiPerfKind) {
    guard perfInstanceId >= 0 else { return }
    NitroUiContextMenuPerf.mark(perfInstanceId, kind.rawValue)
  }

  /// Built on main for JS to read, and only once a test has asked for one.
  private func publishReport() {
    reportLock.lock()
    let wanted = reportsWanted
    reportLock.unlock()
    guard wanted else { return }
    reportSeq += 1
    var kids: [String] = []
    var box = "-1"
    var contentIndex = "-1"
    var attached = 0
    var ax = 0
    if let host = controller.host {
      for subview in host.subviews where subview !== content {
        let frame = subview.frame
        kids.append(
          "\(subview.accessibilityIdentifier ?? "-")@\(fmt(frame.minX)),\(fmt(frame.minY)),"
            + "\(fmt(frame.width)),\(fmt(frame.height))"
        )
      }
      box = "\(fmt(host.bounds.width))x\(fmt(host.bounds.height))"
      contentIndex = "\(host.subviews.firstIndex(of: content) ?? -1)/\(host.subviews.count)"
      attached = host.interactions.contains { $0 === controller.interaction } ? 1 : 0
      ax = host.isAccessibilityElement ? 1 : 0
    }
    let line =
      "open=\(controller.isOpen ? 1 : 0);opens=\(controller.opens);closes=\(controller.closes);selects=\(controller.selects);configs=\(controller.configs);"
      + "cancels=\(controller.cancels);rows=\(controller.actionableRowCount);drawn=\(drawn);title=\(controller.title ?? "-");"
      + "box=\(box);contentIndex=\(contentIndex);interaction=\(attached);ax=\(ax);a11yAction=-1;"
      + "radius=\(controller.lastRadius < 0 ? "-1" : fmt(controller.lastRadius));press=-1;menu=-1;live=-1;arms=-1;armed=-1;"
      + "copies=-1;watchStray=-1;seq=\(reportSeq);"
      // Android's field: iOS has no Android glyph to tint, so it answers `-`.
      + "iconTints=-;kids=\(kids.joined(separator: "|"))"
    reportLock.lock()
    report = line
    reportLock.unlock()
  }

  private func fmt(_ value: CGFloat) -> String {
    return String(format: "%.1f", value)
  }
}
