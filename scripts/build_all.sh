#!/usr/bin/env bash
# Build DogeHax: compile the wasm, pack the EPW, write the single-file HTML.
# Needs a JDK 17+ on the PATH or in JAVA_HOME. Everything else is in the tree.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
PARTS="${PARTS:-$ROOT/wasm_gc_teavm/parts}"
TEMPLATE="${TEMPLATE:-$ROOT/wasm_gc_teavm/template/offline-template.html}"
OUT="${1:-$ROOT/DogeHax_v3.html}"
case "$OUT" in /*) ;; *) OUT="$(cd "$(dirname "$OUT")" && pwd)/$(basename "$OUT")" ;; esac

cd "$ROOT/wasm_gc_teavm"
rm -rf javascript/classes.wasm javascript/classes.wasm.teadbg javascript/classes.wasm-deobfuscator.wasm javascript/classes.wasm-runtime.js build
./gradlew buildWasmGC --rerun-tasks --no-daemon --console=plain

J=javascript
java -Xmx1g -jar buildtools/closure-compiler.jar --compilation_level ADVANCED_OPTIMIZATIONS \
    --assume_function_wrapper --emit_use_strict --isolation_mode IIFE \
    --js ../src/wasm-gc-teavm/js/externs.js ../src/wasm-gc-teavm/js/eagruntime_util.js \
    ../src/wasm-gc-teavm/js/eagruntime_main.js ../src/wasm-gc-teavm/js/platformApplication.js \
    ../src/wasm-gc-teavm/js/platformAssets.js ../src/wasm-gc-teavm/js/platformAudio.js \
    ../src/wasm-gc-teavm/js/platformFilesystem.js ../src/wasm-gc-teavm/js/platformInput.js \
    ../src/wasm-gc-teavm/js/platformNetworking.js ../src/wasm-gc-teavm/js/platformOpenGL.js \
    ../src/wasm-gc-teavm/js/platformRuntime.js ../src/wasm-gc-teavm/js/platformScreenRecord.js \
    ../src/wasm-gc-teavm/js/platformVoiceClient.js ../src/wasm-gc-teavm/js/platformWebRTC.js \
    ../src/wasm-gc-teavm/js/platformWebView.js ../src/wasm-gc-teavm/js/clientPlatformSingleplayer.js \
    ../src/wasm-gc-teavm/js/serverPlatformSingleplayer.js ../src/wasm-gc-teavm/js/WASMGCBufferAllocator.js \
    ../src/wasm-gc-teavm/js/fix-webm-duration.js ../src/wasm-gc-teavm/js/teavm_runtime.js \
    ../src/wasm-gc-teavm/js/eagruntime_entrypoint.js \
    --js_output_file "$J/eagruntime.js"

python3 -I "$SCRIPT_DIR/build_epw.py" "$PARTS" "$OUT" \
    --wasm "$J/classes.wasm" --teadbg "$J/classes.wasm.teadbg" \
    --deobfuscator "$J/classes.wasm-deobfuscator.wasm" --eagruntime "$J/eagruntime.js" \
    --template "$TEMPLATE" --version v3
