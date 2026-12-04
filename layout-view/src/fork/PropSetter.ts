export type PropSetter<Target, Props extends object, Key extends PropertyKey = keyof Props> = (
  target: Target,
  props: Props,
  propName: Key,
  previousProps?: Props,
) => void;

/**
 * Takes an array of prop names, and a setter function.
 * Whenever one of the props in the group changes, the setter function will be called with all props.
 */
export function groupPropSetter<Target, Props extends object>(
  propNames: readonly (keyof Props)[],
  setter: (target: Target, props: Props) => void,
): PropSetter<Target, Props, PropertyKey> {
  return (target, props, propName, previousProps) => {
    for (const groupedPropName of propNames) {
      const value = props[groupedPropName];
      const previousValue = previousProps?.[groupedPropName];
      if (value === previousValue) {
        continue;
      }
      if (propName === groupedPropName) {
        setter(target, props);
      }
      return;
    }
  };
}
