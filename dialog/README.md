# @nitro-ui-native-components/dialog

[NitroUI](https://nitro-ui.com/docs/) alerts and confirmation dialogs, copied from `react-native-nitro-ui`'s `nitro-native-controls`:
- `AlertDialog`: UIKit's alert on iOS, a Material 3 alert dialog on Android;
- `ConfirmationDialog`: an action sheet on iOS, a Material 3 bottom sheet on Android.

```sh
bun add @nitro-ui-native-components/dialog
```

It needs `nitro-ui-renderer` 0.4.x and React 19. It has native code: add it to the app's `modules` in `app.json`, then run `bun run nitro-ui prepare` and rebuild the native app.

```json
{
  "modules": ["Modules/*", "node_modules/@nitro-ui-native-components/dialog"]
}
```

## Usage

Both are controlled: the dialog shows while `isPresented` is true, closes itself on a choice, and reports that through `onIsPresentedChange`. `onAction` gets the chosen action's `id` first.

```tsx
import { AlertDialog, ConfirmationDialog } from "@nitro-ui-native-components/dialog";

<AlertDialog
  isPresented={open}
  onIsPresentedChange={setOpen}
  title="Delete this photo?"
  message="It will be gone from every device."
  actions={[
    { id: "cancel", title: "Cancel", role: "cancel" },
    { id: "delete", title: "Delete", role: "destructive" },
  ]}
  onAction={(id) => { if (id === "delete") deletePhoto(); }}
/>

<ConfirmationDialog
  isPresented={sharing}
  onIsPresentedChange={setSharing}
  title="Share"
  titleVisibility="visible"
  actions={[
    { id: "copy", title: "Copy link" },
    { id: "mail", title: "Mail", disabled: !canMail },
  ]}
  onAction={share}
/>
```

| Prop | |
| --- | --- |
| `isPresented`, `onIsPresentedChange` | Whether the dialog is up. |
| `title`, `message` | |
| `actions` | `{ id, title, role?: 'default' \| 'cancel' \| 'destructive', disabled? }`. At most one `cancel`. |
| `onAction` | Called with the chosen action's `id`, before `onIsPresentedChange(false)`. |
| `dismissible` | Whether a tap outside or the back gesture closes it. Defaults to `true`. |
| `tintColor` | Accent colour of the buttons. |
| `titleVisibility` | `ConfirmationDialog` only: `automatic` (hidden on iOS, as SwiftUI), `visible` or `hidden`. |

The dialog's own view is a 0 x 0 anchor that stays where it is declared; on iPad the action sheet points at it.
