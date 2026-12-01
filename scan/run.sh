#!/usr/bin/env bash
# Runs both scans and writes their reports to <out dir>.
# Usage: scan/run.sh <nativewindui root> <out dir>
#   <nativewindui root>: a checkout of ronintechnologies/nativewindui (the study used PR #222 at c9aec69)
set -euo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
nwui="${1:?usage: scan/run.sh <nativewindui root> <out dir>}"
out="${2:?missing out dir}"
mkdir -p "$out"
node "$here/inventory.mjs" "$here/../react-native-nitro-ui" "$out" > "$out/inventory.md"
node "$here/nativewindui.mjs" "$nwui" "$here/../react-native-nitro-ui" "$out" > "$out/nativewindui.md"
cat "$out/inventory.md" "$out/nativewindui.md"
