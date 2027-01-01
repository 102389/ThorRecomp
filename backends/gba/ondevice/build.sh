#!/usr/bin/env bash
# Offline source staging only. Run from repo with exact reviewed dependencies.
set -euo pipefail
cd "$(dirname "$0")/../../.."
: "${ANDROID_NDK_HOME:?Set Android NDK r27d path}"
ndk="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
base="$PWD/build/gba-runtime"; localdir="$base/ondevice"
deps="$PWD/build/gba-tcc-deps"; recipe="$PWD/backends/gba/ondevice"
[[ -z "${GBA_HOMEBREW_FILE:-}" ]] || { echo "Local compiler manager uses original diagnostic only"; exit 1; }
(cd "$deps" && sha256sum -c "$recipe/deps.sha256")
bash backends/gba/runtime/build.sh
mkdir -p "$localdir"
rm -rf "$localdir"/{tinycc,cfg-if,libloading,host,cross,android,include}
mkdir -p "$localdir"/{tinycc,cfg-if,libloading,host,cross,android,include}
tar -xf "$deps/tinycc.tar.gz" -C "$localdir/tinycc" --strip-components=1
tar -xf "$deps/cfg-if.crate" -C "$localdir/cfg-if" --strip-components=1
tar -xf "$deps/libloading.crate" -C "$localdir/libloading" --strip-components=1
(cd "$localdir/tinycc" && patch -p1 < "$recipe/nonexec-stack.patch")
cp "$localdir/tinycc/include/tccdefs.h" "$recipe/stdint.h" "$localdir/include/"
python3 "$recipe/stage.py" build/gba-upstream/crates/recomp-core/src/tcc.rs "$localdir/tcc.rs"
common=(--disable-static --disable-rpath --config-predefs=no --config-backtrace=no --config-bcheck=no)
(cd "$localdir/host" && ../tinycc/configure "${common[@]}" --cpu=x86_64 && make -j4 libtcc.so LIBS='-lm -ldl')
(cd "$localdir/cross" && ../tinycc/configure "${common[@]}" --cpu=arm64 --targetos=Android --tcc-switches=-nostdlib --cc=gcc && make -j4 libtcc.so LIBS='-lm -ldl')
(cd "$localdir/android" && ../tinycc/configure "${common[@]}" --cpu=arm64 --targetos=Android --tcc-switches=-nostdlib --cc="$ndk/aarch64-linux-android33-clang" --ar="$ndk/llvm-ar" --extra-cflags="-O2 -g -fno-omit-frame-pointer -fPIC" --extra-ldflags="-Wl,-z,max-page-size=16384,--build-id=sha1" && make -j4 libtcc.so LIBS='-lm -ldl')
compile_rust() {
    local out="$base/$1"; shift
    rustc "$@" --edition=2018 --crate-name cfg_if --crate-type=rlib -C opt-level=2 "$localdir/cfg-if/src/lib.rs" -o "$out/libcfg_if.rlib"
    rustc "$@" --edition=2015 --crate-name libloading --crate-type=rlib -C opt-level=2 -L dependency="$out" --extern cfg_if="$out/libcfg_if.rlib" "$localdir/libloading/src/lib.rs" -o "$out/liblibloading.rlib"
}
compile_rust host
compile_rust android --target aarch64-linux-android -C panic=abort -C debuginfo=2 -C force-frame-pointers=yes
"$ndk/clang" --target=arm-none-eabi -mcpu=arm7tdmi -c tests/gba/thumb.s -o "$base/thumb.o"
"$ndk/ld.lld" -Ttext=0x08000000 --entry=_start "$base/thumb.o" -o "$base/thumb.elf"
"$ndk/llvm-objcopy" -O binary --only-section=.text "$base/thumb.elf" "$base/thumb.bin"
common_rust=(--cfg gba_ondevice --edition=2021 -C opt-level=2)
build_native() {
    local arch="$1"; shift; local out="$base/$arch"
    rustc "${common_rust[@]}" "$@" -L dependency="$out" --extern gba_core="$out/libgba_core.rlib" --extern armv4t="$out/libarmv4t.rlib" --extern libloading="$out/liblibloading.rlib" -L native="$out" -l static=guest android-runtime/gba.rs -o "$out/ondevice-${arch}"
}
build_native host --test
THOR_TCC_HOST="$localdir/host" THOR_TCC_INCLUDE="$localdir/include" timeout 40s "$base/host/ondevice-host" --nocapture --test-threads=1
build_native android --target aarch64-linux-android --crate-type=staticlib -C panic=abort -C debuginfo=2 -C force-frame-pointers=yes
# Compile the original fixture with the host-build of the exact Android TCC target.
python3 "$recipe/cross-smoke.py" "$localdir/cross/libtcc.so" "$localdir/include" "$base/generated/chunk0000.c" "$localdir/cross/guest.so"
"$ndk/llvm-readelf" -h -l -d "$localdir/cross/guest.so"
