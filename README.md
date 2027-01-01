# ThorRecomp

A modular console recompilation research framework designed for the AYN Thor. The goal is to coordinate independently maintained, license-compliant recompilation backends, optimize them for Snapdragon/Adreno hardware, and eventually generate native Android ARM64 applications for supported, authorized software.

> v0.4.0-alpha.1 experimental tester preview: GBA AOT runtime and authorized-homebrew importer, desktop-assisted and on-device TinyCC compilation pilot. No broad gameplay support or physical device verification. See [alpha tester instructions](ALPHA-RELEASE.md).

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
| Game Boy Advance | [Research candidate](https://github.com/JRickey/gba-recomp) | Experimental AOT runtime |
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
See [on-device GBA compiler pilot](GBA-ONDEVICE.md), [importer and desktop-assisted recompilation](GBA-IMPORTER.md), [GBA runtime development](GBA-INTEGRATION.md) and [the original development smoke build](DEVELOPMENT.md). Use original homebrew and authorized test inputs; do not commit proprietary code, game assets, firmware, credentials, keys or generated game binaries.

ThorRecomp is independent of AYN and the upstream projects; no endorsement is implied.

