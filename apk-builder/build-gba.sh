#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Set API 35 android.jar}"
: "${ANDROID_NDK_HOME:?Set NDK r27d}"
ndk="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
bash backends/gba/runtime/build.sh
out=$(mktemp -d "$PWD/build/gba-apk.XXXXXX")
trap 'rm -rf "$out"' EXIT
mkdir -p "$out"/{classes,lib/arm64-v8a,assets/notices/gba,assets/notices/libc}
cp build/gba-upstream/LICENSE-{MIT,APACHE} "$out/assets/notices/gba/"
cp build/gba-runtime/libc/LICENSE-{MIT,APACHE} "$out/assets/notices/libc/"
rustdocs="$(rustc --print sysroot)/share/doc/rust"
mkdir -p "$out/assets/notices/rust"
cp "$rustdocs/COPYRIGHT-library.html" "$out/assets/notices/rust/"
cp -a "$rustdocs/licenses" "$out/assets/notices/rust/"
sha256sum build/gba-runtime/program.bin | cut -d' ' -f1 > "$out/assets/program.sha256"

"$ndk/aarch64-linux-android33-clang" -shared -O2 -fPIC -Wl,--no-undefined,-z,noexecstack,-z,max-page-size=16384 \
    -Wl,-soname,libthor_gba.so android-runtime/gba_jni.c build/gba-runtime/android/libthor_gba.a \
    -ldl -llog -lm -o "$out/lib/arm64-v8a/libthor_gba.so"
javac --release 11 -cp "$ANDROID_JAR" -d "$out/classes" app/GbaActivity.java
d8 --min-api 33 --lib "$ANDROID_JAR" --output "$out" "$out"/classes/org/thorrecomp/gba/*.class
aapt2 link -I "$ANDROID_JAR" --manifest app/GbaManifest.xml -A "$out/assets" -o "$out/raw.apk"
(cd "$out" && zip -q -0 raw.apk classes.dex lib/arm64-v8a/libthor_gba.so)
zipalign -f -P 16 4 "$out/raw.apk" "$out/aligned.apk"
keytool -genkeypair -keystore "$out/temp.p12" -alias dev -keyalg RSA -keysize 2048 -storepass android -keypass android -dname "CN=ThorRecomp GBA Local Test" -validity 365
apksigner sign --ks "$out/temp.p12" --ks-pass pass:android --out "$out/dev.apk" "$out/aligned.apk"
apksigner verify --verbose "$out/dev.apk"
zipalign -c -P 16 4 "$out/dev.apk"
"$ndk/llvm-readelf" -h "$out/lib/arm64-v8a/libthor_gba.so" | grep -E 'Machine|Type'
"$ndk/llvm-readelf" -d "$out/lib/arm64-v8a/libthor_gba.so" | grep NEEDED
aapt dump badging "$out/dev.apk" | grep -E 'sdkVersion|targetSdkVersion|native-code|package:'
cp "$out/dev.apk" build/ThorRecomp-GBA-dev-arm64.apk
sha256sum build/ThorRecomp-GBA-dev-arm64.apk
