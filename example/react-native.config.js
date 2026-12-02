const path = require('path');
const pkg = require('../package.json');

module.exports = {
  project: {
    ios: {
      automaticPodsInstallation: false,
    },
  },
  dependencies: {
    [pkg.name]: {
      root: path.join(__dirname, '..'),
      platforms: {
        // Codegen script incorrectly fails without this
        // So we explicitly specify the platforms with empty object
        ios: {},
        // Nitro registers its views itself, so there are no codegen component
        // descriptors to find. Saying so skips the CLI's scan of the package
        // root, which holds this app, and whose SwiftPM build directory links
        // back to that root - a scan that never ends.
        android: { componentDescriptors: [] },
      },
    },
  },
};
