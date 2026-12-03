declare const __DEV__: boolean | undefined;

const warned = new Set<string>();

/** Warns once per key, in development only. Used for React Native features NitroUI can't express. */
export function warnOnce(key: string, message: string): void {
  if (typeof __DEV__ !== 'undefined' && !__DEV__) return;
  if (warned.has(key)) return;
  warned.add(key);
  console.warn(`[@nitro-ui-native-components/pressable] ${message}`);
}
