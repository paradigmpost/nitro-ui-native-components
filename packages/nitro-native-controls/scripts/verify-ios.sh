#!/bin/bash
# Syncs this package into a NitroUI checkout, restarts its dev server, builds and installs the
# example app on a simulator, and runs probe tests against it. The dev server is restarted every
# time: one started before a spec was added serves a bundle that imports the missing module.
#
# Usage: scripts/verify-ios.sh <nitro-ui checkout> <simulator UDID> [probe test name...]
set -uo pipefail
package_dir="$(cd "$(dirname "$0")/.." && pwd)"
repo="$(cd "$package_dir/../.." && pwd)"
nitro_ui="$(cd "$1" && pwd)"
udid="$2"
shift 2
pid_file="$HOME/.nitro-native-controls-dev.pid"
# Xcode's script phases (React Native's SPM autolinking) look for Node through NODE_BINARY, and an
# nvm with no default version finds none.
: "${NODE_BINARY:=$(command -v node)}"
export NODE_BINARY
log_dir="$HOME/.nitro-native-controls-logs"
mkdir -p "$log_dir"

"$package_dir/scripts/sync-to-nitro-ui.sh" "$nitro_ui" > "$log_dir/sync.log" 2>&1 || { echo "sync failed; see $log_dir/sync.log"; exit 1; }

if [ -f "$pid_file" ] && kill -0 "$(cat "$pid_file")" 2>/dev/null; then
  pkill -P "$(cat "$pid_file")" 2>/dev/null
  kill "$(cat "$pid_file")" 2>/dev/null
  sleep 2
fi
cd "$nitro_ui"
nohup bun run packages/nitro-ui-cli/src/cli.ts start --root apps/example > "$log_dir/dev-server.log" 2>&1 &
echo $! > "$pid_file"

if ! bun run packages/nitro-ui-cli/src/cli.ts ios --root apps/example --device "$udid" > "$log_dir/build.log" 2>&1; then
  echo "build failed:"
  grep -E " error:" "$log_dir/build.log" | sed "s|$nitro_ui/||g" | sort -u | cut -c1-300 | head -30
  exit 1
fi
echo "build: ok"

for _ in $(seq 1 90); do
  [ "$(curl -s -o /dev/null -w '%{http_code}' 'http://localhost:8081/app.js?platform=ios&dev=true')" = 200 ] && break
  sleep 2
done
# Launch again so the app loads the fresh bundle, not one fetched while the server was starting.
xcrun simctl terminate "$udid" com.margelo.NitroUI-Example > /dev/null 2>&1
xcrun simctl launch "$udid" com.margelo.NitroUI-Example > /dev/null
sleep 15

cd "$repo"
for test in "$@"; do
  rm -f "$HOME/nitro-native-controls-probe.log"
  PROBE_TEST="$test" "$package_dir/scripts/run-ui-probe.sh" "$udid" > /dev/null 2>&1 &
  probe=$!
  # xcodebuild can stay up after the test has finished, re-resolving the package graph for good.
  # The result line is all this needs: once it is there, end xcodebuild (the probe script then
  # restores the project).
  for _ in $(seq 1 120); do
    kill -0 "$probe" 2>/dev/null || break
    if grep -qE "Test Case .*(passed|failed)|Testing cancelled" "$HOME/nitro-native-controls-probe.log" 2>/dev/null; then
      sleep 5
      pkill -f "xcodebuild test -project NitroUiExample" 2>/dev/null
      break
    fi
    sleep 5
  done
  wait "$probe" 2>/dev/null
  cp "$HOME/nitro-native-controls-probe.log" "$log_dir/probe-$test.log"
  echo "== $test"
  grep -E "PROBE|error:|Test Case .*(passed|failed)" "$log_dir/probe-$test.log" | grep -v "export PROBE" | cut -c1-320
  # A probe that did not build will not build for the next test either.
  if grep -q "Testing cancelled because the build failed" "$log_dir/probe-$test.log"; then
    echo "the UI-test target did not build; stopping"
    exit 1
  fi
done
