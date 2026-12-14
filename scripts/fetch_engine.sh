#!/usr/bin/env bash
# Fetches the pinned Pikafish release (engine executable + NNUE + licenses) and
# installs it where AGP expects the native engine and assets.
#
# Upstream: https://github.com/official-pikafish/Pikafish (GPL-3.0)
# Release:  Pikafish-2026-09-06
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION="Pikafish-2026-09-06"
ASSET="Pikafish.2026-09-06.7z"
ASSET_SHA256="41952bbfe2520faceb5902c69e6ab4845cc999841d2b49a95cc1be7867a25e5b"
BIN_SHA256="6c06b8752e10c1ed605fa836d2c9bbf885e9c402b216023040ddf4586f4320b1"
NNUE_SHA256="7d13d73569a9b571ba0eb20cf1596247bc2a42738967e61afef6482b231e900e"

WORK="${YIXIANG_ENGINE_CACHE:-${TMPDIR:-/tmp}/yixiang-pikafish}"
mkdir -p "$WORK"

BIN_DST="$ROOT/app/src/main/jniLibs/arm64-v8a/libpikafish_engine.so"
NNUE_DIR="$ROOT/app/src/main/assets/pikafish"
NNUE_DST="$NNUE_DIR/pikafish.nnue"
LICENSE_DST="$ROOT/app/src/main/assets/licenses"

mkdir -p "$(dirname "$BIN_DST")" "$NNUE_DIR" "$LICENSE_DST"

sha256() { sha256sum "$1" | cut -d' ' -f1; }

need_download=1
if [ -f "$WORK/$ASSET" ] && [ "$(sha256 "$WORK/$ASSET")" = "$ASSET_SHA256" ]; then
  need_download=0
fi

if [ "$need_download" = "1" ]; then
  URL_PROXY="https://gh-proxy.com/https://github.com/official-pikafish/Pikafish/releases/download/$VERSION/$ASSET"
  URL_DIRECT="https://github.com/official-pikafish/Pikafish/releases/download/$VERSION/$ASSET"
  echo "Downloading $ASSET ..."
  if ! curl -fL --retry 3 --connect-timeout 30 -o "$WORK/$ASSET.part" "$URL_PROXY"; then
    echo "Proxy download failed, retrying directly ..."
    curl -fL --retry 3 --connect-timeout 30 -o "$WORK/$ASSET.part" "$URL_DIRECT"
  fi
  mv "$WORK/$ASSET.part" "$WORK/$ASSET"
fi

echo "$ASSET_SHA256  $WORK/$ASSET" | sha256sum -c -

if [ ! -d "$WORK/extracted" ]; then
  if ! command -v 7z >/dev/null 2>&1; then
    echo "7z is required to extract $ASSET (install p7zip-full)" >&2
    exit 1
  fi
  mkdir -p "$WORK/extracted"
  7z x -y -o"$WORK/extracted" "$WORK/$ASSET" > /dev/null
fi

BIN_SRC="$WORK/extracted/Pikafish-Android-arm64-universal"
NNUE_SRC="$WORK/extracted/pikafish.nnue"

echo "$BIN_SHA256  $BIN_SRC" | sha256sum -c -
echo "$NNUE_SHA256  $NNUE_SRC" | sha256sum -c -

install -m 0755 "$BIN_SRC" "$BIN_DST"
install -m 0644 "$NNUE_SRC" "$NNUE_DST"

# Licenses and provenance shipped inside the APK.
cp -f "$ROOT/third_party/licenses/Pikafish-Copying.txt" "$LICENSE_DST/Pikafish-Copying.txt"
cp -f "$ROOT/third_party/licenses/Pikafish-NNUE-License.md" "$LICENSE_DST/Pikafish-NNUE-License.md"
cp -f "$ROOT/third_party/licenses/Pikafish-AUTHORS" "$LICENSE_DST/Pikafish-AUTHORS.txt"
cp -f "$ROOT/third_party/licenses/LXGW-WenKai-OFL.txt" "$LICENSE_DST/LXGW-WenKai-OFL.txt" 2>/dev/null || true

echo "Engine installed:"
echo "  $BIN_DST ($(stat -c%s "$BIN_DST") bytes)"
echo "  $NNUE_DST ($(stat -c%s "$NNUE_DST") bytes)"
