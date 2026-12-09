package com.margelo.nitro.contextmenu

// The menu's rows: parsed from the flat array JS sends, grouped as the popup lists them, and each
// row's icon.

internal data class MenuActionItem(
  val id: String,
  val title: String,
  val disabled: Boolean,
  val destructive: Boolean,
  val subtitle: String? = null,
  /** `null` for a plain row; otherwise a checkable row, and whether it is checked. */
  val checked: Boolean? = null,
  /**
   * The wire string (a drawable name or a `url:` string), never the artwork: this class is
   * compared by value. [MenuRowIcons] resolves it.
   */
  val androidIcon: String? = null,
)

/** Drawn inline on Android, as a titled group. */
internal data class MenuSubmenuItem(
  val id: String,
  val title: String,
  val items: List<MenuActionItem>,
)

/** A group with an optional header. A null [title] is a group with no label. */
internal data class MenuSectionItem(
  val id: String,
  val title: String?,
  val items: List<MenuActionItem>,
)

internal sealed class MenuEntry {
  data class Action(
    val item: MenuActionItem,
  ) : MenuEntry()

  data class Submenu(
    val item: MenuSubmenuItem,
  ) : MenuEntry()

  data class Section(
    val item: MenuSectionItem,
  ) : MenuEntry()
}

/** One group of the popup: divided from the others, with an optional label over its rows. */
internal data class MenuGroupItem(
  /** Stable within one menu: the section's or submenu's id, or `actions:<n>`. */
  val key: String,
  val title: String?,
  val items: List<MenuActionItem>,
)

/**
 * Adjacent top-level actions share one untitled group; each submenu and section is its own.
 * A group with neither a title nor a row is dropped.
 */
internal fun menuGroupsOf(entries: List<MenuEntry>): List<MenuGroupItem> {
  val groups = ArrayList<MenuGroupItem>()
  var loose: MutableList<MenuActionItem>? = null

  fun flush() {
    val rows = loose ?: return
    groups.add(MenuGroupItem(key = "actions:${groups.size}", title = null, items = rows))
    loose = null
  }

  fun add(
    key: String,
    title: String?,
    items: List<MenuActionItem>,
  ) {
    flush()
    if (title != null || items.isNotEmpty()) {
      groups.add(MenuGroupItem(key = key, title = title, items = items))
    }
  }
  for (entry in entries) {
    when (entry) {
      is MenuEntry.Action -> {
        val rows = loose ?: mutableListOf<MenuActionItem>().also { loose = it }
        rows.add(entry.item)
      }
      is MenuEntry.Submenu -> add(entry.item.id, entry.item.title, entry.item.items)
      is MenuEntry.Section -> add(entry.item.id, entry.item.title, entry.item.items)
    }
  }
  flush()
  return groups
}

/**
 * One [NitroUiIconSlot] per row, keyed by row id. [apply] runs from `afterUpdate()`, the
 * only place artwork may be resolved: a lookup can take a lock or open a socket. A removed
 * row's slot is reset, which retires a file load still in flight.
 */
internal class MenuRowIcons(
  /** Called on the main thread when a row's file arrives. */
  private val onLoaded: () -> Unit,
) {
  private var slots: Map<String, NitroUiIconSlot> = emptyMap()

  /** [items] is every row's `(id, androidIcon)` pair in menu order. */
  fun apply(
    items: List<Pair<String, String?>>,
    artwork: NitroUiIconArtwork,
  ) {
    val next = HashMap<String, NitroUiIconSlot>(items.size)
    for ((id, raw) in items) {
      if (raw == null) {
        continue
      }
      // A row keeps its slot and its loaded artwork.
      val slot = next.getOrPut(id) { slots[id] ?: NitroUiIconSlot(onLoaded) }
      slot.resolve(raw, artwork)
    }
    for ((id, slot) in slots) {
      if (!next.containsKey(id)) {
        slot.reset()
      }
    }
    slots = next
  }

  fun contentOf(
    id: String,
  ): NitroUiIconContent = slots[id]?.content ?: NitroUiIconContent.Absent

  fun reset() {
    for (slot in slots.values) {
      slot.reset()
    }
    slots = emptyMap()
  }
}

/** One row of a menu as JS describes it: what each host's generated row type is read into. */
internal data class MenuRowData(
  val id: String,
  val kind: String,
  val title: String,
  val parentId: String?,
  val disabled: Boolean,
  val destructive: Boolean,
  val systemImage: String?,
  val androidIcon: String?,
  val subtitle: String?,
  val checked: Boolean?,
)

/**
 * Children name their parent in `parentId` and are drawn by it. A submenu becomes a group
 * titled with its own title; an unknown `kind` draws nothing.
 */
internal fun parseMenuRows(rows: List<MenuRowData>): List<MenuEntry> {
  val children = HashMap<String, MutableList<MenuActionItem>>()

  fun toAction(row: MenuRowData): MenuActionItem =
    MenuActionItem(
      id = row.id,
      title = row.title,
      disabled = row.disabled,
      destructive = row.destructive,
      subtitle = row.subtitle?.ifEmpty { null },
      checked = row.checked,
      androidIcon = row.androidIcon,
    )

  for (row in rows) {
    val parentId = row.parentId ?: continue
    children.getOrPut(parentId) { mutableListOf() }.add(toAction(row))
  }

  val entries = ArrayList<MenuEntry>(rows.size)
  for (row in rows) {
    // Children are drawn by their parent, never on their own.
    if (row.parentId != null) {
      continue
    }
    when (row.kind) {
      "action" -> entries.add(MenuEntry.Action(toAction(row)))
      "submenu" ->
        entries.add(
          MenuEntry.Submenu(
            MenuSubmenuItem(
              id = row.id,
              title = row.title,
              items = children[row.id] ?: emptyList(),
            )
          )
        )
      "section" ->
        entries.add(
          MenuEntry.Section(
            MenuSectionItem(
              id = row.id,
              title = row.title.ifEmpty { null },
              items = children[row.id] ?: emptyList(),
            )
          )
        )
      else -> Unit
    }
  }
  return entries
}
