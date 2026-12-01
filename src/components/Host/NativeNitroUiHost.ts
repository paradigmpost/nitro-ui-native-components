import type { ComponentType } from 'react';
import type { ViewProps } from 'react-native';
import { NitroUiHostComponent } from './Host.nitro';

/**
 * The raw host component behind `Host`. Its props are React Native's base
 * `View` props; the spec declares none of its own.
 *
 * @internal
 */
export const NativeNitroUiHost =
  NitroUiHostComponent as unknown as ComponentType<ViewProps>;
