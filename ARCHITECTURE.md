# ThorRecomp architecture

Status: agreed project direction, implementation pending. Changes to the architecture require explicit maintainer agreement and an architecture decision record.

## Design
One manager with independently versioned console backends; do not merge all third-party code into a monolith. A backend owns guest executable formats, ISA semantics, hardware timing, guest memory, console services and GPU behavior. Shared host abstractions cover Android lifecycle, audio output, controller mapping, storage, display surfaces, telemetry and packaging. Reuse host-independent CPU components only when their instruction semantics, ABI and tests agree.

```mermaid
flowchart TD
  UI[Android Kotlin / Compose UI] --> M[Universal manager / Rust]
  M --> P[Local profile database / SQLite]
  M --> B[Versioned backend adapter]
  B --> G[Console-specific analyzer and code generator]
  G --> C[C/C++ or LLVM IR / Clang NDK]
  B --> R[Console-specific runtime]
  C --> A[ARM64 build artifact]
  R --> A
  H[Shared Android host services] --> A
  A --> S[APK packaging and signing]
```

## Module boundaries
- `core/`: job scheduling, cancellation, backend registry, input identification, build cache, structured errors and artifact manifests. Rust preferred; stable C ABI or subprocess JSON protocol for existing C/C++ tools.
- `backends/<id>/`: independent adapter, upstream provenance, pinned revision, tests and optional patch series; no proprietary generated code. Every adapter reports capabilities, required inputs, diagnostics and supported host/target.
- `android-runtime/`: Android 13/API 33, ARM64, JNI boundary, lifecycle, input, audio, safe storage, Vulkan/OpenGL presentation and separate display surfaces. Do not force console GPU semantics into a common renderer.
- `app/`: Kotlin/Jetpack Compose UI; local import, queue, logs, settings and progress; clearly show unsupported inputs.
- `optimizer/`: measured device profiles, CPU feature checks, shader cache policy, memory budgeting, thermal-aware settings; correctness before speed.
- `apk-builder/`: desktop-assisted NDK/Clang + CMake/Ninja initially; reproducible build inputs, manifest, APK signing by user-controlled key; never commit signing secrets.
- `profiles/`: versioned schemas for authorized input hashes, regions, runtime/backend requirements and compatibility test evidence. No copyrighted material.
- `tests/`: synthetic/homebrew fixtures, differential CPU/runtime tests, smoke tests, Android instrumentation and benchmark harness.
- `integration/thorhub/`: optional versioned handoff/interface, no mandatory dependency.

## Backend contract (proposed v1)
Probe input (bounded read, type/hash/size); report capabilities and target support; validate authorized input and profile; plan build; generate artifacts with diagnostics; compile for declared ABI; run correctness/smoke tests; package only validated artifacts. All operations must support cancellation, bounded resources, deterministic errors and explicit unsupported results. Cache keys include input hash, backend commit, profile version, compiler version, target ABI and options. Untrusted inputs are parsed defensively; do not execute untrusted uploaded native code.

## Execution modes
AOT first where practical. Interpreter/JIT fallback only where the backend supports it and tests verify correctness; report runtime coverage honestly. Switch 1 may use native ARM64 execution with console service and GPU translation; this is not the same as full static recompilation.

## Device targets
Android 13 / arm64-v8a baseline; Snapdragon 8 Gen 2 and separate Snapdragon 865 Lite settings. Capability detection rather than assumed features. Vulkan where appropriate, alternate renderer when justified. 8/12/16 GB profiles, low-latency input/audio, thermal-aware sustained performance, independent display surfaces with one input owner where appropriate. No root, firmware modifications or bypasses required for the intended baseline.

## Integration and security
Desktop-assisted builds first; on-device preparation later only after memory/security study. Do not download/execute arbitrary native modules. Sign APKs, hash inputs, keep build artifacts local, validate paths and sizes, and retain dependency notices. No copyrighted games, assets, firmware, keys, or generated proprietary code in Git. No Windows/PC gaming backend.

## Quality gate
No feature marked implemented until a build and test prove it. No performance claim without baseline and repeatable on-device measurements. Maintain architecture decision records for approved deviations.
