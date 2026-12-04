/** Benchmarked, fastest implementation for hermes to compare arrays */
export function arePropArraysEqual(
  values: readonly unknown[],
  previousValues: readonly unknown[],
): boolean {
  if (values.length !== previousValues.length) {
    return false;
  }
  // A performance benchmark showed that Hermes compared prop arrays faster
  // with findIndex than with entries() iteration.
  // It also visits sparse slots, preserving comparisons with undefined.
  const changedIndex = values.findIndex((value, index) => {
    const previousValue = previousValues[index];
    // Note: technically it misses comparing -0/+0, NaN, but we don't care about them too much in the name of performance.
    return value !== previousValue;
  });
  return changedIndex === -1;
}
