#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Set API 35 android.jar}"
: "${ANDROID_NDK_HOME:?Set NDK r27d}"
ndk="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
bash tests/diagnostics/run.sh
if [[ "${GBA_ONDEVICE:-no}" == yes ]]; then
    bash backends/gba/ondevice/build.sh
else
    bash backends/gba/runtime/build.sh
fi
out=$(mktemp -d "$PWD/build/gba-apk.XXXXXX")
trap 'rm -rf "$out"' EXIT
mkdir -p "$out"/{classes,lib/arm64-v8a,assets/notices/gba,assets/notices/libc}
cp build/gba-upstream/LICENSE-{MIT,APACHE} "$out/assets/notices/gba/"
if [[ -f LICENSE ]]; then cp LICENSE "$out/assets/notices/ThorRecomp-LICENSE"; fi
cp build/gba-runtime/libc/LICENSE-{MIT,APACHE} "$out/assets/notices/libc/"
rustdocs="$(rustc --print sysroot)/share/doc/rust"
mkdir -p "$out/assets/notices/rust"
cp "$rustdocs/COPYRIGHT-library.html" "$out/assets/notices/rust/"
cp -a "$rustdocs/licenses" "$out/assets/notices/rust/"
sha256sum build/gba-runtime/program.bin | cut -d' ' -f1 > "$out/assets/program.sha256"

native="build/gba-runtime/android/libthor_gba.a"
jni_flags=()
if [[ "${GBA_ONDEVICE:-no}" == yes ]]; then
    native="build/gba-runtime/android/ondevice-android"
    jni_flags=(-DTHOR_GBA_ONDEVICE)
    localdir=build/gba-runtime/ondevice
    cp "$localdir/android/libtcc.so" "$out/lib/arm64-v8a/"
    mkdir -p "$out/assets/compiler" "$out/assets/notices/tinycc" "$out/assets/notices/libloading" "$out/assets/notices/cfg-if"
    cp "$localdir/include/"*.h "$out/assets/compiler/"
    cp build/gba-runtime/palette.bin "$out/assets/compiler/"
    cp "$localdir/tinycc/COPYING" "$out/assets/notices/tinycc/"
    cp backends/gba/ondevice/TINYCC-CHANGES.md "$out/assets/notices/tinycc/"
    cp build/gba-tcc-deps/tinycc.tar.gz "$out/assets/notices/tinycc/"
    cp backends/gba/ondevice/{nonexec-stack.patch,rebuild-tinycc.sh,deps.sha256} "$out/assets/notices/tinycc/"
    cp "$localdir/libloading/LICENSE" "$out/assets/notices/libloading/"
    cp "$localdir/cfg-if/LICENSE-"* "$out/assets/notices/cfg-if/"
fi
"$ndk/aarch64-linux-android33-clang" "${jni_flags[@]}" -shared -O2 -g -fno-omit-frame-pointer -fPIC -Wl,--build-id=sha1,--no-undefined,-z,noexecstack,-z,max-page-size=16384 \
    -Wl,-soname,libthor_gba.so android-runtime/gba_jni.c "$native" \
    -ldl -llog -lm -o "$out/lib/arm64-v8a/libthor_gba.so"
# Retain exact unstripped objects by ELF build ID outside the APK.
revision=$(git rev-parse HEAD 2>/dev/null || printf unknown)
build_state=clean
if [[ "$revision" == unknown ]] || ! git diff --quiet HEAD || [[ -n "$(git ls-files --others --exclude-standard)" ]]; then build_state=dirty; fi
printf '%s-%s\n' "$revision" "$build_state" > "$out/assets/diagnostic-build.txt"
symbols="$PWD/build/diagnostics-symbols"
mkdir -p "$symbols"
for obj in "$out"/lib/arm64-v8a/*.so; do
    id=$("$ndk/llvm-readelf" -n "$obj" | awk '/Build ID:/ && !seen {print $NF; seen=1}')
    [[ "$id" =~ ^[0-9a-f]+$ ]] || { echo "Missing ELF build ID: $obj" >&2; exit 1; }
    mkdir -p "$symbols/$id"
    cp "$obj" "$symbols/$id/$(basename "$obj")"
    printf '%s-%s\n' "$revision" "$build_state" > "$symbols/$id/revision.txt"
    "$ndk/llvm-strip" --strip-debug "$obj"
done
javac --release 11 -cp "$ANDROID_JAR" -d "$out/classes" app/GbaActivity.java app/HomebrewRequest.java app/ImportActivity.java app/CompileService.java app/CrashDiagnostics.java app/DiagnosticTrace.java app/DiagnosticStore.java app/FrameTiming.java app/DiagnosticsApplication.java
d8 --min-api 33 --lib "$ANDROID_JAR" --output "$out" "$out"/classes/org/thorrecomp/gba/*.class
hash=$(cat "$out/assets/program.sha256")
package=org.thorrecomp.gba.manager
manifest=app/GbaManifest.xml
dest=build/ThorRecomp-GBA-importer-arm64.apk
rename=()
if [[ "${GBA_ONDEVICE:-no}" == yes ]]; then
    manifest=app/GbaLocalManifest.xml
    dest=build/ThorRecomp-GBA-local-compiler-arm64.apk
fi
if [[ -n "${GBA_HOMEBREW_FILE:-}" ]]; then
   package="org.thorrecomp.gba.p${hash:0:24}"
   manifest=app/GbaPreparedManifest.xml
   dest="build/ThorRecomp-GBA-${hash:0:24}.apk"
   rename=(--rename-manifest-package "$package")
fi
aapt2 link -I "$ANDROID_JAR" --manifest "$manifest" "${rename[@]}" -A "$out/assets" -o "$out/raw.apk"
(cd "$out" && zip -q -0 raw.apk classes.dex lib/arm64-v8a/*.so)
zipalign -f -P 16 4 "$out/raw.apk" "$out/aligned.apk"
keytool -genkeypair -keystore "$out/temp.p12" -alias dev -keyalg RSA -keysize 2048 -storepass android -keypass android -dname "CN=ThorRecomp GBA Local Test" -validity 365
apksigner sign --ks "$out/temp.p12" --ks-pass pass:android --out "$out/dev.apk" "$out/aligned.apk"
apksigner verify --verbose "$out/dev.apk"
zipalign -c -P 16 4 "$out/dev.apk"
"$ndk/llvm-readelf" -h "$out/lib/arm64-v8a/libthor_gba.so" | grep -E 'Machine|Type'
"$ndk/llvm-readelf" -d "$out/lib/arm64-v8a/libthor_gba.so" | grep NEEDED
aapt dump badging "$out/dev.apk" | grep -E 'sdkVersion|targetSdkVersion|native-code|package:'
cp "$out/dev.apk" "$dest"
sha256sum "$dest"
if [[ -n "${GBA_HOMEBREW_FILE:-}" ]]; then
    signer=$(apksigner verify --print-certs "$dest" | awk '/Signer #1 certificate SHA-256 digest:/{print $NF}')
    [[ "$signer" =~ ^[0-9a-f]{64}$ ]]
    python3 - "$dest" "$hash" "$package" "$signer" <<'PYR'
import hashlib,json,pathlib,sys
path=pathlib.Path(sys.argv[1])
receipt={"schema":1,"backend":"gba","revision":"de4edf59b872d887046d6a3b005e2df551b6d44c","target":"android-33-arm64-v8a","sha256":sys.argv[2],"package":sys.argv[3],"signer_sha256":sys.argv[4],"apk_sha256":hashlib.sha256(path.read_bytes()).hexdigest()}
path.with_suffix(".receipt.json").write_text(json.dumps(receipt,indent=2)+"\n")
PYR
fi
