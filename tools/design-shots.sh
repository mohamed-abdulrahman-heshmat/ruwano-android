#!/usr/bin/env bash
# Rebuilds the PNGs of a "Design screenshots" run from its log.
# Usage: tools/design-shots.sh <run-id> [out-dir]
set -euo pipefail
run="$1"
out="${2:-design-shots}"
mkdir -p "$out"
gh run view "$run" --log | grep -o 'SHOT [^ ]*\.png [A-Za-z0-9+/=]*$' | awk -v out="$out" '
  { file = out "/" $2 ".b64"; printf "%s", $3 >> file; files[file] = 1 }
  END { for (f in files) print f }' | while read -r b64; do
    base64 -d "$b64" > "${b64%.b64}"
    rm "$b64"
  done
ls "$out"
