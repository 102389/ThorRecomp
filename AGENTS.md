# Development agent instructions

Applies to all contributors, including ChatGPT and Claude. Read ARCHITECTURE.md, ROADMAP.md, LICENSES.md and BENCHMARKS.md before changes.

- Keep console-only scope, Android 13 arm64-v8a and AYN Thor hardware targets. Maintain modular backends and their separate guest runtimes. Never silently alter architecture or add a backend beyond the agreed scope.
- Use a dedicated branch or Git worktree per task (e.g. `feat/core-registry`, `opt/switch-memory`). Avoid simultaneous edits to the same files. Keep changes small and reviewable; do not force-push main or overwrite other agents' work.
- Check upstream license and contribution policy, pin exact commits, preserve notices, segregate code as required. Do not use AI-generated contributions in upstream projects that disallow them. Do not integrate unauthorized game assets or generated proprietary code.
- Baseline first. Profile actual bottlenecks; add deterministic tests, compare correctness against a reference when permitted, then benchmark. No aggressive fast-math or timing changes without validation.
- Use synthetic/homebrew/authorized software inputs only. Never commit ROMs, firmware, private keys, signing keystores, credentials, saves or extracted/recompiled proprietary code.
- Keep failures explicit. Mark unavailable backends planned/experimental; no fake success, hard-coded benchmarks or claimed support without evidence.
- Each PR includes scope, exact build/test commands and outputs, risks, license changes and before/after results for performance work. Cross-review by another agent or maintainer; merge only after review and validation.
- No automatic third-party downloads or execution without approval and provenance review. Do not upload private assets or device logs without authorization.
- A proposed roadmap milestone is not authorization to make unrelated changes. If architecture changes are required, propose an ADR and wait for maintainer agreement.
