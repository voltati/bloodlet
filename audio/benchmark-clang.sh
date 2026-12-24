#!/usr/bin/env bash
# Benchmark only, Blood 0.0.19. Clang retargets the Android LLVM IR to
# x86_64. Full LTO drops unreachable ARM-specific stdlib code before codegen.
# The native app also uses vectorized std.text. Lower its two NEON operations
# to target-independent vector operations before the emulator-only link.
set -euo pipefail
bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
if [[ "${1:-}" == @*.rsp && -f library.blood ]]; then
    exec python3 "$(dirname "$0")/bench-ir.py" "$bin/x86_64-linux-android28-clang" \
        "${@/--target=aarch64-unknown-linux-android28/--target=x86_64-unknown-linux-android28}"
fi
exec "$bin/x86_64-linux-android28-clang" -flto=full \
    "${@/--target=aarch64-unknown-linux-android28/--target=x86_64-unknown-linux-android28}"
