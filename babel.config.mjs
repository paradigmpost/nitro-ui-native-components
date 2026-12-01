export default {
  // Nitro specs (`*.nitro.ts`) declare their native implementations with
  // decorators on a `declare class`, which TypeScript then strips.
  parserOpts: { plugins: ['decorators'] },
  overrides: [
    {
      exclude: /\/node_modules\//,
      presets: ['module:react-native-builder-bob/babel-preset'],
    },
    {
      include: /\/node_modules\//,
      presets: ['module:@react-native/babel-preset'],
    },
  ],
};
