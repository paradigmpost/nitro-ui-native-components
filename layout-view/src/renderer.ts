/**
 * `nitro-ui-renderer` with `LayoutView`'s host component as its `View`. `./bundler` resolves
 * `nitro-ui-renderer` here for every importer but this package, so every NitroUI `View` can report
 * its frames. It is NitroUI's `View`, forked, so it draws the same; without `onFrameChange` it is
 * NitroUI's `View` plus a prop setter. Its type is `'LayoutView'`, which code that wants frames
 * checks for (`View === 'LayoutView'`).
 */
export * from 'nitro-ui-renderer'
export { LayoutViewHost as View } from './LayoutView'
