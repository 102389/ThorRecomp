# GBA importer and desktop-assisted recompilation — v0.3-dev

For the later experimental on-device compiler build, see [GBA-ONDEVICE.md](GBA-ONDEVICE.md). This document describes the desktop-assisted v0.3-dev workflow only.

## What is implemented

The separate manager package `org.thorrecomp.gba.manager` starts at a temporary native Android importer screen. One selected trusted homebrew is copied into app-private storage using Android's Storage Access Framework, with a 256 KiB upper bound and 4-byte alignment requirement. The user explicitly confirms authorization. SHA-256 identifies input; this basic validation does not prove GBA compatibility or safety. The previous runtime diagnostic remains available from the manager. No network, broad file-system permissions, automatic APK installation or external native-library loading.

The Prepare recompilation request button creates a user-selected ZIP (exactly request.json and program.bin), containing the approved input and pinned-revision/target/size/hash metadata. The desktop verifier checks strict schema, 4-byte alignment, length, checksum, bounded ZIP size and entries, duplicate JSON keys, absence of symlink/encrypted/extra entries; it never extracts archive paths. The separately authorized command invokes the existing pinned C11 AOT pipeline and native/reference test gate. Builds are local, not uploaded. On-device compilation is **not implemented**; the manager must not report a file as playable upon import/export.

The resulting prepared APK has a distinct program-derived package `org.thorrecomp.gba.p<first 24 hex characters of SHA-256>` and includes the program hash as an asset. The build signs it with a temporary development key and produces a JSON receipt with input hash, backend revision, target, package, APK hash and signer SHA-256. Install the matching APK through standard Android installation. Import its receipt in the manager. Launch is blocked unless a matching installed package, signing certificate and program hash can be retrieved. This is a consistency check against a locally trusted receipt, **not** independent code-safety certification or proof of provenance. The receipt also records the APK file hash for desktop verification; the manager does not recompute the entire installed APK digest. No public distribution. An independently installed prepared APK has its own private saves, permissions and process. Device verification (file picker, receipt visibility, launch, controller/audio/save) is pending.

Manager app uses a new package id to coexist with the earlier prototype. A refreshed manager or same-program rebuilt APK receives a new temporary key; Android will refuse an overwrite signed by a different key. Preserve backups and use a maintainer-controlled persistent signing key before release. Do not bypass Android signature checks.

This is a temporary native Activity development UI, not a replacement for the agreed Kotlin/Compose manager design. Scope remains original or expressly authorized trusted GBA homebrew, no game downloads, BIOS, firmware, copyrighted generated artifacts, PC gaming or automatic execution of untrusted native code.

## Developer workflow

Review and stage the pinned sources and libc archive as in [GBA-INTEGRATION.md](GBA-INTEGRATION.md). Same Linux/Rust/NDK/JDK/Android SDK requirements. With environment configured:
```bash
bash apk-builder/build-gba.sh
```
Default manager output: `build/ThorRecomp-GBA-importer-arm64.apk`.

1. Install the manager, check the authorization box and import your original trusted .gba/.bin.
2. Select Prepare recompilation request and save the ZIP in a location you choose.
3. Transfer that request to your computer. Do not upload private input to GitHub or an untrusted service.
4. From the ThorRecomp repository root:
```bash
python3 apk-builder/prepare-request.py /path/to/request.zip --verify-only
python3 apk-builder/prepare-request.py /path/to/request.zip --authorized-homebrew --output thorrecomp-output
```
5. If the bounded host test gate passes, copy the generated APK and .receipt.json to the Thor. Install the APK using Android, then import its receipt in the manager. Select Verify and launch installed homebrew. A nonmatching or absent installed package/signature/hash is blocked. If builder fails, read its diagnostics; no output is considered playable.
6. The actual prepared runner handles guest framebuffer, A/controller input, audio output and backup storage; the original palette demo should change blue to green while A is held.

## Verified tests in this environment

- Java portable request test: trusted fixture byte-for-byte roundtrip, SHA-256 known vector, incomplete/oversize rejection, generated ZIP structure.
- Python verifier: valid ZIP plus tampered payload, altered authorization/revision/size, oversized payload and path traversal extra entry rejected. Duplicate keys rejected in parser.
- Java-exported request ZIP from original ARM/Thumb fixture passed Python verifier and full desktop AOT builder; two runtime tests passed, three framebuffers equal reference, four native dispatcher entries and no dispatcher fallback. Prepared APK signature v3 verified, min API33 and arm64-v8a metadata checked; receipt SHA and certificate verified against build.
- Second Java-exported request ZIP from the original palette demo (92 bytes) passed the same full builder and two runtime tests. Three framebuffers matched reference, three native dispatcher entries and no dispatcher fallback. This is the interactive sample paired with the optional private test pack.
- Manager APK built using same approved dependency subset, original palette runtime host tests 3/3, signature v3 and 16K zip alignment checked.
- Actual Android installation and SAF/receipt/launch UI have not been run on a device. No gameplay, full compatibility, speed or performance claim. No on-device compiler.

Current limits: one imported selection (not a full multi-game library), 256 KiB aligned trusted homebrew, desktop-assisted compilation, local APK per input, no generic native plugin loading. Remaining work: physical Thor validation, security/memory/cancellation review before on-device toolchain, production Compose UI, multi-title storage and persistent development signing. Keep catalog implementation/device verification false until gates are met.
