#!/usr/bin/env bash
set -euo pipefail

# Build Stockfish-master (commit aa2931684e53f1d165726dcdf1a70c9f2a26c351)
# for Android arm64-v8a using Android NDK 30.0.16248370 (matching upstream arm_compilation.yml)
# and place libstockfish.so + nn-c4ea7c94357a.nnue directly into this app project.
#
# Usage:
#   ./scripts/build_stockfish_android.sh /path/to/Stockfish-master.zip

ARCHIVE_PATH="${1:-public/assets/aistudio/Stockfish-master_4030a5aa.md}"
NDK_VERSION="${NDK_VERSION:-30.0.16248370}"
ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}"
NDK_ROOT="${ANDROID_NDK_ROOT:-$ANDROID_SDK_ROOT/ndk/$NDK_VERSION}"
NNUE_NAME="nn-c4ea7c94357a.nnue"

if [ ! -d "$NDK_ROOT" ]; then
  echo "Android NDK not found at $NDK_ROOT"
  echo "Install it via: sdkmanager \"ndk;$NDK_VERSION\""
  exit 1
fi

HOST_TAG="$(uname -s | tr '[:upper:]' '[:lower:]')-x86_64"
COMPILER="$NDK_ROOT/toolchains/llvm/prebuilt/$HOST_TAG/bin/aarch64-linux-android24-clang++"
if [ ! -x "$COMPILER" ]; then
  echo "Compiler not found: $COMPILER"
  exit 1
fi

WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

echo "[1/4] Extracting $ARCHIVE_PATH..."
unzip -q "$ARCHIVE_PATH" -d "$WORK_DIR"
SRC_DIR="$WORK_DIR/Stockfish-master/src"

echo "[2/4] Downloading official NNUE network ($NNUE_NAME)..."
(cd "$SRC_DIR" && bash ../scripts/net.sh)

echo "[3/4] Compiling Stockfish for Android arm64-v8a..."
make -C "$SRC_DIR" -j"$(nproc 2>/dev/null || echo 4)" build \
  ARCH=armv8 COMP=ndk COMPCXX="$COMPILER"

echo "[4/4] Installing libstockfish.so and $NNUE_NAME into app module..."
mkdir -p app/src/main/jniLibs/arm64-v8a app/src/main/assets
cp "$SRC_DIR/stockfish" app/src/main/jniLibs/arm64-v8a/libstockfish.so
chmod +x app/src/main/jniLibs/arm64-v8a/libstockfish.so
cp "$SRC_DIR/$NNUE_NAME" "app/src/main/assets/$NNUE_NAME"

echo "Done! Rebuild the APK (or import these two files directly in Screen Analyzer -> Stockfish Engine)."
