# Roadmap

All milestones below are planned. Repository creation and documentation do not constitute an alpha.

| Phase | Deliverable | Acceptance gate |
| --- | --- | --- |
| 0 | Planning, provenance, architecture | Documents reviewed; upstream license audit and permitted integration strategy recorded |
| 1 | Manager contract, build harness and synthetic backend | Deterministic probe, build, cancellation and failure tests |
| 2 | N64, GBA, PS1 feasibility and adapters | First authorized homebrew/test title successfully builds and runs on host; one Android proof |
| 3 | Android runtime and APK builder | Signed ARM64 APK installs on Android 13; input, audio, lifecycle and save tests |
| 4 | NES and SNES | Independently validated adapters and test profiles |
| 5 | DS, 3DS, PSP | ARM64 builds; dual-screen and touch validation on Thor |
| 6 | BananaNative Switch 1 candidate | License review, upstream baseline, compatible Android 13 build, correctness and memory/GPU benchmarking |
| 7 | GameCube, Wii, Dreamcast, original Xbox, Xbox 360 | Per-backend feasibility gates; no promised broad support |
| 8 | Optimizations and compatibility | Repeatable before/after metrics, regression checks, independently pinned releases |
| 9 | ThorHub integration | Optional launch/handoff API; no changes to ThorHub architecture without approval |

## First alpha gate
At least one real authorized test program builds into an installable APK and runs on Android 13 on real hardware. Report tested devices, limitations and exact backend revisions. Do not ship unsupported placeholders as functioning backends.

## Current status
- [x] Repository initialized and project direction documented.
- [ ] Audit upstream licenses and pin revisions.
- [ ] Implement manager and backend contract.
- [ ] Implement Android application and build pipeline.
- [ ] Validate first backend.
- [ ] Verify Thor-specific optimizations.
- [ ] Release alpha.

PC gaming and Switch 2 support are excluded.
