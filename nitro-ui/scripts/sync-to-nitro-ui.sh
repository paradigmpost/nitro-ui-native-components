#!/bin/bash
# Copies the NitroUI packages (packages/nitro-native-controls-*: the core and one per control) into
# a NitroUI monorepo checkout as workspace packages, beside the SDK packages their Package.swift
# names as siblings, and wires them into NitroUI's example app.
# Usage: nitro-ui/scripts/sync-to-nitro-ui.sh <nitro-ui checkout>
set -euo pipefail
tools_dir="$(cd "$(dirname "$0")/.." && pwd)"
repo="$(cd "$tools_dir/.." && pwd)"
nitro_ui="$(cd "$1" && pwd)"
example="$nitro_ui/apps/example"

# The single package these replace
rm -rf "$nitro_ui/packages/nitro-native-controls"

names=()
for package_dir in "$repo"/packages/nitro-native-controls-*/; do
  directory="$(basename "$package_dir")"
  names+=("$(node -p "require('$package_dir/package.json').name")")
  mkdir -p "$nitro_ui/packages/$directory"
  # -L copies what the links in `apple` and `android/shared` point to: a SwiftPM package cannot
  # reach outside its directory.
  rsync -aL --delete --exclude node_modules --exclude nitrogen "$package_dir" "$nitro_ui/packages/$directory/"
done
cp "$tools_dir/example/ControlsScreen.tsx" "$example/src/ControlsScreen.tsx"

node - "$example" "${names[@]}" <<'JS'
const fs = require('fs')
const path = require('path')
const [example, ...names] = process.argv.slice(2)
const manifestPath = path.join(example, 'package.json')
const manifest = JSON.parse(fs.readFileSync(manifestPath, 'utf8'))
delete manifest.dependencies['nitro-native-controls']
for (const name of names) manifest.dependencies[name] = 'workspace:*'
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
echo "synced ${#names[@]} packages into $nitro_ui/packages"
