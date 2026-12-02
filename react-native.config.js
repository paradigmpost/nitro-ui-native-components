// Nitro registers this library's views itself, so it has no codegen component
// descriptors. Saying so stops the React Native CLI from scanning the whole
// package for them.
module.exports = {
  dependency: {
    platforms: {
      android: {
        componentDescriptors: [],
      },
    },
  },
};
