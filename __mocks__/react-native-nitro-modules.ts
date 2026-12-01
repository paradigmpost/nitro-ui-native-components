/**
 * Jest manual mock for `react-native-nitro-modules`, whose index reads a TurboModule
 * while loading and so cannot be imported in plain Node.
 */

type HybridObjectFactory = () => unknown;

interface Registry {
  [name: string]: HybridObjectFactory | undefined;
}

// Kept on `globalThis` so it survives `jest.resetModules()`, which reloads this
// module while a test file keeps its original import binding.
const holder = globalThis as unknown as { __nitroUiHybridObjects?: Registry };

const registry: Registry = holder.__nitroUiHybridObjects ?? {};
holder.__nitroUiHybridObjects = registry;

/**
 * Test hook: `nitroUiHybridObjects.NitroUiCore = () => ({ now: ... })` registers
 * a fake for `NitroModules.createHybridObject("NitroUiCore")`.
 *
 * Call `nitroUiHybridObjectsReset()` from `beforeEach`.
 */
export const nitroUiHybridObjects = registry;

export function nitroUiHybridObjectsReset(): void {
  for (const key of Object.keys(registry)) {
    delete registry[key];
  }
}

function createHybridObject(name: string): unknown {
  const factory = registry[name];
  if (factory == null) {
    throw new Error(
      `No mock registered for the HybridObject "${name}". Register one with ` +
        'nitroUiHybridObjects.<Name> = () => ({ ... }) in the test.'
    );
  }
  return factory();
}

export const NitroModules = {
  /**
   * The class nitrogen's generated module hands out. `new` on it returns the
   * registered fake, looked up by the spec name without the module's
   * namespace (`nitroui.NitroUiCore` -> `NitroUiCore`).
   */
  getHybridClass(registryName: string): unknown {
    const name = registryName.slice(registryName.lastIndexOf('.') + 1);
    return function HybridClass() {
      return createHybridObject(name);
    };
  },
};

export const NitroViewProp = {
  diff: (previous: unknown, next: unknown) => previous !== next,
  process: (value: unknown) => value,
};

/**
 * The attributes nitrogen generated for each view, by Fabric name
 * (`nitroui.NitroUiStepper`), so a test can check the wrapper sends every one.
 */
export const nitroUiViewAttributes: { [name: string]: string[] | undefined } =
  {};

/**
 * Host components cannot be rendered in Node, but importing a wrapper must not
 * fail, so this hands back the component name instead.
 */
export function getHostComponent(
  name: string,
  validAttributes: Readonly<Record<string, unknown>> = {}
): unknown {
  nitroUiViewAttributes[name] = Object.keys(validAttributes);
  return name;
}
