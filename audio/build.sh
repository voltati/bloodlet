#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
out="$1"
abi="$out/jni/arm64-v8a"
src="$PWD"
arch=aarch64
runtime=()
if [[ -n "${3:-}" || "${2:-}" == bench-x86 ]]; then
    mkdir -p "$out/src"
    rm -f "$out/src/"*.blood
    cp ./*.blood "$out/src/"
    if [[ -n "${3:-}" ]]; then
        cp "$3/"*.blood "$out/src/"
        runtime=(--rt-prefix goccia)
    fi
    cd "$out/src"
fi
if [[ "${2:-}" == bench-x86 ]]; then
    abi="$out/jni/x86_64"
    arch=x86_64
    # Keep compiler caches entirely separate from real ARM builds.
    export BLOOD_CC="$src/benchmark-clang.sh"
fi
mkdir -p "$abi"
ndk="${ANDROID_NDK_HOME:-${ANDROID_HOME:?}/ndk/28.2.13676358}"
export ANDROID_NDK_HOME="$ndk"
blood="${BLOOD:-$HOME/.blood/toolchains/v0.0.19/blood}"
if [[ ! -x "$blood" ]]; then blood=blood; fi
if [[ "$("$blood" --version)" != "blood 0.0.19 "* ]]; then
    echo "Expected Blood 0.0.19. Set BLOOD to its executable." >&2
    exit 1
fi
"$blood" build goccia_audio --release --target android-arm64 --emit cdylib "${runtime[@]}" \
    --emit-header "$out/audio.h" -o "$abi/libgoccia_audio.so"
if [[ -n "${3:-}" ]]; then
    mkdir -p "$out/bridge/lib"
    cp "$3/../bridge/"*.blood "$out/bridge/"
    cp "$abi/libgoccia_audio.so" "$out/bridge/lib/"
    cd "$out/bridge"
    "$blood" build goccia_jni --release --target android-arm64 --emit cdylib \
        --rt-prefix adapter --emit-header "$out/jni.h" -o "$abi/libgoccia_jni.so"
    exit 0
fi
"$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/$arch-linux-android28-clang" \
    -shared -fPIC -O3 -Wall -Werror -Wl,-z,defs -Wl,-z,max-page-size=16384 \
    -I"$out" "$src/bridge.c" -L"$abi" -lgoccia_audio -o "$abi/libgoccia_jni.so"
if [[ "${2:-}" == bench-x86 && -z "${3:-}" ]]; then
    "$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/$arch-linux-android28-clang" \
        -shared -fPIC -O3 -Wall -Werror -Wl,-z,defs -Wl,-z,max-page-size=16384 \
        -I"$out" "$src/meter-probe.c" -L"$abi" -lgoccia_audio -o "$abi/libmeter_probe.so"
fi
