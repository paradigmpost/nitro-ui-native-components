import { useRef } from 'react'
import { processColor, registerView, viewPropsSetters, type ColorValue, type SharedViewProps } from 'nitro-ui-renderer'
import { useControlled } from '@nitro-native-controls/core'
import { NativeDialog, type NativeDialogAction } from './specs/NativeDialog.nitro'

/** One button of a dialog. */
export interface DialogAction {
  id: string
  title: string
  /** `cancel` is placed and styled as the platform's dismissal; at most one per dialog. */
  role?: 'default' | 'cancel' | 'destructive'
  disabled?: boolean
}

/** Props of {@link AlertDialog}. */
export interface DialogProps extends SharedViewProps {
  /** Whether the dialog is up. The dialog closes itself on a choice and reports it here. */
  isPresented: boolean
  onIsPresentedChange?: (isPresented: boolean) => void
  title: string
  message?: string
  actions: readonly DialogAction[]
  /** Called with the chosen action's `id`, before `onIsPresentedChange(false)`. */
  onAction?: (id: string) => void
  /** Whether a tap outside or the back gesture closes it. Defaults to `true`. */
  dismissible?: boolean
  tintColor?: ColorValue
}

/** Props of {@link ConfirmationDialog}. */
export interface ConfirmationDialogProps extends DialogProps {
  /** Whether the title shows. `automatic` hides it on iOS, as SwiftUI does. */
  titleVisibility?: 'automatic' | 'visible' | 'hidden'
}

interface NativeDialogProps extends SharedViewProps {
  variant: string
  presented: boolean
  mostRecentEventCount?: number
  title: string
  message?: string
  titleVisibility?: string
  actions: NativeDialogAction[]
  dismissible?: boolean
  tintColor?: ColorValue
  onPresentedChange?: (presented: boolean, eventCount: number) => void
  onAction?: (id: string) => void
}

declare module 'nitro-ui-renderer' {
  interface ViewDefinitionMap {
    NitroNativeDialog: { view: NativeDialog; props: NativeDialogProps }
  }
}

const NativeDialogHost = registerView('NitroNativeDialog', () => new NativeDialog(), {
  ...viewPropsSetters,
  variant: (view, variant) => { view.variant = variant ?? 'alert' },
  presented: (view, presented) => { view.presented = presented ?? false },
  mostRecentEventCount: (view, count) => { view.mostRecentEventCount = count ?? 0 },
  title: (view, title) => { view.title = title ?? '' },
  message: (view, message) => { view.message = message },
  titleVisibility: (view, visibility) => { view.titleVisibility = visibility ?? 'automatic' },
  actions: (view, actions) => { view.actions = actions ?? [] },
  dismissible: (view, dismissible) => { view.dismissible = dismissible ?? true },
  tintColor: (view, color) => { view.tintColor = color === undefined ? undefined : processColor(color) },
  onPresentedChange: (view, callback) => { view.onPresentedChange = callback },
  onAction: (view, callback) => { view.onAction = callback },
})

function toNativeActions(actions: readonly DialogAction[]): NativeDialogAction[] {
  let sawCancel = false
  return actions.map((action) => {
    let role: string = action.role === 'cancel' || action.role === 'destructive' ? action.role : 'default'
    if (role === 'cancel') {
      // UIKit raises for a second cancel action.
      if (sawCancel) role = 'default'
      sawCancel = true
    }
    return { id: action.id, title: action.title, role, disabled: action.disabled === true }
  })
}

/** The same array while the actions' content is: a literal is new every render. */
function useNativeActions(actions: readonly DialogAction[]): NativeDialogAction[] {
  const next = toNativeActions(actions)
  const signature = JSON.stringify(next)
  const cache = useRef<{ signature: string; actions: NativeDialogAction[] } | null>(null)
  if (cache.current?.signature !== signature) cache.current = { signature, actions: next }
  return cache.current.actions
}

function NitroDialog({
  variant,
  isPresented,
  onIsPresentedChange,
  actions,
  titleVisibility,
  layout,
  ...rest
}: ConfirmationDialogProps & { variant: 'alert' | 'confirmation' }) {
  const controlled = useControlled<boolean>(isPresented, onIsPresentedChange)
  const nativeActions = useNativeActions(actions)
  return (
    <NativeDialogHost
      {...rest}
      variant={variant}
      presented={controlled.value ?? false}
      mostRecentEventCount={controlled.mostRecentEventCount}
      titleVisibility={titleVisibility}
      actions={nativeActions}
      onPresentedChange={controlled.onNativeChange}
      // The view is only an anchor and takes no room. It stays in flow where the dialog is
      // declared: an absolute view with no insets sits at its parent's origin, which in a scrolled
      // list can be far off screen, and iOS points an action sheet at it.
      layout={{ ...layout, width: 0, height: 0 }}
    />
  )
}

/**
 * An alert: UIKit's alert on iOS, Material 3's `AlertDialog` on Android. Controlled: it shows while
 * `isPresented` is true, closes itself on a choice and reports that through `onIsPresentedChange`.
 */
export function AlertDialog(props: DialogProps) {
  return <NitroDialog {...props} variant="alert" />
}

/** A set of choices: an action sheet on iOS, a Material 3 bottom sheet on Android. */
export function ConfirmationDialog(props: ConfirmationDialogProps) {
  return <NitroDialog {...props} variant="confirmation" />
}
