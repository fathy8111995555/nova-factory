#!/usr/bin/env bash
# arm64 gate for libnova_llama.so, with no arm64 device and no arm64 runner.
#
# What it proves: the shipped arm64-v8a library (the exact bytes in
# app/src/main/jniLibs/arm64-v8a/libnova_llama.so) is dlopen'd by an arm64
# process, its ARM64 code runs (including the NEON q8_0_4x8 repack path that no
# x86_64 build takes), and nativeInit + nativeGenerate produce an answer on the
# pinned Qwen2.5-0.5B-Instruct Q4_K_M model.
#
# What it does not prove: the Android linker, the app sandbox, 16 KB-page
# devices, or anything the rest of the APK does. It narrows the arm64 gap to
# "Android runtime", it does not close it. Fa's phone stays the real arm64 gate.
#
# Wired into nova.yml as the step "The arm64 library loads and generates (qemu, arm64 Linux, not
# Android)", and usable by hand from the repo root on an x86_64 Ubuntu host (it installs
# gcc-aarch64-linux-gnu and qemu-user-static from the distribution):
#   bash scripts/arm64-qemu-gate/run.sh [path/to/libnova_llama.so]
#
# Exit codes: 0 pass, 1 harness/setup failure, 2 dlopen/relocation failure,
# 4 model load failure, 5 generation failure, 6 output did not contain a 4.
set -euo pipefail

SO=${1:-app/src/main/jniLibs/arm64-v8a/libnova_llama.so}
WORK=${WORK:-/tmp/arm64-gate}
HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)

MODEL_SHA=74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db
MODEL_URL=https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf
JNI_URL=https://raw.githubusercontent.com/openjdk/jdk17u/master/src/java.base/share/native/include/jni.h
JNI_MD_URL=https://raw.githubusercontent.com/openjdk/jdk17u/master/src/java.base/unix/native/include/jni_md.h

[ -f "$SO" ] || { echo "GATE_ERROR: $SO not found (run from the repo root)"; exit 1; }
SO=$(cd "$(dirname "$SO")" && pwd)/$(basename "$SO")
mkdir -p "$WORK"
cd "$WORK"

# A download that dies on a slow or flaky runner used to fail the whole gate with curl's exit 28.
# Every fetch now retries with backoff, resumes a partial file, and prints how long it took, so the
# next failure says which download ate the time instead of only an exit code.
fetch() {
  name=$1; url=$2; out=$3
  started=$(date +%s)
  for attempt in 1 2 3 4 5; do
    if curl -fL --retry 3 --retry-delay 5 --retry-all-errors --connect-timeout 30 -C - -o "$out" "$url"; then
      echo "download $name: $(( $(date +%s) - started ))s, $(stat -c%s "$out" 2>/dev/null || echo 0) bytes, attempt $attempt"
      return 0
    fi
    echo "download $name: attempt $attempt failed after $(( $(date +%s) - started ))s, retrying"
    sleep $((attempt * 5))
  done
  echo "GATE_ERROR: download $name failed 5 times: $url"
  return 1
}

echo "== tools =="
# The musl cross toolchain used to be fetched from musl.cc, and the runner could not reach it:
# five attempts, curl exit 28, zero bytes, 725 s gone and the whole build red for a download that
# has nothing to do with the library. The runner's own Ubuntu archive carries an aarch64 cross
# compiler and qemu, so nothing here comes from a single third-party host any more.
if ! command -v aarch64-linux-gnu-gcc >/dev/null 2>&1 || ! { command -v qemu-aarch64-static >/dev/null 2>&1 || command -v qemu-aarch64 >/dev/null 2>&1; }; then
  sudo apt-get update -qq
  sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq gcc-aarch64-linux-gnu libc6-dev-arm64-cross
  # The static qemu is not in every Ubuntu release ("Package 'qemu-user-static' has no
  # installation candidate" on the 24.04 runner), and the dynamic one is the same emulator.
  sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq qemu-user-static \
    || sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq qemu-user
fi
CC=aarch64-linux-gnu-gcc
QEMU=$(command -v qemu-aarch64-static || command -v qemu-aarch64)
SYSROOT=/usr/aarch64-linux-gnu
"$CC" --version | head -1
"$QEMU" --version | head -1
[ -d "$SYSROOT/lib" ] || { echo "GATE_ERROR: no aarch64 sysroot at $SYSROOT"; exit 1; }

# The library was linked against Android's names (liblog, libandroid, libm, libdl, libc...). The
# Android-only two are the shim. The rest must resolve to the SAME glibc objects the driver already
# loaded: naming a symlink libm.so next to libm.so.6 made the loader open a second copy of glibc and
# the process died with SIGSEGV inside dlopen (exit 139). Rewriting the names in a copy of the
# library lets the loader find the one libc by its own soname instead.
LIBS=$WORK/libs
mkdir -p "$LIBS"
command -v patchelf >/dev/null 2>&1 || sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq patchelf

echo "== model =="
mkdir -p model
# A model the caller already downloaded is reused instead of pulling another 491 MB.
if [ -n "${MODEL:-}" ] && [ -f "$MODEL" ] && echo "$MODEL_SHA  $MODEL" | sha256sum -c - >/dev/null 2>&1; then
  echo "model: reusing $MODEL ($(stat -c%s "$MODEL") bytes, digest matches)"
  cp -f "$MODEL" model/test-model.gguf
elif [ -f model/test-model.gguf ] && echo "$MODEL_SHA  model/test-model.gguf" | sha256sum -c - >/dev/null 2>&1; then
  echo "model: reusing the cached copy in $WORK ($(stat -c%s model/test-model.gguf) bytes)"
else
  fetch model "$MODEL_URL" model/test-model.gguf || exit 1
fi
echo "$MODEL_SHA  model/test-model.gguf" | sha256sum -c -
ls -l model/test-model.gguf

echo "== build shim + driver =="
mkdir -p inc libs
[ -f inc/jni.h ] || fetch jni-header "$JNI_URL" inc/jni.h || exit 1
[ -f inc/jni_md.h ] || fetch jni-md-header "$JNI_MD_URL" inc/jni_md.h || exit 1
"$CC" -O1 -fPIC -shared -o "$LIBS/liblog.so" "$HERE/shim.c" -ldl -Wl,-soname,liblog.so
"$CC" -O1 -fPIC -shared -o "$LIBS/libandroid.so" "$HERE/shim.c" -ldl -Wl,-soname,libandroid.so
"$CC" -O1 -fPIC -shared -o "$LIBS/libbioniccompat.so" "$HERE/shim.c" -ldl -Wl,-soname,libbioniccompat.so
"$CC" -O1 -I inc -o "$WORK/driver" "$HERE/driver.c" -ldl

echo "== guest root =="
cp "$SO" "$LIBS/libnova_llama.so"
for pair in libm.so:libm.so.6 libdl.so:libdl.so.2 libc.so:libc.so.6 libpthread.so:libpthread.so.0 \
            librt.so:librt.so.1 libstdc++.so:libstdc++.so.6 libgcc_s.so:libgcc_s.so.1; do
  want=${pair%%:*}; have=${pair##*:}
  patchelf --replace-needed "$want" "$have" "$LIBS/libnova_llama.so" || true
done
echo "the library's needed libraries:"
patchelf --print-needed "$LIBS/libnova_llama.so" || true
ls -l "$LIBS"

echo "== run: arm64 dlopen + nativeInit + nativeGenerate =="
set +e
LD_PRELOAD=$LIBS/libbioniccompat.so LD_LIBRARY_PATH=$LIBS \
  "$QEMU" -L "$SYSROOT" "$WORK/driver" "$LIBS/libnova_llama.so" "$WORK/model/test-model.gguf" 32 512 2 \
  2>&1 | tee gate.log
rc=${PIPESTATUS[0]}
set -e

echo "== result =="
grep -E '^(DLOPEN_OK|SYMBOLS_OK|NATIVE_INIT|NATIVE_GENERATE|NATIVE_STATS|RESULT|GATE_)' gate.log || true
if [ "$rc" -ne 0 ]; then
  echo "GATE_FAIL: driver exited $rc"
  case "$rc" in
    2) echo "  dlopen/relocation: a symbol the arm64 library needs is missing from the shim or the sysroot";;
    4) echo "  nativeInit returned 0: model load or context init failed";;
    5) echo "  nativeGenerate returned null";;
  esac
  exit "$rc"
fi
out=$(sed -n '/OUT_BEGIN/,/OUT_END/p' gate.log | sed '1d;$d')
echo "reply: [$out]"
case "$out" in
  *4*) echo "GATE_PASS: arm64 library loaded and generated on the pinned model"; exit 0;;
  *)   echo "GATE_FAIL: expected a 4, got [$out]"; exit 6;;
esac
