# Benchmark standards

No current benchmark results. All improvement claims must be backed by repeatable measurements on physical devices.

## Test profiles
AYN Thor Lite (Snapdragon 865, 8 GB); Base (Snapdragon 8 Gen 2, 8 GB), Pro (12 GB), Max (16 GB). Record observed OS build, firmware, GPU driver, backend commit, build mode, settings, input hash, resolution and refresh rate. Keep fan/power mode, ambient conditions, battery state and workload consistent.

## Method
- Baseline upstream unmodified revision versus optimized revision, identical workload and settings.
- Use original homebrew or authorized test software, deterministic event/input replay when available.
- Separate cold preparation, warm preparation and gameplay runs. Measure at least 3 runs; report median and spread, initial/warm sustained frame times. Do not equate a boot or menu with full compatibility.
- Capture correctness first: reference state comparisons, visual/audio checks, saves, suspend/resume, controller and dual-display behavior where applicable.
- Record average FPS, 1% low FPS (define calculation), p95/p99 frame time; CPU/GPU utilization when observable, peak RSS/PSS, preparation time, cache size, dropped frames, thermal trend and power/battery measurements if reliable.
- Avoid fabricated readings; flag unavailable metrics and distinguish desktop-only tests from Thor tests.
- Prefer Perfetto, simpleperf, Android GPU Inspector, adb and reproducible native test harnesses when supported. Report tool/version and sampling overhead.

## Result template
| Device / OS | Backend / commit | Workload / duration | Settings | Runs | Median FPS / p99 ms | Peak PSS | Preparation | Thermal / power | Correctness | Notes |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Not tested | | | | | | | | | | |

Merge optimization only when correctness passes and measurements establish a meaningful benefit or a documented tradeoff.
