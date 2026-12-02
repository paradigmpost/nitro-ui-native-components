#!/bin/bash
# Copies this package into a NitroUI monorepo checkout as a workspace package, beside the SDK
# packages its Package.swift names as siblings, and wires it into NitroUI's example app.
# Usage: scripts/sync-to-nitro-ui.sh <nitro-ui checkout>
set -euo pipefail
package_dir="$(cd "$(dirname "$0")/.." && pwd)"
nitro_ui="$(cd "$1" && pwd)"
target="$nitro_ui/packages/nitro-native-controls"
example="$nitro_ui/apps/example"

mkdir -p "$target"
# -L copies what `shared` links to: a SwiftPM package cannot reach outside its directory.
rsync -aL --delete --exclude node_modules --exclude nitrogen --exclude example --exclude scripts \
  "$package_dir/" "$target/"
cp "$package_dir/example/ControlsScreen.tsx" "$example/src/ControlsScreen.tsx"

node - "$example" <<'JS'
const fs = require('fs')
const path = require('path')
const example = process.argv[2]
const manifestPath = path.join(example, 'package.json')
const manifest = JSON.parse(fs.readFileSync(manifestPath, 'utf8'))
manifest.dependencies['nitro-native-controls'] = 'workspace:*'
fs.writeFileSync(manifestPath, JSON.stringify(manifest, null, 2) + '\n')

const appPath = path.join(example, 'src/App.tsx')
let app = fs.readFileSync(appPath, 'utf8')
if (!app.includes("from './ControlsScreen'")) {
  app = app.replace("import { ColorsScreen } from './ColorsScreen';", "import { ColorsScreen } from './ColorsScreen';\nimport { ControlsScreen } from './ControlsScreen';")
  app = app.replace('  Colors: undefined\n', '  Colors: undefined\n  Controls: undefined\n')
  app = app.replace('<Stack.Navigator initialRouteName="Home">', '<Stack.Navigator initialRouteName="Controls">')
  app = app.replace('<Stack.Screen name="Home" component={HomeScreen} />', '<Stack.Screen name="Home" component={HomeScreen} />\n          <Stack.Screen name="Controls" component={ControlsScreen} />')
  for (const needle of ["from './ControlsScreen'", 'Controls: undefined', 'initialRouteName="Controls"', 'name="Controls"']) {
    if (!app.includes(needle)) throw new Error(`App.tsx: could not add ${needle}`)
  }
  fs.writeFileSync(appPath, app)
}
JS
echo "synced into $target"
