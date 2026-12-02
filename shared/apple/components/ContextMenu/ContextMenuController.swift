// ContextMenu's interaction: the menu built from the rows, and the open/close bookkeeping UIKit's
// callbacks drive. Shared by the React Native and NitroUI hosts, which own the view it is on.

import UIKit

/// The interaction's delegate: a separate object the Hybrid owns, because the interaction
/// holds its delegate weakly.
final class ContextMenuInteractionDelegate: NSObject, UIContextMenuInteractionDelegate {
  weak var owner: ContextMenuController?

  func contextMenuInteraction(
    _ interaction: UIContextMenuInteraction,
    configurationForMenuAtLocation location: CGPoint
  ) -> UIContextMenuConfiguration? {
    return owner?.configuration(at: location)
  }

  func contextMenuInteraction(
    _ interaction: UIContextMenuInteraction,
    willDisplayMenuFor configuration: UIContextMenuConfiguration,
    animator: UIContextMenuInteractionAnimating?
  ) {
    owner?.willDisplay(configuration)
  }

  func contextMenuInteraction(
    _ interaction: UIContextMenuInteraction,
    willEndFor configuration: UIContextMenuConfiguration,
    animator: UIContextMenuInteractionAnimating?
  ) {
    owner?.willEnd(configuration, animator: animator)
  }

  @available(iOS 16.0, *)
  func contextMenuInteraction(
    _ interaction: UIContextMenuInteraction,
    configuration: UIContextMenuConfiguration,
    highlightPreviewForItemWithIdentifier identifier: NSCopying
  ) -> UITargetedPreview? {
    return owner?.targetedPreview()
  }

  @available(iOS 16.0, *)
  func contextMenuInteraction(
    _ interaction: UIContextMenuInteraction,
    configuration: UIContextMenuConfiguration,
    dismissalPreviewForItemWithIdentifier identifier: NSCopying
  ) -> UITargetedPreview? {
    return owner?.targetedPreview()
  }

  // The iOS 13-15 names of the two above: the podspec floor is 15.1.
  func contextMenuInteraction(
    _ interaction: UIContextMenuInteraction,
    previewForHighlightingMenuWithConfiguration configuration: UIContextMenuConfiguration
  ) -> UITargetedPreview? {
    return owner?.targetedPreview()
  }

  func contextMenuInteraction(
    _ interaction: UIContextMenuInteraction,
    previewForDismissingMenuWithConfiguration configuration: UIContextMenuConfiguration
  ) -> UITargetedPreview? {
    return owner?.targetedPreview()
  }
}

/// Owns a `UIContextMenuInteraction` on a host view.
final class ContextMenuController {
  let menuDelegate = ContextMenuInteractionDelegate()
  private(set) weak var host: UIView?
  private(set) var interaction: UIContextMenuInteraction?

  var entries: [MenuTopEntry] = []
  var title: String?
  var disabled = false
  /// The preview's corner radius; `nil` for square.
  var previewCornerRadius: CGFloat?
  var select: ((String) -> Void)?
  var open: (() -> Void)?
  var close: (() -> Void)?
  /// Called when the menu opens, with the host: the React Native host cancels React's touches.
  /// Returns whether it cancelled any.
  var cancelTouches: ((UIView?) -> Bool)?
  /// Called after a state change a test report would show.
  var onStateChange: (() -> Void)?

  // State, main thread only.
  var isOpen = false
  var generation = 0
  var openGeneration = -1
  var opens = 0
  var closes = 0
  var selects = 0
  var configs = 0
  var cancels = 0
  var lastRadius: CGFloat = -1

  init() {
    menuDelegate.owner = self
  }

  // MARK: - The interaction

  func attach(to superview: UIView?) {
    guard let superview, host !== superview else { return }
    if let interaction, let old = host {
      old.removeInteraction(interaction)
    }
    host = superview
    let made = UIContextMenuInteraction(delegate: menuDelegate)
    superview.addInteraction(made)
    interaction = made
    onStateChange?()
  }

  var canOpen: Bool {
    return !disabled && actionableRowCount > 0
  }

  func configuration(at location: CGPoint) -> UIContextMenuConfiguration? {
    configs += 1
    // `nil`: no highlight starts, and the children keep the gesture.
    guard canOpen else { return nil }
    generation += 1
    let configuration = UIContextMenuConfiguration(
      identifier: NSNumber(value: generation),
      previewProvider: nil
    ) { [weak self] _ in
      self?.buildMenu()
    }
    if #available(iOS 16.0, *) {
      // `group`'s order, as on Android. `.priority` keeps the first row nearest the
      // finger, which reverses a menu that opens above it.
      configuration.preferredMenuElementOrder = .fixed
    }
    return configuration
  }

  func willDisplay(_ configuration: UIContextMenuConfiguration) {
    // First the cancel, so the `Pressable` under the finger never presses for this hold.
    if cancelTouches?(host) == true {
      cancels += 1
    }
    let showing = Self.menuId(of: configuration)
    if isOpen {
      guard showing != openGeneration else { return }
      // A new menu before the last one's end animator completed: that close is due now,
      // so every `onOpen` still has its one `onClose`, in order.
      finishClose(generation: openGeneration)
    }
    isOpen = true
    openGeneration = showing
    opens += 1
    open?()
    onStateChange?()
  }

  func willEnd(
    _ configuration: UIContextMenuConfiguration,
    animator: UIContextMenuInteractionAnimating?
  ) {
    // The configuration that ended, not the latest one asked for. UIKit calls a row's handler
    // before this, and the close fires from the animator's completion, so a pick reports
    // `onSelect` then `onClose`.
    let ending = Self.menuId(of: configuration)
    if let animator {
      animator.addCompletion { [weak self] in
        self?.finishClose(generation: ending)
      }
    } else {
      // No animator: the next main-queue turn, which still comes after a row's handler.
      // Not a thread hop - both callbacks are UIKit's, on main.
      DispatchQueue.main.async { [weak self] in
        self?.finishClose(generation: ending)
      }
    }
  }

  func finishClose(generation ending: Int) {
    guard isOpen, ending == openGeneration else { return }
    isOpen = false
    openGeneration = -1
    closes += 1
    close?()
    onStateChange?()
  }

  static func menuId(of configuration: UIContextMenuConfiguration) -> Int {
    return (configuration.identifier as? NSNumber)?.intValue ?? -1
  }

  func targetedPreview() -> UITargetedPreview? {
    guard let host, host.window != nil else { return nil }
    let parameters = UIPreviewParameters()
    // The style's radius, never the layer's: React Native draws a visible border in a layer
    // of its own and leaves `layer.cornerRadius` at 0.
    let radius = min(previewCornerRadius ?? 0, min(host.bounds.width, host.bounds.height) / 2)
    parameters.visiblePath = UIBezierPath(roundedRect: host.bounds, cornerRadius: radius)
    lastRadius = radius
    return UITargetedPreview(view: host, parameters: parameters)
  }

  // MARK: - Picks

  func applyPick(_ id: String) {
    nitroUiAssertMainThread()
    if !disabled, let row = actionableRow(id: id), !row.disabled {
      selects += 1
      select?(row.id)
    }
    // A pick ends the menu whichever way it was refused, as a row press does; `willEnd`
    // reports the close after the choice.
    if isOpen {
      interaction?.dismissMenu()
    }
    onStateChange?()
  }

  func actionableRow(id: String) -> MenuActionItem? {
    for entry in entries {
      switch entry {
      case .action(let item):
        if item.id == id { return item }
      case .submenu(let submenu):
        if let item = submenu.items.first(where: { $0.id == id }) { return item }
      case .section(let section):
        if let item = section.items.first(where: { $0.id == id }) { return item }
      }
    }
    return nil
  }

  var actionableRowCount: Int {
    var count = 0
    for entry in entries {
      switch entry {
      case .action: count += 1
      case .submenu(let submenu): count += submenu.items.count
      case .section(let section): count += section.items.count
      }
    }
    return count
  }

  // MARK: - The menu

  /// A submenu nests, a section is an inline group (titled or not), and the root carries
  /// `title`.
  func buildMenu() -> UIMenu {
    var top: [UIMenuElement] = []
    for entry in entries {
      switch entry {
      case .action(let item):
        top.append(action(item))
      case .submenu(let submenu):
        top.append(
          UIMenu(
            title: submenu.title,
            image: submenu.systemImage.flatMap { UIImage(systemName: $0) },
            children: submenu.items.map(action)
          )
        )
      case .section(let section):
        top.append(
          UIMenu(title: section.title ?? "", options: .displayInline, children: section.items.map(action))
        )
      }
    }
    return UIMenu(title: title ?? "", children: top)
  }

  func action(_ item: MenuActionItem) -> UIAction {
    var attributes: UIMenuElement.Attributes = []
    if item.destructive { attributes.insert(.destructive) }
    if item.disabled { attributes.insert(.disabled) }
    let id = item.id
    // A `checked` row draws its check through `state`. A pick only reports the id; the app
    // sends the next `checked`.
    return UIAction(
      title: item.title,
      subtitle: item.subtitle,
      image: item.systemImage.flatMap { UIImage(systemName: $0) },
      identifier: UIAction.Identifier(id),
      attributes: attributes,
      state: item.checked == true ? .on : .off
    ) { [weak self] _ in
      self?.applyPick(id)
    }
  }

  /// `@<subtitle>` for an action that has one. The getter is iOS 16+; before that the mark
  /// is left off.
  static func subtitleMark(_ action: UIAction) -> String {
    guard #available(iOS 16.0, *), let subtitle = action.subtitle, !subtitle.isEmpty
    else { return "" }
    return "@\(subtitle)"
  }

  static func describe(_ elements: [UIMenuElement]) -> String {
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
}
