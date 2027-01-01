# Claude Code project instructions

Read and follow AGENTS.md as the shared source of truth, then ARCHITECTURE.md, ROADMAP.md, LICENSES.md and BENCHMARKS.md.

## Workflow
1. Confirm the assigned issue/scope and inspect the current branch.
2. Use a separate branch/worktree with a focused task; do not rewrite shared modules unilaterally.
3. Verify upstream license and pin before integration.
4. Establish baseline, implement, test and document reproducible results.
5. Open a reviewable PR with changed files, limitations, exact commands, test results and benchmark evidence. Leave merging to an agreed reviewer/maintainer.

## Suggested division of work (not assigned or active yet)
- ChatGPT: architecture, manager, Android UI, integrated review.
- Claude: backend adapter research, runtime integration, GPU/CPU/memory optimization, independent code review and tests.
- Both: correctness testing and performance verification. Hardware evidence is authoritative.

Do not claim a backend is operational unless validated. No PC gaming support. Prioritize Android 13, ARM64 and stable sustained performance on Thor; optimize Switch 1 BananaNative only after provenance and baseline. Do not communicate with external agents, configure credentials or introduce a paid service without the maintainer's approval.
