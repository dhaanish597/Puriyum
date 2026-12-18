#!/usr/bin/env bash
# Download and verify the Whisper encoder models listed in
# app/src/main/assets/models/manifest.json. Idempotent: files that already exist with a
# matching SHA-256 are left alone; a file with a wrong SHA-256 makes the script fail.
#
# Usage: scripts/fetch_models.sh [--ci] [--with-fp32]
#   (default)    fetch the models marked "committed": true into app/src/main/assets/models/
#                (the int8 encoder that ships in the APK).
#   --ci         same as default (kept so CI calls stay explicit); nothing is downloaded when
#                the int8 model is committed to git.
#   --with-fp32  additionally fetch the fp32 encoder into models_cache/ only. It is never
#                placed in the assets folder because it would be packed into the APK.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MANIFEST="$ROOT/app/src/main/assets/models/manifest.json"
CACHE_DIR="$ROOT/models_cache"

WITH_FP32=0
for arg in "$@"; do
  case "$arg" in
    --ci) ;;
    --with-fp32) WITH_FP32=1 ;;
    *) echo "usage: $0 [--ci] [--with-fp32]" >&2; exit 2 ;;
  esac
done

PY="$ROOT/.venv/bin/python"
[ -x "$PY" ] || PY="$(command -v python3)"

sha256_of() { shasum -a 256 "$1" | cut -d' ' -f1; }
size_of() { wc -c < "$1" | tr -d ' '; }

# One line per model: file<TAB>sha256<TAB>size<TAB>committed<TAB>location<TAB>sourceUrl
rows="$("$PY" - "$MANIFEST" <<'PYEOF'
import json, sys
for m in json.load(open(sys.argv[1]))["models"]:
    print("\t".join([m["file"], m["sha256"], str(m["sizeBytes"]), str(m["committed"]).lower(), m["location"], m["sourceUrl"]]))
PYEOF
)"

mkdir -p "$CACHE_DIR"
status=0
while IFS=$'\t' read -r file expected size committed location url; do
  [ -n "$file" ] || continue
  if [ "$committed" != "true" ] && [ "$WITH_FP32" -ne 1 ]; then
    echo "skip   $file (use --with-fp32)"
    continue
  fi
  target="$ROOT/$location/$file"
  mkdir -p "$(dirname "$target")"
  if [ -f "$target" ]; then
    actual="$(sha256_of "$target")"
    if [ "$actual" = "$expected" ]; then
      echo "ok     $file"
    else
      echo "ERROR  $file: SHA-256 mismatch (expected $expected, got $actual)" >&2
      status=1
    fi
    continue
  fi
  echo "fetch  $file"
  partial="$CACHE_DIR/$file.partial"
  if ! curl --fail --location --silent --show-error --output "$partial" "$url"; then
    rm -f "$partial"
    echo "ERROR  $file: download failed from $url" >&2
    status=1
    continue
  fi
  got_size="$(size_of "$partial")"
  if [ "$got_size" != "$size" ]; then
    rm -f "$partial"
    echo "ERROR  $file: downloaded $got_size bytes, expected $size" >&2
    status=1
    continue
  fi
  actual="$(sha256_of "$partial")"
  if [ "$actual" != "$expected" ]; then
    rm -f "$partial"
    echo "ERROR  $file: downloaded file has wrong SHA-256 (expected $expected, got $actual)" >&2
    status=1
    continue
  fi
  mv "$partial" "$target"
  echo "ok     $file"
done <<< "$rows"

exit "$status"
