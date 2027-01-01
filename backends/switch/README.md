# Nintendo Switch 1 backend

Status: planned / not implemented; no upstream source included; Android support not verified.

- Guest CPU: AArch64
- Candidate upstream: https://git.eden-emu.dev/simplysanatori/BananaNative
- Preliminary license: Audit BananaNative and nxnative license files before integration
- Research priorities: Switch 1 native CPU execution, system services and Vulkan; Android 13, 8 GB memory and Adreno testing. Switch 2 is out of initial scope.

Before integration: complete the license audit, pin a revision, implement the shared backend contract, use authorized test inputs, verify correctness, and benchmark on Thor. Do not mark support until verified.
