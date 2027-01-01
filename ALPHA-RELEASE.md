# ThorRecomp v0.4.0-alpha.1 — tester preview

Experimental Android ARM64 GBA compilation pilot. The owner approved a public tester preview before physical Thor verification; this is an exception to the normal first-alpha acceptance gate, not a claim that the gate passed. No other console backend is available; PC gaming is excluded.

- GBA analyzer, C emitter and runtime reused from pinned JRickey/gba-recomp.
- Bundled, dynamically loaded TinyCC and original palette homebrew sample.
- Private on-device jobs, native/reference checks before launch and desktop-assisted fallback.
- Tested on Linux host and through Android cross-build. No physical Thor execution, Android dynamic-loader validation, performance or compatibility results yet.
- Only use original or expressly authorized trusted homebrew (local pilot ≤64 KiB; desktop request ≤256 KiB). No BIOS, commercial games, proprietary assets or arbitrary native library uploads. No network permission.
- Separate compiler process shares app UID, not a security sandbox. Native parser risk and hard memory bounds are still under review. Treat this as a development tool, not a general purpose loader.
- Install using Android's normal installer on Android 13+ arm64-v8a. The preview uses a temporary test certificate; future builds may require uninstalling the preview, which deletes app data. Back up relevant data first. No signature bypass.
- Check authorization, select the built-in test homebrew, recompile on device, and launch only if verification passes. A toggles colors. If compilation or loader fails, report the exact error without uploading copyrighted or private input.
- Tester report: device variant, OS/firmware version, app version, original fixture name, exact status/error, time to compile and whether video/audio/controller/save worked. Please do not publish personal identifiers, private ROMs or logs containing them.

## Sources and modification rights
Original ThorRecomp code is MIT. GBA-recomp MIT OR Apache-2.0; TinyCC LGPL-2.1 (file notices retained), libloading ISC, cfg-if/libc MIT OR Apache-2.0 and Rust library notices preserved. The full matching source bundle contains the reviewed source inputs, dependency archives, patch, notices and build scripts. To rebuild, extract it, install the documented toolchain, and run `GBA_ONDEVICE=yes bash apk-builder/build-gba.sh`. The build verifies dependency hashes and runs tests. Use your own signing key to install a modified version of the app; users may modify the app and reverse engineer it for debugging those modifications. TinyCC can be rebuilt separately with its supplied source and rebuild script, or rebuilt by the full build. No separate legal restrictions on reverse engineering for this purpose.
