#!/usr/bin/env bash
# Build the separate command-line phonemizer and compile its dictionaries on the host.
set -euo pipefail
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the installed Android NDK}"
root=$(cd -- "$(dirname -- "$0")/.." && pwd)
abi=${1:-arm64-v8a}
case "$abi" in arm64-v8a|x86_64) ;; *) exit 2 ;; esac
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
archive=$work/fork.tar.gz
revision=608ae27657690b44f18559a44f68b743e7c5604e
curl --fail --silent --show-error --location --retry 2 \
  "https://huggingface.co/oddadmix/tiny-voca-neural-egyptian-code-switching/resolve/$revision/espeak-ng-arz.tar.gz" \
  -o "$archive"
printf '%s  %s\n' d6d1c6444acd0263b2aebcebf87fe516e3a8708fed012af8607ecb8044e9030f "$archive" | sha256sum -c -
mkdir "$work/src"
tar --extract --gzip --file "$archive" --directory "$work/src" --no-same-owner --no-same-permissions
common=(-DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DENABLE_TESTS=OFF -DUSE_LIBSONIC=OFF -DUSE_MBROLA=OFF -DUSE_LIBPCAUDIO=OFF)
cmake -S "$work/src" -B "$work/host" "${common[@]}"
cmake --build "$work/host" --target data --parallel 4
cmake -S "$work/src" -B "$work/android" "${common[@]}" \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-26 -DCOMPILE_INTONATIONS=OFF
cmake --build "$work/android" --target espeak-ng-bin --parallel 4

data="$work/host/espeak-ng-data"
asset="$root/nova-app/src/main/assets/arz-data"
lib="$root/nova-app/src/main/jniLibs/$abi"
mkdir -p "$lib" "$asset/lang/sem" "$asset/lang/gmw"
for f in arz_dict en_dict phondata phonindex phontab intonations; do install -m 644 "$data/$f" "$asset/$f"; done
install -m 644 "$data/lang/sem/arz" "$asset/lang/sem/arz"
for f in en en-US; do install -m 644 "$data/lang/gmw/$f" "$asset/lang/gmw/$f"; done
install -m 644 "$work/src/COPYING" "$asset/COPYING"
printf '%s\n' "$revision" > "$asset/revision"
install -m 755 "$work/android/src/espeak-ng" "$lib/libnova_arz.so"
printf '%s\n' 'النهارده هنرُوح المكتبة' | "$work/host/src/espeak-ng" --path="$work/host" -q --ipa '--sep=|' -v arz --stdin | grep -F '|'
printf '%s\n' 'tracking number' | "$work/host/src/espeak-ng" --path="$work/host" -q --ipa '--sep=|' -v en-us --stdin | grep -F '|'
