#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
cache="${GOCCIA_CACHE:-$PWD/build/models}"
mkdir -p "$cache" app/libs app/src/main/assets/{parakeet,tiny}
base=https://github.com/k2-fsa/sherpa-onnx/releases/download
fetch() {
    local file="$cache/$1" hash="$2" url="$base/$3"
    if ! echo "$hash  $file" | sha256sum --check --status; then
        curl --fail --location --retry 3 "$url" -o "$file.part"
        echo "$hash  $file.part" | sha256sum --check
        mv "$file.part" "$file"
    fi
}
fetch sherpa.aar 0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087 \
    v2.0.4/sherpa-onnx-static-link-onnxruntime-2.0.4.aar
cp "$cache/sherpa.aar" app/libs/
fetch tiny.tar.bz2 c46116994e539aa165266d96b325252728429c12535eb9d8b6a2b10f129e66b1 \
    asr-models/sherpa-onnx-whisper-tiny.tar.bz2
fetch parakeet.tar.bz2 a2bc508667e1016024d4a335627c1f3d866a0b9e70a2279fed299b18e756e3d1 \
    asr-models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8.tar.bz2
for model in tiny parakeet; do
    tar -xjf "$cache/$model.tar.bz2" -C "app/src/main/assets/$model" \
        --strip-components=1 --wildcards '*/*.int8.onnx' '*/*tokens.txt'
done
