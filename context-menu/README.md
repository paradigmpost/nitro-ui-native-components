# @nitro-ui-native-components/context-menu

A [NitroUI](https://nitro-ui.com/docs/) view whose children open a native context menu on a long press: UIKit's context menu interaction on iOS (the children lift as the preview), a Material menu at the finger on Android. A press the menu takes over is cancelled for the children, so a `Pressable` under the finger does not also press.

```sh
bun add @nitro-ui-native-components/context-menu
```

It needs `nitro-ui-renderer` 0.4.x and React 19. It has native code: add it to the app's `modules` in `app.json`, then run `bun run nitro-ui prepare` and rebuild the native app.

```json
{
  "modules": ["Modules/*", "node_modules/@nitro-ui-native-components/context-menu"]
}
```

## Usage

```tsx
import { ContextMenu, type MenuGroup } from "@nitro-ui-native-components/context-menu";

const group: MenuGroup = {
  actions: [
    { id: "copy", title: "Copy", systemImage: "doc.on.doc", androidIcon: "ic_copy" },
    { id: "share", title: "Share", items: [{ id: "mail", title: "Mail" }, { id: "messages", title: "Messages" }] },
  ],
  sections: [{ id: "danger", items: [{ id: "delete", title: "Delete", destructive: true }] }],
};

<ContextMenu group={group} title="Photo" onSelect={(id) => console.log(id)}>
  {children}
</ContextMenu>;
```

`ContextMenu` takes NitroUI's view props (`layout`, `style`, gesture recognizers, children) and:

| Prop | |
| --- | --- |
| `group` | The rows: `actions` (rows and submenus), then `sections`. |
| `title` | A title above the rows. |
| `disabled` | A long press opens nothing. |
| `previewCornerRadius` | iOS: the lifted preview's corner radius; defaults to the view's own. |
| `onSelect(id)` | A row was picked. |
| `onOpen`, `onClose` | Every `onOpen` is followed by exactly one `onClose`. A pick reports `onSelect`, then `onClose`. |

A row (`MenuAction`) has an `id` and a `title`, and may be `destructive`, `disabled`, `checked` (`true` or `false` draws a check column; leave it out for a plain row) or have a `subtitle`. Its icon is `systemImage` (an SF Symbol) on iOS and `androidIcon` (a drawable name, or an image URL) on Android. A pick never toggles a row: the app sends the next `checked`.

A submenu (`MenuSubmenu`) nests on iOS; on Android it is an inline group titled with its own title. A section (`MenuSection`) is an inline group with an optional title. On Android the menu is AppCompat's `ListPopupWindow` under a Material 3 theme (dynamic colour on Android 12+), with the groups divided.

## Origin

Copied from `nitro-native-controls` (react-native-nitro-ui's controls on NitroUI), with its own Nitro module (`NitroContextMenu`, Kotlin package `com.margelo.nitro.contextmenu`) and host component (`ContextMenuView`), so both can be installed at once.
