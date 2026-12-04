/** Native Map constructor that requires an entry for every key. */
export type StrictMap<Key extends PropertyKey, Value> = new <
  const Entries extends readonly (readonly [Key, Value])[],
>(
  entries: Entries & Record<Exclude<Key, Entries[number][0]>, never>,
) => Map<Key, Value>;
