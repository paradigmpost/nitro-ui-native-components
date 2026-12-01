import { Android, Apple, type HybridView } from 'react-native-nitro-modules';

/**
 * The Hybrid View behind the `Host` wrapper.
 *
 * Only Android instantiates it: `Host` renders a plain view on iOS, where the
 * native class is a no-op that exists because a Hybrid View needs an
 * implementation on both platforms. Apps render `Host`, not this type.
 *
 * The Host has no native props of its own. `style`, layout and `testID` are
 * React Native's base view props.
 */
@Apple({
  language: 'swift',
  implementation: { className: 'HybridNitroUiHost' },
})
@Android({
  language: 'kotlin',
  implementation: { className: 'HybridNitroUiHost' },
})
export declare class NitroUiHost extends HybridView {
}

export * from '#nitro/NitroUiHost';
