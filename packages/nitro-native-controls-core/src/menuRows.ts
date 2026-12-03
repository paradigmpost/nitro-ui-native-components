import { useMemo } from 'react'

/**
 * One row of a menu, flattened: a child names its submenu or section in `parentId`. The Menu and
 * ContextMenu specs each declare this struct, since a Nitro module can't use another's.
 */
export interface NativeMenuRow {
  id: string
  /** `action`, `submenu` or `section`. */
  kind: string
  title: string
  parentId: string | undefined
  disabled: boolean
  destructive: boolean
  /** An SF Symbol name. iOS only. */
  systemImage: string | undefined
  /** A drawable name or an image URL. Android only. */
  androidIcon: string | undefined
  subtitle: string | undefined
  /** `undefined` draws no check mark; `false` leaves room for one. */
  checked: boolean | undefined
}

/** A row that runs something when picked. */
export interface MenuAction {
  id: string
  title: string
  destructive?: boolean
  /** An SF Symbol name. iOS only. */
  systemImage?: string
  /** A drawable name or an image URL. Android only. */
  androidIcon?: string
  disabled?: boolean
  subtitle?: string
  /** `true` or `false` draws a check column; leave it out for a plain row. */
  checked?: boolean
}

/** A row that opens a nested list. */
export interface MenuSubmenu {
  id: string
  title: string
  systemImage?: string
  items: MenuAction[]
}

/** A titled group of rows, divided from the rest. */
export interface MenuSection {
  id: string
  title?: string
  items: MenuAction[]
}

/** What a menu lists: top-level actions and submenus, then sections. */
export interface MenuGroup {
  actions?: (MenuAction | MenuSubmenu)[]
  sections?: MenuSection[]
}

function isSubmenu(row: MenuAction | MenuSubmenu): row is MenuSubmenu {
  return Array.isArray((row as Partial<MenuSubmenu>).items)
}

function actionRow(action: MenuAction, parentId: string | undefined): NativeMenuRow {
  return {
    id: action.id,
    kind: 'action',
    title: action.title,
    parentId,
    disabled: action.disabled === true,
    destructive: action.destructive === true,
    systemImage: action.systemImage,
    androidIcon: action.androidIcon,
    subtitle: action.subtitle === '' ? undefined : action.subtitle,
    checked: action.checked,
  }
}

function groupRow(id: string, kind: 'submenu' | 'section', title: string, systemImage?: string): NativeMenuRow {
  return {
    id,
    kind,
    title,
    parentId: undefined,
    disabled: false,
    destructive: false,
    systemImage,
    androidIcon: undefined,
    subtitle: undefined,
    checked: undefined,
  }
}

/** Flattens a group into rows: each child names its submenu or section in `parentId`. */
export function flattenGroup(group: MenuGroup | undefined): NativeMenuRow[] {
  const rows: NativeMenuRow[] = []
  for (const row of group?.actions ?? []) {
    if (isSubmenu(row)) {
      rows.push(groupRow(row.id, 'submenu', row.title, row.systemImage))
      for (const item of row.items) rows.push(actionRow(item, row.id))
    } else {
      rows.push(actionRow(row, undefined))
    }
  }
  for (const section of group?.sections ?? []) {
    rows.push(groupRow(section.id, 'section', section.title ?? ''))
    for (const item of section.items) rows.push(actionRow(item, section.id))
  }
  return rows
}

/**
 * The rows for a group, kept the same array while the group's content is: a group literal is a
 * new object every render, and new rows would be sent to native each time.
 */
export function useMenuRows(group: MenuGroup | undefined): NativeMenuRow[] {
  const rows = flattenGroup(group)
  const key = JSON.stringify(rows)
  // eslint-disable-next-line react-hooks/exhaustive-deps
  return useMemo(() => rows, [key])
}
