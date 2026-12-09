// The menu's rows: the flat array JS sends, parsed into the entries ContextMenuController builds
// its UIMenu from. Copied from react-native-nitro-ui's shared Menu model (`MenuContent.swift`),
// without the Menu button's SwiftUI model.

import UIKit

extension MenuRowData {
  init(_ row: NativeMenuRow) {
    self.init(
      id: row.id,
      kind: row.kind,
      title: row.title,
      parentId: row.parentId,
      disabled: row.disabled,
      destructive: row.destructive,
      systemImage: row.systemImage,
      androidIcon: row.androidIcon,
      subtitle: row.subtitle,
      checked: row.checked
    )
  }
}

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
