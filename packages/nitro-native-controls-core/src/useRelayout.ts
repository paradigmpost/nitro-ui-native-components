import { useReducer } from 'react'

/**
 * A function native calls when a control's size changed without a React commit. It re-renders the
 * wrapper; the commit that follows runs NitroUI's layout, which measures the control again.
 */
export function useRelayout(): () => void {
  const [, relayout] = useReducer((count: number) => count + 1, 0)
  return relayout as () => void
}
