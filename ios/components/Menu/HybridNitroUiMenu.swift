// The Menu component: SwiftUI's `Menu` with a Button-styled trigger. The control presents
// something, so its host needs view-controller containment.

import NitroModules
import SwiftUI
import UIKit
// The model and content are in `shared/apple/components/Menu/MenuContent.swift`.

final class HybridNitroUiMenu: HybridNitroUiMenuSpec, RecyclableView {
  private let host: NitroSwiftUIHost<MenuContent>

  /// Must match the component name in the generated C++ and Kotlin.
  private static let sizingComponentName = "NitroUiMenu"

  private static let declaresFallback: Bool = {
    NitroUiSizing.setFallback(sizingComponentName, fallbackSize.width, fallbackSize.height, NitroUiSizingPolicy.intrinsic.rawValue)
    return true
  }()

  /// Registers the fallback once per process. Called at startup, because Fabric measures a
  /// Menu's shadow node before it creates any Menu view; `init` calls it as a backstop.
  static func declareFallback() {
    _ = Self.declaresFallback
  }

  /// In points. Button-sized, because the trigger is a Button's box.
  private static let fallbackSize = (width: 74.0, height: 38.0)

  override init() throws {
    host = NitroSwiftUIHost(model: MenuModel())
    try super.init()
    host.wantsContentSize = true
    host.sizingPolicy = .intrinsic
    // A Menu presents something, so its hosting controller needs a view controller to
    // present from.
    host.needsContainment = true
    Self.declareFallback()
  }

  var view: NitroSwiftUIHost<MenuContent> {
    return host
  }

  // MARK: - Props
  // Setters only store and mark dirty; everything is applied in `afterUpdate()`.

  var title: String {
    get { model.title }
    set {
      guard newValue != model.title else { return }
      model.title = newValue
      host.markDirty()
      // A different string is a different trigger width, and nothing else notices.
      host.noteContentSizeMayHaveChanged()
    }
  }

  var variant: String {
    get { model.variant.rawValue }
    set {
      let next = ButtonVariant(rawValue: newValue) ?? .filled
      guard next != model.variant else { return }
      model.variant = next
      host.markDirty()
      host.noteContentSizeMayHaveChanged()
    }
  }

  var size: String {
    get { model.scale.rawValue }
    set {
      let next = ButtonScale(rawValue: newValue) ?? .medium
      guard next != model.scale else { return }
      model.scale = next
      host.markDirty()
      host.noteContentSizeMayHaveChanged()
    }
  }

  var disabled: Bool {
    get { model.disabled }
    set {
      guard newValue != model.disabled else { return }
      model.disabled = newValue
      // Repaints only: a disabled control is the same size. On iOS this does not close an
      // open menu: SwiftUI owns its `Menu`'s open state and gives no signal that one is open.
      host.markDirty()
    }
  }

  /// Kept only for the getter: the model holds the parsed entries.
  private var rawRows: [NitroUiMenuRow] = []
  var rows: [NitroUiMenuRow] {
    get { rawRows }
    set {
      // No equality guard: the generated struct's `operator==` is C++ and invisible to Swift.
      // Nitro compares the converted values first and does not call this setter when nothing
      // changed.
      rawRows = newValue
      model.entries = parseMenuRows(newValue.map(MenuRowData.init))
      // The items live in a popup, so the trigger's size does not change.
      host.markDirty()
    }
  }

  var tintColor: Variant_NullType_Double {
    get {
      guard let tint = model.tint else { return .first(.null) }
      return .second(tint.nitroUiARGBValue)
    }
    set {
      let next = newValue.asType(Double.self).flatMap(UIColor.init(nitroUiARGB:))
      guard next != model.tint else { return }
      model.tint = next
      host.markDirty()
    }
  }

  var systemImage: Variant_NullType_String {
    get { model.systemImage.map { .second($0) } ?? .first(.null) }
    set {
      let next = newValue.asType(String.self)
      guard next != model.systemImage else { return }
      // Only a name that resolves to a symbol reaches the content.
      model.systemImage = next.flatMap { UIImage(systemName: $0) == nil ? nil : $0 }
      host.markDirty()
      host.noteContentSizeMayHaveChanged()
    }
  }

  /// Android only. Stored so the getter answers, without `markDirty()`: nothing draws it.
  var androidIcon: Variant_NullType_String {
    get { model.androidIcon.map { .second($0) } ?? .first(.null) }
    set { model.androidIcon = newValue.asType(String.self) }
  }

  var hasPrimaryAction: Bool {
    get { model.hasPrimaryAction }
    set {
      guard newValue != model.hasPrimaryAction else { return }
      model.hasPrimaryAction = newValue
      // A different `init` is a different view structure, but the same box.
      host.markDirty()
    }
  }

  var testID: Variant_NullType_String {
    get { model.testID.map { .second($0) } ?? .first(.null) }
    set {
      // Nothing to apply: React Native already puts `testID` on the component view as
      // `accessibilityIdentifier`.
      model.testID = newValue.asType(String.self)
    }
  }

  var accessibilityLabel: Variant_NullType_String {
    get {
      guard let label = model.accessibilityLabel else { return .first(.null) }
      return .second(label)
    }
    set {
      // The label is on the SwiftUI element, so it needs a commit to reach VoiceOver.
      let next = newValue.asType(String.self)
      guard next != model.accessibilityLabel else { return }
      model.accessibilityLabel = next
      host.markDirty()
    }
  }

  var nuiPerfId: Variant_NullType_Double {
    get {
      guard host.perfInstanceId >= 0 else { return .first(.null) }
      return .second(Double(host.perfInstanceId))
    }
    set { host.perfInstanceId = newValue.asType(Double.self).map { Int32($0) } ?? nitroUiPerfNoInstance }
  }

  var nuiSizingKey: String {
    get { model.sizingKey }
    set {
      guard newValue != model.sizingKey else { return }
      model.sizingKey = newValue
      // A new key may measure exactly what the old one did, and the host would drop that
      // report as a duplicate.
      host.noteSizingKeyChanged()
    }
  }

  var nuiSizingId: Double {
    get { Double(host.sizingInstanceId) }
    set { host.sizingInstanceId = Int64(newValue) }
  }

  private var onSelectCallback: (any Callback<(String), Void>)?
  var onSelect: (any Callback<(String), Void>)? {
    get { onSelectCallback }
    set {
      onSelectCallback = newValue
      model.onSelect = nitroUiFunction(newValue)
    }
  }

  /// Never called on iOS. SwiftUI's `Menu` has no expansion binding, and the system presents
  /// the menu outside our hosting controller, so nothing here can see it open.
  /// `.onAppear`/`.onDisappear` on the menu's content do not work either: the content's
  /// identity survives the presentation, so appear fires once and disappear never.
  private var onOpenCallback: (any Callback<(), Void>)?
  var onOpen: (any Callback<(), Void>)? {
    get { onOpenCallback }
    set {
      onOpenCallback = newValue
      model.onOpen = nitroUiFunction(newValue)
    }
  }

  /// Never called on iOS, like `onOpen`.
  private var onCloseCallback: (any Callback<(), Void>)?
  var onClose: (any Callback<(), Void>)? {
    get { onCloseCallback }
    set {
      onCloseCallback = newValue
      model.onClose = nitroUiFunction(newValue)
    }
  }

  private var primaryActionCallback: (any Callback<(), Void>)?
  var primaryAction: (any Callback<(), Void>)? {
    get { primaryActionCallback }
    set {
      primaryActionCallback = newValue
      model.primaryAction = nitroUiFunction(newValue)
    }
  }

  // MARK: - Lifecycle

  func afterUpdate() {
    host.commit()
  }

  func prepareForRecycle() {
    model.title = ""
    model.variant = .filled
    model.scale = .medium
    model.disabled = false
    model.tint = nil
    model.systemImage = nil
    model.androidIcon = nil
    rawRows = []
    model.entries = []
    model.hasPrimaryAction = false
    model.testID = nil
    model.accessibilityLabel = nil
    model.sizingKey = ""
    model.onSelect = nil
    model.onOpen = nil
    model.onClose = nil
    model.primaryAction = nil
    // A probe's answer describes the previous owner's menu.
    storeDrawn("-1")
    host.prepareForRecycle()
  }

  func onDropView() {
    model.onSelect = nil
    model.onOpen = nil
    model.onClose = nil
    model.primaryAction = nil
    host.drop()
  }

  // MARK: - Methods

  /// Reads the host's cache: this can be called from JS, and SwiftUI may only be measured
  /// on main.
  func measureContent() throws -> NitroUiMenuSize {
    guard let size = host.contentSize else {
      return NitroUiMenuSize(width: 0, height: 0)
    }
    return NitroUiMenuSize(width: Double(size.width), height: Double(size.height))
  }

  /// Test-only: picks one row by id, because an iOS menu is presented by the system outside
  /// the app window, where injected touches do not reach. Runs on main, as a real pick does.
  func nuiTestSelectRow(id: String) throws {
    let model = host.model
    let run = { model.applyPick(id) }
    if Thread.isMainThread {
      run()
    } else {
      DispatchQueue.main.async { run() }
    }
  }

  /// Test-only. iOS hands the menu to the system's presentation, and a `primaryAction` is a
  /// gesture on one button, so the popup and split-trigger fields answer `-1` ("not
  /// measurable here"). `rows` is the model's count, and `drawn` is what
  /// `nuiTestMenuProbe()` last read from UIKit.
  func nuiTestMenuReport() throws -> String {
    return "expanded=-1;live=-1;anchor=-1,-1,-1,-1;menu=-1,-1,-1,-1"
      + ";rows=\(host.model.actionableRowCount);drawn=\(readDrawn())"
      + ";split=-1;leading=-1,-1,-1,-1;trailing=-1,-1,-1,-1"
      // Android's field: iOS has no Android glyph to tint, so it answers `-`.
      + ";iconTints=-"
  }

  /// Test-only: opens the menu, copies the tree UIKit built for it, and closes it, in one
  /// main-thread turn. SwiftUI only fills in the trigger's `UIMenu` when the menu is
  /// presented. The answer is stored for `nuiTestMenuReport()` rather than returned, so JS
  /// never waits on the main thread.
  func nuiTestMenuProbe() throws {
    let run = { [weak self] in
      guard let self else { return }
      self.storeDrawn(self.probeDrawnMenu())
    }
    if Thread.isMainThread {
      run()
    } else {
      DispatchQueue.main.async { run() }
    }
  }

  // MARK: - Pixel probes (test-only)

  private let probesLock = NSLock()
  private var triggerProbes = 0
  private var menuProbes = 0

  /// iOS has no Android icon glyph in its trigger to sample, so the report says `no pixels`,
  /// which the tests treat as a failure.
  func nuiTestPixelProbe(color: Double) throws {
    probesLock.lock()
    triggerProbes += 1
    probesLock.unlock()
  }

  func nuiTestPixelReport() throws -> String {
    probesLock.lock()
    let probes = triggerProbes
    probesLock.unlock()
    return "n=\(probes) no pixels platform=ios"
  }

  /// The system presents the menu in a window this process cannot rasterise, so there is
  /// nothing to sample and the report says `no pixels`.
  func nuiTestMenuPixelProbe(color: Double) throws {
    probesLock.lock()
    menuProbes += 1
    probesLock.unlock()
  }

  func nuiTestMenuPixelReport() throws -> String {
    probesLock.lock()
    let probes = menuProbes
    probesLock.unlock()
    return "n=\(probes) no pixels platform=ios"
  }

  /// The probe's last answer, or `-1` before there is one.
  private var drawn = "-1"
  /// `drawn` is written on main and read from JS.
  private let drawnLock = NSLock()

  private func storeDrawn(_ value: String) {
    drawnLock.lock()
    drawn = value
    drawnLock.unlock()
  }

  private func readDrawn() -> String {
    drawnLock.lock()
    defer { drawnLock.unlock() }
    return drawn
  }

  /// What UIKit holds for this trigger, as the spec's `drawn` tree, or `-1`.
  private func probeDrawnMenu() -> String {
    nitroUiAssertMainThread()
    // A trigger with a `primaryAction` acts on a tap rather than opening, and a disabled one
    // does nothing.
    guard #available(iOS 17.4, *), !model.hasPrimaryAction, !model.disabled,
      let button = Self.menuButton(in: host), button.showsMenuAsPrimaryAction
    else { return "-1" }
    button.performPrimaryAction()
    let tree = button.menu.map { Self.describe($0.children) } ?? "-1"
    button.contextMenuInteraction?.dismissMenu()
    return tree
  }

  /// The trigger's `UIButton`, matched by public API (a button whose `menu` is set) rather
  /// than by SwiftUI's private class name.
  private static func menuButton(in view: UIView) -> UIButton? {
    if let button = view as? UIButton, button.menu != nil { return button }
    for child in view.subviews {
      if let found = menuButton(in: child) { return found }
    }
    return nil
  }

  /// `@<subtitle>` for an action that has one. The getter is iOS 16+; before that the mark
  /// is left off.
  private static func subtitleMark(_ action: UIAction) -> String {
    guard #available(iOS 16.0, *), let subtitle = action.subtitle, !subtitle.isEmpty
    else { return "" }
    return "@\(subtitle)"
  }

  private static func describe(_ elements: [UIMenuElement]) -> String {
    elements.map { element -> String in
      if let menu = element as? UIMenu {
        let rows = describe(menu.children)
        return menu.options.contains(.displayInline)
          ? "(\(menu.title):\(rows))"
          : "{\(menu.title):\(rows)}"
      }
      if let action = element as? UIAction {
        return action.title
          + Self.subtitleMark(action)
          + (action.state == .on ? "+" : "")
          + (action.attributes.contains(.destructive) ? "!" : "")
          + (action.attributes.contains(.disabled) ? "~" : "")
      }
      return "?"
    }
    .joined(separator: ",")
  }

  private var model: MenuModel {
    return host.model
  }
}

extension MenuRowData {
  /// Reads React Native's row; the parsing itself is shared (`MenuContent.swift`).
  init(_ row: NitroUiMenuRow) {
    self.init(
      id: row.id,
      kind: row.kind,
      title: row.title,
      parentId: row.parentId?.asType(String.self),
      disabled: row.disabled,
      destructive: row.destructive,
      systemImage: row.systemImage?.asType(String.self),
      androidIcon: row.androidIcon?.asType(String.self),
      subtitle: row.subtitle?.asType(String.self),
      checked: row.checked?.asType(Bool.self)
    )
  }
}
