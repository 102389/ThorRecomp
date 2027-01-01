#!/usr/bin/env bash
# Run alongside the included original archive and patch. Build only libtcc.so.
set -euo pipefail
: "${ANDROID_NDK_HOME:?Set Android NDK r27d}"
cd "$(dirname "$0")"
echo '5b57d2fc37304cf60aee41f194af69ab555a458af828f21ddd24f22888c8abc8  tinycc.tar.gz' | sha256sum -c -
ndk="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
work=$(mktemp -d "$PWD/tinycc-rebuild.XXXXXX")
mkdir "$work/source" "$work/android"
tar -xf tinycc.tar.gz --strip-components=1 -C "$work/source"
(cd "$work/source" && patch -p1 < "$OLDPWD/nonexec-stack.patch")
(cd "$work/android" && ../source/configure --cpu=arm64 --targetos=Android --tcc-switches=-nostdlib --cc="$ndk/aarch64-linux-android33-clang" --ar="$ndk/llvm-ar" --disable-static --disable-rpath --config-predefs=no --config-backtrace=no --config-bcheck=no --extra-cflags="-O2 -fPIC" --extra-ldflags="-Wl,-z,max-page-size=16384" && make -j4 libtcc.so LIBS='-lm -ldl')
echo "Rebuilt: $work/android/libtcc.so"
