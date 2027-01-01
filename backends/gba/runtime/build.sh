#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../../.."
: "${ANDROID_NDK_HOME:?Set Android NDK r27d path}"
ndk="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
base="build/gba-runtime"; up="build/gba-upstream"
mkdir -p "$base"/{host,android,generated}
(cd "$up" && sha256sum -c ../../backends/gba/runtime-sources.sha256)
echo '68ab91017fe16c622486840e4c83c9a37afeff978bd239b5293d61ece587de66  libc.crate' | (cd "$base" && sha256sum -c -)
# Extract the verified crate each time (no network or arbitrary build script).
rm -rf "$base/libc"
mkdir -p "$base/libc"
tar -xf "$base/libc.crate" --strip-components=1 -C "$base/libc"
"$ndk/clang" --target=arm-none-eabi -mcpu=arm7tdmi -marm -c tests/gba/palette.s -o "$base/palette.o"
"$ndk/ld.lld" -Ttext=0x08000000 --entry=_start "$base/palette.o" -o "$base/palette.elf"
"$ndk/llvm-objcopy" -O binary --only-section=.text "$base/palette.elf" "$base/palette.bin"
# Compile exact audited source modules, no optional desktop frontend or other crates.
compile_libs() {
  local out="$1"; shift
  local args=("$@" --edition=2021 --crate-type=rlib -C opt-level=2)
  rustc "${args[@]}" --crate-name armv4t "$up/crates/armv4t/src/lib.rs" -o "$out/libarmv4t.rlib"
  rustc "${args[@]}" --crate-name libc --cfg 'feature="std"' "$base/libc/src/lib.rs" -o "$out/liblibc.rlib"
  rustc "${args[@]}" --crate-name gba_core -L dependency="$out" --extern "armv4t=$out/libarmv4t.rlib" --extern "libc=$out/liblibc.rlib" "$up/crates/gba-core/src/lib.rs" -o "$out/libgba_core.rlib"
}
compile_libs "$base/host"
rustc --edition=2021 --crate-name thor --crate-type=rlib core/lib.rs -o "$base/host/libthor.rlib"
rustc --edition=2021 --extern "thor=$base/host/libthor.rlib" --extern "armv4t=$base/host/libarmv4t.rlib" --extern "gba_core=$base/host/libgba_core.rlib" -L dependency="$base/host" backends/gba/runtime/generate.rs -o "$base/host/generate"
cp "$base/palette.bin" "$base/program.bin"
flags=()
if [[ -n "${GBA_HOMEBREW_FILE:-}" ]]; then
  : "${GBA_HOMEBREW_SHA256:?Provide explicit SHA-256 for your authorized homebrew}"
  [[ "${GBA_HOMEBREW_AUTHORIZED:-}" == yes ]] || { echo 'Only original or expressly authorized homebrew is allowed' >&2; exit 1; }
  [[ "$GBA_HOMEBREW_SHA256" =~ ^[a-f0-9]{64}$ && -f "$GBA_HOMEBREW_FILE" ]] || exit 1
  [[ $(stat -Lc %s "$GBA_HOMEBREW_FILE") -le 262144 ]] || { echo 'Homebrew pilot limit 256 KiB' >&2; exit 1; }
  cp -- "$GBA_HOMEBREW_FILE" "$base/program.bin"
  [[ $(sha256sum "$base/program.bin" | cut -d' ' -f1) == "$GBA_HOMEBREW_SHA256" ]] || { echo 'Homebrew SHA mismatch' >&2; exit 1; }
  flags+=(--cfg gba_generic)
fi
rm -f "$base/generated/"*.c "$base/host/"chunk*.o "$base/android/"chunk*.o
(ulimit -v 1048576; timeout 30s "$base/host/generate" "$base/generated" "$base/program.bin")
for src in "$base"/generated/*.c; do
  gcc -std=c11 -O2 -fPIC -c "$src" -o "$base/host/$(basename "$src" .c).o"
  "$ndk/aarch64-linux-android33-clang" -std=c11 -O2 -g -fno-omit-frame-pointer -fPIC -c "$src" -o "$base/android/$(basename "$src" .c).o"
done
rm -f "$base/host/libguest.a" "$base/android/libguest.a"
ar rcs "$base/host/libguest.a" "$base/host/"chunk*.o
"$ndk/llvm-ar" rcs "$base/android/libguest.a" "$base/android/"chunk*.o
rustc "${flags[@]}" --edition=2021 --test -C opt-level=2 -L dependency="$base/host" --extern "gba_core=$base/host/libgba_core.rlib" -L native="$base/host" -l static=guest android-runtime/gba.rs -o "$base/host/runtime-tests"
timeout 30s "$base/host/runtime-tests" --nocapture --test-threads=1
compile_libs "$base/android" --target aarch64-linux-android -C panic=abort -C debuginfo=2 -C force-frame-pointers=yes
rustc --target aarch64-linux-android --edition=2021 --crate-type=staticlib -C opt-level=2 -C panic=abort -C debuginfo=2 -C force-frame-pointers=yes -L dependency="$base/android" --extern "gba_core=$base/android/libgba_core.rlib" -L native="$base/android" -l static=guest android-runtime/gba.rs -o "$base/android/libthor_gba.a"
