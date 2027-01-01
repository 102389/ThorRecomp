#!/usr/bin/env bash
set -euo pipefail
bash build-host.sh
: "${ANDROID_JAR:?Set ANDROID_JAR to the API 35 platform jar}"
out=$(mktemp -d "$PWD/build/dev.XXXXXX")
trap 'rm -rf "$out"' EXIT
mkdir -p "$out"/{classes,lib/arm64-v8a,assets/notices}
cp build/upstream/LICENSE-* "$out/assets/notices/"
rustc --target aarch64-linux-android --edition=2021 --crate-type=lib --emit=obj \
  -C panic=abort -C opt-level=2 android-runtime/lib.rs -o "$out/native.o"
lld="$(rustc --print sysroot)/lib/rustlib/$(rustc -vV | sed -n 's/^host: //p')/bin/rust-lld"
"$lld" -flavor gnu -shared --no-undefined -z noexecstack -z max-page-size=16384 \
  -soname libthor.so "$out/native.o" -o "$out/lib/arm64-v8a/libthor.so"
javac --release 11 -cp "$ANDROID_JAR" -d "$out/classes" app/MainActivity.java
d8 --min-api 33 --lib "$ANDROID_JAR" --output "$out" "$out"/classes/org/thorrecomp/dev/*.class
aapt2 link -I "$ANDROID_JAR" --manifest app/AndroidManifest.xml -A "$out/assets" -o "$out/raw.apk"
(cd "$out" && zip -q raw.apk classes.dex lib/arm64-v8a/libthor.so)
zipalign -f -P 16 4 "$out/raw.apk" "$out/aligned.apk"
keytool -genkeypair -keystore "$out/temp.p12" -alias dev -keyalg RSA -keysize 2048 \
  -storepass android -keypass android -dname "CN=ThorRecomp Local Test" -validity 365
apksigner sign --ks "$out/temp.p12" --ks-pass pass:android --out "$out/dev.apk" "$out/aligned.apk"
apksigner verify --verbose "$out/dev.apk"
zipalign -c -P 16 4 "$out/dev.apk"
cp "$out/dev.apk" build/ThorRecomp-dev-arm64.apk
sha256sum build/ThorRecomp-dev-arm64.apk
