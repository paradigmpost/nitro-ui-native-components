// The Menu's model and SwiftUI content, shared by the React Native and NitroUI hosts.

import Combine
import SwiftUI
import UIKit

/// The wrapper sends one flat, ordered array: a submenu's items and a section's rows follow
/// their parent and name it in `parentId`. Nesting is one level deep.
enum MenuRowKind: String {
  case action
  case submenu
  case section
}

/// A pickable row, as the content draws it.
struct MenuActionItem {
  let id: String
  let title: String
  let disabled: Bool
  let destructive: Bool
  /// A symbol name already checked to resolve; `nil` renders no icon.
  let systemImage: String?
  /// The row's second line (`UIAction.subtitle`), or `nil` for none.
  let subtitle: String?
  /// `nil` for a plain row; otherwise the row is a menu toggle in this state.
  let checked: Bool?
}

/// A row that opens a second-level menu.
struct MenuSubmenuItem {
  let id: String
  let title: String
  let systemImage: String?
  let items: [MenuActionItem]
}

/// A group with an optional header. `title == nil` is a `Section` with no header.
struct MenuSectionItem {
  let id: String
  let title: String?
  let items: [MenuActionItem]
}

/// One top-level entry of the menu.
enum MenuTopEntry {
  case action(MenuActionItem)
  case submenu(MenuSubmenuItem)
  case section(MenuSectionItem)
}

/// Parses the wrapper's flat array once, in the `rows` setter rather than in `body`, which
/// can run on any commit.
/// One row of a menu as JS describes it: what each host's generated row type is read into.
struct MenuRowData {
  var id: String
  var kind: String
  var title: String
  var parentId: String?
  var disabled: Bool
  var destructive: Bool
  var systemImage: String?
  var androidIcon: String?
  var subtitle: String?
  var checked: Bool?
}

func parseMenuRows(_ rows: [MenuRowData]) -> [MenuTopEntry] {
  var children: [String: [MenuActionItem]] = [:]
  var top: [MenuTopEntry] = []

  func action(_ row: MenuRowData) -> MenuActionItem {
    MenuActionItem(
      id: row.id,
      title: row.title,
      disabled: row.disabled,
      destructive: row.destructive,
      // A name that does not resolve would draw the missing-symbol placeholder.
      systemImage: row.systemImage
        .flatMap { UIImage(systemName: $0) == nil ? nil : $0 },
      subtitle: row.subtitle.flatMap { $0.isEmpty ? nil : $0 },
      checked: row.checked
    )
  }

  // Children first, in the order they arrive, so a parent can take its rows as a
  // group. An unknown `parentId` is not dropped - it reads as a top-level row.
  for row in rows {
    guard let parentId = row.parentId else { continue }
    children[parentId, default: []].append(action(row))
  }

  for row in rows {
    let kind = MenuRowKind(rawValue: row.kind)
    guard row.parentId == nil else { continue }
    switch kind {
    case .action:
      top.append(.action(action(row)))
    case .submenu:
      top.append(
        .submenu(
          MenuSubmenuItem(
            id: row.id,
            title: row.title,
            systemImage: row.systemImage
              .flatMap { UIImage(systemName: $0) == nil ? nil : $0 },
            items: children[row.id] ?? []
          )
        )
      )
    case .section:
      top.append(
        .section(
          MenuSectionItem(
            id: row.id,
            title: row.title.isEmpty ? nil : row.title,
            items: children[row.id] ?? []
          )
        )
      )
    case .none:
      // An unknown kind draws nothing: a row rendered as the wrong thing is worse than a
      // missing one.
      break
    }
  }
  return top
}

final class MenuModel: NitroUiModel {
  var title: String = ""
  var variant: ButtonVariant = .filled
  var scale: ButtonScale = .medium
  var disabled = false
  var tint: UIColor?
  var systemImage: String?
  /// The Android icon string. Stored, never drawn.
  var androidIcon: String?
  /// The flattened items, as the content draws them.
  var entries: [MenuTopEntry] = []
  /// Whether the caller passed a `primaryAction` (tap acts, long-press opens).
  var hasPrimaryAction = false
  var testID: String?
  var accessibilityLabel: String?
  var sizingKey = ""
  /// Receives the picked row's id.
  var onSelect: ((String) -> Void)?
  /// Never called on iOS: SwiftUI's `Menu` does not report when it opens or closes.
  var onOpen: (() -> Void)?
  var onClose: (() -> Void)?
  var primaryAction: (() -> Void)?

  /// How many rows a pick can name.
  var actionableRowCount: Int {
    var count = 0
    for entry in entries {
      switch entry {
      case .action:
        count += 1
      case .submenu(let submenu):
        count += submenu.items.count
      case .section(let section):
        count += section.items.count
      }
    }
    return count
  }

  /// Look up a pickable row by id - `nil` for a submenu, a section, or a row that
  /// does not exist.
  func actionableRow(id: String) -> MenuActionItem? {
    for entry in entries {
      switch entry {
      case .action(let item) where item.id == id:
        return item
      case .submenu(let submenu):
        if let found = submenu.items.first(where: { $0.id == id }) { return found }
      case .section(let section):
        if let found = section.items.first(where: { $0.id == id }) { return found }
      default:
        continue
      }
    }
    return nil
  }

  /// A disabled row cannot be picked. A menu has no value to store, so a pick is only
  /// reported.
  func applyPick(_ id: String) {
    guard let row = actionableRow(id: id), !row.disabled else { return }
    onSelect?(row.id)
  }

  override init() {
    super.init()
  }
}

struct MenuContent: NitroUIContent {
  @ObservedObject private var model: MenuModel

  init(model: MenuModel) {
    self.model = model
  }

  var body: some View {
    styledMenu
      // Without this the trigger draws the system's chevron and is no longer a Button's size.
      .menuIndicator(.hidden)
      .controlSize(model.scale.controlSize)
      .disabled(model.disabled)
      .modifier(OptionalMenuTint(color: model.tint))
      .modifier(OptionalMenuAccessibility(label: model.accessibilityLabel))
  }

  /// The trigger with Button's styling, one branch per variant.
  ///
  /// `.menuStyle(.button)` makes the label a button, but that button's style is a separate
  /// environment value: without a `.buttonStyle` it is borderless and the box is only the
  /// title's text. The system draws the menu's rows itself, so the style does not reach them.
  @ViewBuilder private var styledMenu: some View {
    switch model.variant {
    case .filled:
      menu.buttonStyle(.borderedProminent)
    case .tonal:
      menu.buttonStyle(.bordered)
    case .outlined:
      menu
        .buttonStyle(.bordered)
        .buttonBorderShape(.capsule)
        .overlay(
          Capsule()
            .strokeBorder(Color(UIColor.separator), lineWidth: 1)
        )
    case .text:
      menu.buttonStyle(.borderless)
    case .elevated:
      menu.buttonStyle(.borderedProminent)
    }
  }

  /// `primaryAction` is a different `init` and so a different view structure, hence a branch
  /// rather than a runtime value. `.menuStyle(.button)` is iOS 16; below it the trigger has
  /// SwiftUI's default menu look.
  @ViewBuilder private var menu: some View {
    if model.hasPrimaryAction, let primaryAction = model.primaryAction {
      if #available(iOS 16.0, *) {
        Menu(content: rows, label: trigger, primaryAction: primaryAction)
          .menuStyle(.button)
      } else {
        Menu(content: rows, label: trigger, primaryAction: primaryAction)
      }
    } else {
      if #available(iOS 16.0, *) {
        Menu(content: rows, label: trigger)
          .menuStyle(.button)
      } else {
        Menu(content: rows, label: trigger)
      }
    }
  }

  /// The same label composition as Button's, so the trigger measures as a Button does.
  private func trigger() -> some View {
    Group {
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
  }

  /// `id: \.offset`: keyed by the caller's ids, a re-ordered list would be rebuilt and a
  /// duplicate id would break the `ForEach`.
  private func rows() -> some View {
    ForEach(Array(model.entries.enumerated()), id: \.offset) { _, entry in
      switch entry {
      case .action(let item):
        rowButton(item)
      case .submenu(let submenu):
        // Nesting is one level deep, so a submenu's content is a plain `ForEach`.
        Menu {
          ForEach(Array(submenu.items.enumerated()), id: \.offset) { _, item in
            rowButton(item)
          }
        } label: {
          if let systemImage = submenu.systemImage {
            Label(submenu.title, systemImage: systemImage)
          } else {
            Text(submenu.title)
          }
        }
      case .section(let section):
        // SwiftUI turns a `Section` into an inline `UIMenu`, which UIKit already separates
        // from its neighbours. An untitled section must get no header at all: given a
        // `Divider()` as its header, SwiftUI builds an inline menu with no children.
        if let title = section.title {
          Section(header: Text(title)) {
            ForEach(Array(section.items.enumerated()), id: \.offset) { _, item in
              rowButton(item)
            }
          }
        } else {
          Section {
            ForEach(Array(section.items.enumerated()), id: \.offset) { _, item in
              rowButton(item)
            }
          }
        }
      }
    }
  }

  /// A row with a `checked` is a `Toggle`, which SwiftUI turns into a menu action with a
  /// check. Its binding reads the prop and a flip is a pick; the app sends the next
  /// `checked`. A `Toggle` takes no role, so a checkable row is never drawn destructive.
  @ViewBuilder
  private func rowButton(_ item: MenuActionItem) -> some View {
    if let checked = item.checked {
      Toggle(
        isOn: Binding(get: { checked }, set: { _ in model.applyPick(item.id) })
      ) {
        rowLabel(item)
      }
      .disabled(item.disabled)
    } else {
      Button(
        role: item.destructive ? .destructive : nil,
        action: { model.applyPick(item.id) }
      ) {
        rowLabel(item)
      }
      .disabled(item.disabled)
    }
  }

  /// The subtitle is a second `Text`, which SwiftUI turns into the menu action's `subtitle`.
  @ViewBuilder
  private func rowLabel(_ item: MenuActionItem) -> some View {
    if let systemImage = item.systemImage {
      Label {
        rowTexts(item)
      } icon: {
        Image(systemName: systemImage)
      }
    } else {
      rowTexts(item)
    }
  }

  @ViewBuilder
  private func rowTexts(_ item: MenuActionItem) -> some View {
    Text(item.title)
    if let subtitle = item.subtitle {
      Text(subtitle)
    }
  }

}

/// `.tint()` has no "unset" form, so it is applied only when a colour is set.
private struct OptionalMenuTint: ViewModifier {
  let color: UIColor?

  func body(content: Content) -> some View {
    if let color {
      content.tint(Color(color))
    } else {
      content
    }
  }
}

/// An empty `accessibilityLabel(_:)` would silence the trigger's own label (its title), so
/// it is applied only when set. `testID` is not applied here: React Native already puts it
/// on the component view, and a second copy would match a testID query twice.
private struct OptionalMenuAccessibility: ViewModifier {
  let label: String?

  func body(content: Content) -> some View {
    if let label {
      content.accessibilityLabel(label)
    } else {
      content
    }
  }
}
