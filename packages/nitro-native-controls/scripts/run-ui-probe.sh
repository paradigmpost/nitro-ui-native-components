#!/bin/bash
# Runs example/NitroNativeControlsProbe.swift against NitroUI's example app, which must already be
# installed on the simulator with its dev server running. The test is compiled into
# react-native-nitro-ui's UI-test target (example/ios), which the script registers it in for the
# run and then restores. Usage: scripts/run-ui-probe.sh <simulator UDID>
set -euo pipefail
package_dir="$(cd "$(dirname "$0")/.." && pwd)"
repo="$(cd "$package_dir/../.." && pwd)"
ios="$repo/example/ios"
project="$ios/NitroUiExample.xcodeproj/project.pbxproj"
scheme="$ios/NitroUiExample.xcodeproj/xcshareddata/xcschemes/NitroUiExample.xcscheme"
probe="$ios/NitroUiExampleUITests/NitroNativeControlsProbe.swift"

cp "$project" "$project.probe-backup"
cp "$scheme" "$scheme.probe-backup"
restore() {
  mv "$project.probe-backup" "$project"
  mv "$scheme.probe-backup" "$scheme"
  rm -f "$probe"
}
trap restore EXIT
cp "$package_dir/example/NitroNativeControlsProbe.swift" "$probe"

python3 - "$project" <<'PY'
import re, sys
path = sys.argv[1]
s = open(path).read()
file_ref = "C0FFEE0000000000000000A1"
build_file = "C0FFEE0000000000000000A2"
s = s.replace("/* Begin PBXBuildFile section */\n",
  "/* Begin PBXBuildFile section */\n\t\t%s /* NitroNativeControlsProbe.swift in Sources */ = {isa = PBXBuildFile; fileRef = %s /* NitroNativeControlsProbe.swift */; };\n" % (build_file, file_ref), 1)
s = s.replace("/* Begin PBXFileReference section */\n",
  "/* Begin PBXFileReference section */\n\t\t%s /* NitroNativeControlsProbe.swift */ = {isa = PBXFileReference; lastKnownFileType = sourcecode.swift; path = NitroNativeControlsProbe.swift; sourceTree = \"<group>\"; };\n" % file_ref, 1)
# The UI-test group, and the Sources phase that already holds RealInputTests.swift.
group = re.search(r"42A34C307B4C72141B94B37E /\* NitroUiExampleUITests \*/ = \{\n\t\t\tisa = PBXGroup;\n\t\t\tchildren = \(\n", s)
s = s[:group.end()] + "\t\t\t\t%s /* NitroNativeControlsProbe.swift */,\n" % file_ref + s[group.end():]
phase = s.index("604D1B03BCF670E20D71C157 /* RealInputTests.swift in Sources */,")
s = s[:phase] + "%s /* NitroNativeControlsProbe.swift in Sources */,\n\t\t\t\t" % build_file + s[phase:]
open(path, "w").write(s)
PY

# The scheme's Test action lists no bundles; add the UI-test target for this run.
python3 - "$scheme" <<'PY'
import sys
path = sys.argv[1]
s = open(path).read()
testable = """      <Testables>
         <TestableReference
            skipped = "NO">
            <BuildableReference
               BuildableIdentifier = "primary"
               BlueprintIdentifier = "FDC14EF747D944BFD94795A5"
               BuildableName = "NitroUiExampleUITests.xctest"
               BlueprintName = "NitroUiExampleUITests"
               ReferencedContainer = "container:NitroUiExample.xcodeproj">
            </BuildableReference>
         </TestableReference>
      </Testables>
"""
s = s.replace("""      <Testables>
      </Testables>
""", testable, 1)
assert "NitroUiExampleUITests.xctest" in s
open(path, "w").write(s)
PY

cd "$ios"
xcodebuild test -project NitroUiExample.xcodeproj -scheme NitroUiExample -configuration Debug \
  -destination "id=$1" -derivedDataPath build/dd \
  -only-testing:NitroUiExampleUITests/NitroNativeControlsProbe 2>&1 | tee "$HOME/nitro-native-controls-probe.log" \
  | grep -E "PROBE|Test Case|error:|\*\* TEST" || true
