# ThorRecomp

A modular console recompilation research framework designed for the AYN Thor. The goal is to coordinate independently maintained, license-compliant recompilation backends, optimize them for Snapdragon/Adreno hardware, and eventually generate native Android ARM64 applications for supported, authorized software.

> **Public experimental tester preview:** [ThorRecomp v0.4.0-alpha.1](https://github.com/102389/ThorRecomp/releases/tag/v0.4.0-alpha.1) includes the GBA homebrew importer and on-device TinyCC compilation pilot. Host build/tests and Android ARM64 APK verified; physical Thor execution and general game compatibility remain unverified. Development changes are staged on the release branch, not merged into main.

## Scope
- Android 13 (API 33), arm64-v8a.
- AYN Thor Base/Pro/Max (Snapdragon 8 Gen 2); separate Lite profile (Snapdragon 865).
- 8, 12 and 16 GB memory profiles, real controller support, and two displays.
- Static AOT compilation where supported, with explicit fallback or native execution where appropriate.
- Optional ThorHub integration without changing that project's architecture.
- Console software only. No PC games, Wine, Box64, FEX, or Windows gaming compatibility.

## Planned backends
| Console | Candidate upstream | Status |
| --- | --- | --- |
| NES | [Research candidate](https://github.com/RetroPortingToolKit/nesrecomp) | Planned / untested |
| SNES | [Research candidate](https://github.com/RetroPortingToolKit/snesrecomp) | Planned / untested |
| Game Boy Advance | [Research candidate](https://github.com/JRickey/gba-recomp) | Experimental tester preview / device unverified |
| Nintendo 64 | [Research candidate](https://github.com/N64Recomp/N64Recomp) | Planned / untested |
| Nintendo DS | [Research candidate](https://github.com/RetroPortingToolKit/ndsrecomp) | Planned / untested |
| Nintendo 3DS | [Research candidate](https://github.com/fearkov/3dsrecomp) | Planned / untested |
| GameCube | [Research candidate](https://github.com/ethannicholas/gcn-recomp) | Planned / untested |
| Wii | [Research candidate](https://github.com/ExpansionPak/DolRecomp) | Planned / untested |
| Nintendo Switch 1 | [Research candidate](https://git.eden-emu.dev/simplysanatori/BananaNative) | Planned / untested |
| PlayStation 1 | [Research candidate](https://github.com/RetroPortingToolKit/psxrecomp) | Planned / untested |
| PSP | [Research candidate](https://github.com/FermataRest/PSPRecomp) | Planned / untested |
| Dreamcast | [Research candidate](https://github.com/Duw0ng/DreamcastRecompiled) | Planned / untested |
| Original Xbox | [Research candidate](https://github.com/TGP482/XboxXBERecomp) | Planned / untested |
| Xbox 360 | [Research candidate](https://github.com/hedge-dev/XenonRecomp) | Planned / untested |

Backend availability depends on upstream terms, runtime completeness, authorized input and testing. A universal workflow is not a promise of universal game compatibility.

## Project documents
- [Architecture](ARCHITECTURE.md)
- [Roadmap](ROADMAP.md)
- [Agent instructions](AGENTS.md)
- [Claude instructions](CLAUDE.md)
- [Licensing and provenance](LICENSES.md)
- [Benchmark standards](BENCHMARKS.md)
- [Backend catalog](backends/catalog.json)

## Building
For the experimental tester APK, corresponding source, checksums, limitations and test instructions, see [the public pre-release](https://github.com/102389/ThorRecomp/releases/tag/v0.4.0-alpha.1). The normal development milestone gates remain in the roadmap. Use original homebrew and authorized test inputs; do not commit proprietary code, game assets, firmware, credentials, keys or generated game binaries.

ThorRecomp is independent of AYN and the upstream projects; no endorsement is implied.
