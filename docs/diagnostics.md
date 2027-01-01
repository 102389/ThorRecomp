# ThorRecomp crash diagnostics v2 (experimental)

Scope: current Android 13+ GBA manager, compiler worker, runtime and prepared APK. No backend or architecture change, no new third-party library. Only original/authorized test programs. No automatic uploads.

## Capture

- Uncaught Java exceptions: exception classes, bounded cause chain and exact source frame names/lines, session identity and breadcrumbs; no exception payload in uncaught handler.
- Android historical exits: native crash, Java crash, ANR, low memory, initialization failure, signal and excessive resource use. The OS-supplied crash-thread backtrace is decoded using an allowlist of relative PCs, library basenames, symbols and ELF build IDs. The ANR parser extracts only standardized main-thread Java frames. Missing/truncated/unsupported traces are explicit. Raw memory, absolute PCs, raw logs, open files, and abort messages are excluded except for a strictly formatted ThorRecomp Rust source location.
- Compiler: job ID, input SHA-256, elapsed time, Java stack, native analysis/emission/link/load/check stages, bounded compiler message, generated C filename/line where provided, ELF/loader failures, differential mismatch frame and both guest PCs. A generated C line is not automatically the original guest instruction. The guest hash is private metadata; review before sharing.
- Runtime: boot/stop, save errors, audio failures, queue and dropped sample counts, frame timing, last completed guest PC/register snapshot, native/fallback dispatch counts and unhandled SWI counter. Every five seconds during gameplay the last rolling activity and resource sample history is persisted on a background thread. Native failure cannot safely run arbitrary diagnostic code inside the signal handler: Android captures the actual crash stack; the last guest snapshot may be stale or absent. A bounded rolling tail of 16 guest dispatch addresses (ARM/Thumb mode, native block vs interpreter step) is included in each snapshot. This is dispatch-level, not a complete instruction trace; it may be stale after a fatal signal. It does not include guest instruction bytes. No raw per-GPU counters are implemented.
- CPU usage is process CPU time divided by elapsed wall time (100% = one fully occupied core); PSS, Java/system memory and thermal status are sampled with Android APIs. Android window GPU execution duration and total frame duration (mean/max and callback drop count) are sampled using FrameMetrics. These timings are not whole-device GPU utilization; GPU utilization explicitly unavailable; use Perfetto/Android GPU Inspector on compatible devices during developer investigation. The sampler's device impact is not yet benchmarked.
- Reports contain source/build identity, per-process session ID, backend/compiler pinned commits, Android API/model/ABI, and a correlated previous checkpoint when the OS retains the process state summary. Build IDs select the matching native debug file even after upgrades.

## User workflow

1. Reopen the app after a crash, then select View crash diagnostics in the manager (or Crash diagnostics in a separately prepared APK).
2. Copy the preview or choose Export text file to save up to the latest 20 reports. Inspect the file before sending it. No report is sent automatically. Reports can contain homebrew hashes, guest register values and diagnostic error text; raw private paths are scrubbed best effort.
3. A developer resolves native addresses with the matching build symbols. Include the complete report, the APK revision and steps to reproduce.

Storage: app-private files, 500,000,000 byte cap, 64 KiB per report, secondary limit 8192 files, oldest-first rotation. Bounded writes are atomic and synchronized across processes; a crashed/contended writer can still lose an individual report. The UI never reads raw OS trace data. Android can discard historical records, especially after uninstall; storage failure, OOM, power loss and OS trace availability mean no diagnostic system can promise every failure is captured.

## Developer workflow

Existing audited NDK/Rust tooling remains the same. Build scripts emit stripped APK native objects and separately retain original DWARF-bearing objects in build/diagnostics-symbols/<ELF-build-id>/, alongside revision metadata. Store the symbol directory privately for every distributed APK; deleting it prevents exact line resolution. Never publish symbols for proprietary guest inputs. Do not reuse debug symbols from another build.

```sh
bash tests/diagnostics/run.sh
python3 tests/diagnostics/test_symbolizer.py
# With the previously approved exact dependencies staged:
GBA_ONDEVICE=yes bash apk-builder/build-gba.sh
python3 apk-builder/symbolize-diagnostics.py ThorRecomp-diagnostics.txt --llvm-bin "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
```

The symbolizer rejects mismatched ELF build IDs, displays inlined frames when available, and reports missing symbols. Locally generated TinyCC guest libraries may not have DWARF or a build ID; exact guest-source mapping is a remaining limitation. Preserve the whole generated build on the user's device if more analysis is needed, but do not send source or binaries automatically.

References (no third-party code copied): Android ActivityManager.setProcessStateSummary and ApplicationExitInfo.getTraceInputStream, AOSP tombstone schema at https://android.googlesource.com/platform/system/core/+/7dddcbbd2a0962d8ffc8f02339a9f3c299e6a5df/debuggerd/proto/tombstone.proto , Android NDK LLVM tooling, Perfetto.

## Validation

Host test checks a synthetic protobuf, malformed/oversized data, privacy fields, ANR stack extraction, compiler filename + line, duplicate reports, oldest-first rotation, UTF-8 truncation and count limits. Symbolizer test checks rejection of mismatched IDs using synthetic tools. Android JNI/Rust/NDK compilation, actual OS crash/tombstone collection, AYN Thor performance and long-session retention still require full build/device testing; no release or merge until those pass. Use original palette/thumb fixtures and a separate debug-only fault injection harness during device tests.

Local validation from this change: JRE compiler module with `-source 11 -target 11` (no installed JDK release-11 signature archive in this workspace); Java host tests passed, symbolizer mock test passed, shell syntax and manifest XML checks passed. Full APK build was not run in the local environment. The separate diagnostics Android workflow reuses the previously approved GBA audio hotfix recipe, dependencies and SDK versions; it builds only the original palette fixture, uploads a test APK and separate build-ID-matched symbol archive, and never publishes a release. The diagnostics host workflow uses the GitHub runner's installed JDK and does not stage new third-party native dependencies.

The dispatch ring and frame timing accumulator have deterministic tests. Hardware GPU metrics can return unavailable; no driver-private counters or root access are used. The ring is enabled in this experimental runtime; measure its overhead before merging.
