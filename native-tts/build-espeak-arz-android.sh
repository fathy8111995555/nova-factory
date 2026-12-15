#!/bin/sh
# Build the espeak-ng-arz fork for Android arm64 and report the REAL size.
# This is the exact build that produced 743,024 bytes (stripped) on 2026-12-14.
#
#   ./build-espeak-arz-android.sh /path/to/android-ndk-r27c [abi]
#
# Notes:
#  - the fork's arz voice lives in dictsource/arz_*, phsource/ph_arz and
#    src/libespeak-ng/dictionary.c (STRESSPOSN_CAIRENE). A stock espeak-ng will
#    compile and produce worse phonemes with no error, so check the voice is there.
#  - USE_LIBSONIC / USE_LIBPCAUDIO / USE_MBROLA off: we only need text -> phonemes.
#  - the `data` target must be built with a NATIVE compiler; the compiled
#    espeak-ng-data is architecture independent.
set -e
NDK="${1:?usage: $0 /path/to/android-ndk [arm64-v8a]}"
ABI="${2:-arm64-v8a}"
SRC="$(cd "$(dirname "$0")" && pwd)"
STRIP="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip"

cmake -S "$SRC" -B "$SRC/build-android" \
  -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI="$ABI" -DANDROID_PLATFORM=android-24 \
  -DBUILD_SHARED_LIBS=ON -DUSE_LIBSONIC=OFF -DUSE_LIBPCAUDIO=OFF \
  -DUSE_ASYNC=OFF -DUSE_MBROLA=OFF -DENABLE_TESTS=OFF -DCMAKE_BUILD_TYPE=Release
cmake --build "$SRC/build-android" -j"$(nproc 2>/dev/null || echo 2)" --target espeak-ng

LIB="$SRC/build-android/src/libespeak-ng/libespeak-ng.so"
echo "unstripped: $(stat -c %s "$LIB") bytes"
"$STRIP" --strip-unneeded "$LIB"
echo "stripped:   $(stat -c %s "$LIB") bytes   ($(du -k "$LIB" | cut -f1) KB)"
file "$LIB"

cmake -S "$SRC" -B "$SRC/build-native" -DCMAKE_BUILD_TYPE=Release \
  -DUSE_LIBSONIC=OFF -DUSE_LIBPCAUDIO=OFF -DUSE_ASYNC=OFF -DUSE_MBROLA=OFF -DENABLE_TESTS=OFF
cmake --build "$SRC/build-native" -j"$(nproc 2>/dev/null || echo 2)" --target data
echo "arz_dict:   $(stat -c %s "$SRC/build-native/espeak-ng-data/arz_dict") bytes"
echo
echo "sanity: the arm64 library must export the two calls the front end makes:"
"$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-nm" -D "$LIB" \
  | grep -E "espeak_Initialize|espeak_SetVoiceByName|espeak_TextToPhonemes"
