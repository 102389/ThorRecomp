#!/usr/bin/env bash
set -euo pipefail
mkdir -p build
(cd build/upstream && sha256sum -c ../../backends/gba/sources.sha256)
rustc --edition=2021 --crate-type=rlib --crate-name armv4t build/upstream/crates/armv4t/src/lib.rs -o build/libarmv4t.rlib
rustc --edition=2021 --crate-type=rlib --crate-name thor core/lib.rs -o build/libthor.rlib
args=(--edition=2021 --extern armv4t=build/libarmv4t.rlib --extern thor=build/libthor.rlib backends/gba/main.rs)
rustc "${args[@]}" --test -o build/tests
build/tests
rustc "${args[@]}" -o build/emit
build/emit > build/guest.rs
rustc --edition=2021 --test android-runtime/lib.rs -o build/check
build/check
