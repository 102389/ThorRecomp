# ARM64 instruction smoke test

This experiment exercises a v1 Rust registry and a separate GBA adapter. A host-only decoder feeds a ThorRecomp emitter for two unconditional ARM immediate instructions on r0. The Android library contains the compiled result, which an optimizer can constant-fold. A temporary Java Activity calls JNI to check it. Neither the upstream recomp-core emitter nor a console runtime, game importer, Compose UI, storage, scheduler or cache is integrated. No gameplay or speed claims.

## Source approval and provenance

Only JRickey/gba-recomp armv4t 0.2.0 (no crate dependencies), copyright 2026 JRickey, MIT OR Apache-2.0. Both license texts are kept in the local source tree and packaged in assets/notices. No upstream edits or contributions. See AUDIT.md for the broader dependency and distribution gates. No database, BIOS, third-party runtime or commercial input is needed. No blanket license assigned. Private development only pending maintainer review and release clearance.

Run from the repository root on Linux with Rust 1.88.0 and GNU coreutils. After approving the pinned source, explicitly stage the eight files below. Alternatively mirror them under build/upstream offline. The build scripts do not fetch dependencies.

```bash
set -eu
rev=de4edf59b872d887046d6a3b005e2df551b6d44c
while read -r hash path; do
  mkdir -p "build/upstream/$(dirname "$path")"
  curl -fsSL "https://raw.githubusercontent.com/JRickey/gba-recomp/$rev/${path#./}" -o "build/upstream/$path"
done < backends/gba/sources.sha256
bash build-host.sh
```

Expect eight verified hashes, two adapter tests and one compiled reference test passing. Only the original built-in sample is compiled. Authorization is a caller assertion, never inferred from arbitrary input. Cancellation is cooperative between stages and instructions. The shell compiler processes are separate and can be interrupted. Generated files stay in build/.

## Local APK

Use JDK 21, zip, Android SDK build-tools 35.0.0 on PATH and platform 35. The freestanding Rust object uses bundled rust-lld without Android system dependencies. Full native runtime work will require the NDK.

```bash
rustup target add aarch64-linux-android
export PATH="$ANDROID_HOME/build-tools/35.0.0:$PATH"
export ANDROID_JAR="$ANDROID_HOME/platforms/android-35/android.jar"
bash apk-builder/build.sh
aapt dump badging build/ThorRecomp-dev-arm64.apk
```

Expected v3 signature, arm64-v8a only, minimum API 33, target 35. Each invocation uses a fresh temporary development key. Updating a previous local build requires removing it first. Never use this key for distribution.

On a test device install the local APK and launch ThorRecomp Dev. Check for PASS and r0 = 42, then rotate and resume. Record device model, OS, APK hash and actual result. No device test has been recorded. Leave android_verified and implemented false until the respective project gates pass.
