# GBA AOT runtime pilot — 2026-12-31

Historical development-only pilot. The later public tester preview license and scope are documented in [ALPHA-RELEASE.md](ALPHA-RELEASE.md).

## What is wired

ThorRecomp registry → pinned JRickey ARM/Thumb analyzer → upstream C11 emitter → host GCC and Android NDK Clang → native dispatch table linked with the upstream Rust GBA Machine (CPU, bus, PPU, APU, timers, DMA, backup and BIOS HLE) → JNI → temporary Android display/input/audio host. Interpreter fallback uses Machine::step when no AOT block or interrupt delivery is required. Native dispatch counters are block entries, **not** native instruction percentages (the emitter itself can call its slow instruction shell). One title per local APK. This is actual end-to-end AOT, not a constant-return instruction smoke test.

The default input is an original 92-byte ARM7TDMI palette diagnostic, authored for ThorRecomp, with a bare entry point, no Nintendo logo/BIOS or commercial data. It paints the screen and changes color with A. An independent original ARM-to-Thumb entry and pixel test exercises the user-supplied local homebrew preparation path.

## Provenance and scope

- JRickey/gba-recomp at de4edf59b872d887046d6a3b005e2df551b6d44c, MIT OR Apache-2.0. Exact source blobs were matched to GitHub tree SHA-1 before recording file SHA-256 in backends/gba/runtime-sources.sha256. The linked subset is `armv4t` decoder, entire `gba-core` library, and unchanged `recomp-core/src/{analyze,emit}.rs` (host-only). The ordinary upstream launcher, labels database, compiler detector, TinyCC, desktop UI, vendored assets, ROM database, optional crates and samples are excluded. A small standard FNV-1a helper supplies the emitter's sibling dependency. No upstream code is vendored in Git, no modifications are sent upstream. This request authorizes this development integration, not public redistribution of the resulting APK.
- Rust libc 0.2.186 MIT OR Apache-2.0 is the only external Rust source crate linked other than the GBA project; checksum is from the pinned upstream Cargo.lock. Compiled directly for Linux and Android; unused Windows-only dependencies and desktop frontend crates excluded. Rust 1.88.0 standard library, Android NDK r27d Clang/bionic ABI, JDK 21 and Android SDK platform/build tools 35. APK includes GBA and libc MIT/Apache notices and Rust distribution library copyright/licenses. Release review remains required; original ThorRecomp source has no chosen blanket license.
- Build outputs are locally generated only and not committed. No user-provided commercial game, firmware, BIOS, keys, generated protected code or other third-party game materials. No PC gaming support.
- Java Activity is a temporary runtime validation harness, not a change to the agreed Kotlin/Compose product architecture. No dual-screen integration, production app frontend or optimizer claim.

## Reproduce locally

Linux, Rust 1.88.0 with aarch64-linux-android target, GCC, GNU binutils/coreutils, NDK r27d, JDK21, platform 35, build tools 35, and zip. Review and explicitly stage the approved exact sources, then run the offline builder.

```bash
rev=de4edf59b872d887046d6a3b005e2df551b6d44c
while read -r hash path; do
  mkdir -p "build/gba-upstream/$(dirname "$path")"
  curl -fsSL "https://raw.githubusercontent.com/JRickey/gba-recomp/$rev/$path" -o "build/gba-upstream/$path"
done < backends/gba/runtime-sources.sha256
mkdir -p build/gba-runtime
curl -fsSL https://static.crates.io/crates/libc/libc-0.2.186.crate -o build/gba-runtime/libc.crate
rustup target add aarch64-linux-android
export ANDROID_NDK_HOME=/path/to/android-ndk-r27d
export ANDROID_JAR=/path/to/android-sdk/platforms/android-35/android.jar
export PATH=/path/to/android-sdk/build-tools/35.0.0:$PATH
bash apk-builder/build-gba.sh
```

The build checks all staged source hashes before compiling, bounds generated code to 8 MiB and generator memory to 1 GiB / host test timeout 30 s. Staged libc archive is verified and extracted before compilation; no runtime downloading. The APK is a private ephemeral-key local development artifact. Do not publish. For a repeated default build with another ephemeral key, uninstall the previous matching package first; uninstall erases private backups, so use development devices and original fixtures only.

To build a different original or explicitly authorized **trusted homebrew** binary (ARM entry, 4-byte aligned size, max 256 KiB, no copyrighted logo or BIOS bundled), locally specify your file and SHA-256 with explicit authorization. This pilot rejects larger or unaligned inputs and packages only if its host native/reference first-three-frame pixel comparison and API smoke test pass. This is not a comprehensive correctness or security proof. It is not a generic untrusted-ROM runner; the upstream analyzer may not discover every branch, and RTC/interrupt-heavy software may diverge. Never load third-party native libraries or distribute input-derived proprietary code.

```bash
GBA_HOMEBREW_FILE=/path/to/your-original-homebrew.bin \
GBA_HOMEBREW_SHA256=<verified-sha256> GBA_HOMEBREW_AUTHORIZED=yes \
bash apk-builder/build-gba.sh
```

The source-only secondary fixture `tests/gba/thumb.s` can be assembled with the same commands used for `tests/gba/palette.s` in the build script (change input/output basename to thumb), then tested through the local input path. All privileged/real BIOS paths remain excluded. The exact approved input hash is bundled as asset and used to scope private backup storage. The worker restores backup on resume and writes Atomically on pause, if cartridge backup detected; does not persist a full savestate. Audio output uses stereo 65536 Hz AudioTrack with nonblocking writes, opt-in; the default fixture is silent. No device audio, gamepad, backup filesystem or lifecycle claim yet.

## Verified in this environment

| Test | Result |
|---|---|
| Existing registry / emitter smoke tests | 3/3 host passed |
| Default palette runtime | 3/3 host passed (native/reference pixel equality, backup round trip, API lifecycle) |
| Original ARM-to-Thumb local input | 2/2 host passed; 3 complete framebuffers matched reference, 4 native dispatcher entries, 0 dispatcher fallback steps; generated table included Thumb symbols |
| Default palette input | 92 bytes, 1 upstream-emitted C11 unit, 15 complete frames across release/press/release; all 38,400 pixels match at each checked phase; 15 native dispatcher entries, 0 dispatcher fallback steps |
| ARM64 NDK build | Completed: AArch64 ELF shared library, API 33 target, Android SDK target 35 |
| APK | Signature v3 verified, 16 KiB zip alignment verified, native-code arm64-v8a minSdk 33 |
| Physical Thor | Not tested; no gameplay compatibility, speed, latency, thermal or battery data |

No public release or changes to main. Before marking GBA implemented: install on API33 real device, validate screen/input/audio and private backup lifecycle, differential test additional original homebrew, assess untrusted input/parser and native-code boundaries, implement production Kotlin/Compose integration, broaden compatibility with approved software, select project license and review release BOM. AOT pipeline works for these tested programs only; full GBA compatibility and in-app compiler remain open.
