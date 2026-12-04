#!/usr/bin/env bash
# LayoutView is NitroUI's own View (its ContainerView), copied from NitroUI and patched. ios/,
# android/ and src/fork/ are generated from three sources, and only from them:
#
#   1. upstream: the files NitroUI's View is made of, at the NitroUI ref in sync/UPSTREAM (the list
#      is below), "relocated" out of NitroUI's renderer module: Swift files gain
#      `internal import NitroUIRenderer`, Kotlin files move to this package and import NitroUI's.
#   2. sync/overlay/: whole files of our own, copied over as they are (LayoutView's additions, and
#      stand-ins for the NitroUI modules the copied files import by relative path).
#   3. sync/layout-view.patch: our edits to upstream files, kept as few as possible.
#
# The result is committed, since the package ships its sources.
#
# Usage: sync/sync.sh [command]
#   (none)        Rebuild ios/, android/ and src/fork/ from the three sources. Refuses to overwrite
#                 uncommitted changes there (run --make-patch first, or pass --force).
#   --check       Check the three sources rebuild ios/, android/ and src/fork/ exactly; changes
#                 nothing.
#   --make-patch  After editing files in ios/, android/ or src/fork/: copy edited overlay files back
#                 to sync/overlay/, and rewrite sync/layout-view.patch from the edits to upstream
#                 files.
#   --update REF  Move to another NitroUI ref: three-way merges each upstream file (NitroUI at the
#                 old ref, our patched file, NitroUI at REF) in place, leaving conflict markers
#                 where both changed, and writes REF to sync/UPSTREAM. Resolve the conflicts, then
#                 run --make-patch and --check, regenerate the specs (`bun run specs`), and set the
#                 nitro-ui-renderer peer range to match.
#
# NITRO_UI: the NitroUI checkout to copy from (default: ../../nitro-ui, beside
# nitro-ui-native-components).
set -euo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
pkg="$(dirname "$here")"
nitro_ui="${NITRO_UI:-$pkg/../../nitro-ui}"
patch_file="$here/layout-view.patch"
overlay="$here/overlay"
ref="$(cat "$here/UPSTREAM")"
renderer=packages/nitro-ui-renderer
generated=(ios android src/fork)

# NitroUI's View: path in nitro-ui-renderer -> path in this package. Upstream file names are kept,
# so a file here is easy to compare with NitroUI's.
files=(
  "src/specs/ContainerView.nitro.ts:src/fork/specs/ContainerView.nitro.ts"
  "src/StylePropSetters.ts:src/fork/StylePropSetters.ts"
  "src/PropSetter.ts:src/fork/PropSetter.ts"
  "src/utils/arePropArraysEqual.ts:src/fork/utils/arePropArraysEqual.ts"
  "src/types/StrictMap.ts:src/fork/types/StrictMap.ts"
  "Sources/NitroUIRenderer/Components/HybridContainerView.swift:ios/HybridContainerView.swift"
  "Sources/NitroUIRenderer/Components/NativeContainerView.swift:ios/NativeContainerView.swift"
  "Sources/NitroUIRenderer/Components/ShadowLayers.swift:ios/ShadowLayers.swift"
  "Sources/NitroUIRenderer/Extensions/Corner+toCACornerMask.swift:ios/Corner+toCACornerMask.swift"
  "Sources/NitroUIRenderer/Extensions/CornerCurve+toUICornerCurve.swift:ios/CornerCurve+toUICornerCurve.swift"
  "Sources/NitroUIRenderer/UIColor+rgba.swift:ios/UIColor+rgba.swift"
  "android/src/main/java/com/margelo/nitro/renderer/HybridView.kt:android/src/main/java/com/margelo/nitro/layoutview/HybridView.kt"
)

die() { echo "sync.sh: $*" >&2; exit 1; }

check_ref() {
  git -C "$nitro_ui" rev-parse --verify -q "$1^{commit}" >/dev/null \
    || die "NitroUI ref $1 not found in $nitro_ui (git fetch --tags there?)"
}

# Prints an upstream file at a ref, relocated out of NitroUI's renderer module.
relocated() { # <ref> <upstream path> <destination path>
  local content
  content="$(git -C "$nitro_ui" show "$1:$renderer/$2" 2>/dev/null)" \
    || die "$2 is not in NitroUI at $1: update the file list in sync.sh"
  case "$3" in
    *.swift) awk '!done && /^(internal |public )?import / { print "internal import NitroUIRenderer"; done = 1 } { print }' <<<"$content" ;;
    *.kt) awk '/^package com\.margelo\.nitro\.renderer$/ { print "package com.margelo.nitro.layoutview\n\nimport com.margelo.nitro.renderer.*"; next } { print }' <<<"$content" ;;
    *) printf '%s\n' "$content" ;;
  esac
}

# Writes the upstream files (relocated) and the overlay under <root>.
copy_sources() { # <ref> <root>
  local pair to
  for pair in "${files[@]}"; do
    to="$2/${pair#*:}"
    mkdir -p "$(dirname "$to")"
    relocated "$1" "${pair%%:*}" "${pair#*:}" > "$to"
  done
  cp -R "$overlay/." "$2/"
}

# Builds the generated directories under <root>: the sources, then the patch.
build() { # <ref> <root>
  mkdir -p "$2"
  copy_sources "$1" "$2"
  git -C "$2" init -q
  git -C "$2" apply --allow-empty --whitespace=nowarn "$patch_file" || die "the patch does not apply to NitroUI $1"
  rm -rf "$2/.git"
}

# Whether the generated directories under <root> differ from the package's.
differs() { # <root>
  local d
  for d in "${generated[@]}"; do diff -r "$1/$d" "$pkg/$d" >/dev/null 2>&1 || return 0; done
  return 1
}

scratch="$(mktemp -d)"
trap 'rm -rf "$scratch"' EXIT

case "${1:-}" in
  "" | --force)
    check_ref "$ref"
    if [ "${1:-}" != --force ] && [ -n "$(git -C "$pkg" status --porcelain -- "${generated[@]}")" ]; then
      die "uncommitted changes in ${generated[*]}: run sync.sh --make-patch to keep them, or --force to drop them"
    fi
    build "$ref" "$scratch/out"
    for d in "${generated[@]}"; do rm -rf "${pkg:?}/$d"; cp -R "$scratch/out/$d" "$pkg/$d"; done
    echo "synced LayoutView from NitroUI $ref ($(git -C "$nitro_ui" rev-parse --short "$ref^{commit}"))"
    ;;

  --check)
    check_ref "$ref"
    build "$ref" "$scratch/out"
    if differs "$scratch/out"; then
      for d in "${generated[@]}"; do diff -r "$scratch/out/$d" "$pkg/$d" || true; done
      die "ios/, android/ and src/fork/ differ from NitroUI $ref + overlay + patch (above: rebuilt, then package)"
    fi
    echo "ok: NitroUI $ref + overlay + patch rebuild ios/, android/ and src/fork/"
    ;;

  --make-patch)
    check_ref "$ref"
    # A file that is neither upstream nor in the overlay would be lost on the next sync.
    upstream_paths="$(for pair in "${files[@]}"; do echo "${pair#*:}"; done)"
    while IFS= read -r path; do
      path="${path#"$pkg/"}"
      if [ -f "$overlay/$path" ]; then
        cmp -s "$pkg/$path" "$overlay/$path" || { cp "$pkg/$path" "$overlay/$path"; echo "overlay: $path"; }
      elif ! grep -qxF "$path" <<<"$upstream_paths"; then
        die "$path is neither an upstream file nor in the overlay: move it to sync/overlay/$path"
      fi
    done < <(cd "$pkg" && find "${generated[@]}" -type f | sort)
    mkdir -p "$scratch/a" "$scratch/b"
    copy_sources "$ref" "$scratch/a"
    for d in "${generated[@]}"; do mkdir -p "$scratch/b/$(dirname "$d")"; cp -R "$pkg/$d" "$scratch/b/$d"; done
    (cd "$scratch" && git diff --no-index --no-color --no-ext-diff --no-prefix a b || true) > "$patch_file"
    echo "wrote sync/layout-view.patch: $(grep -c '^+[^+]' "$patch_file" || true) lines added, $(grep -c '^-[^-]' "$patch_file" || true) removed"
    ;;

  --update)
    new="${2:-}"
    [ -n "$new" ] || die "usage: sync.sh --update REF"
    check_ref "$ref"
    check_ref "$new"
    build "$ref" "$scratch/current"
    if differs "$scratch/current"; then
      die "ios/, android/ or src/fork/ have changes the patch doesn't hold: run --make-patch first"
    fi
    conflicts=()
    for pair in "${files[@]}"; do
      from="${pair%%:*}" to="${pair#*:}"
      relocated "$ref" "$from" "$to" > "$scratch/base"
      relocated "$new" "$from" "$to" > "$scratch/new"
      git merge-file -L "LayoutView (NitroUI $ref + patch)" -L "NitroUI $ref" -L "NitroUI $new" \
        "$pkg/$to" "$scratch/base" "$scratch/new" || conflicts+=("$to")
    done
    echo "$new" > "$here/UPSTREAM"
    echo "moved to NitroUI $new ($(git -C "$nitro_ui" rev-parse --short "$new^{commit}")); sync/UPSTREAM updated"
    if [ ${#conflicts[@]} -gt 0 ]; then
      echo "conflicts to resolve:"
      printf '  %s\n' "${conflicts[@]}"
    fi
    echo "next: resolve any conflicts (and update sync/overlay/ if NitroUI's changes need it), then"
    echo "      sync.sh --make-patch, sync.sh --check, bun run specs, typecheck and build; and set the"
    echo "      nitro-ui-renderer peer range in package.json to match $new"
    [ ${#conflicts[@]} -eq 0 ] || exit 1
    ;;

  *) die "unknown command $1 (see the top of sync.sh)" ;;
esac
