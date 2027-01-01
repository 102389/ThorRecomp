# License and provenance policy

Original ThorRecomp code and documentation are licensed under the [MIT License](LICENSE), as approved by the maintainer on December 31, 2026. Third-party code and modifications remain under their respective licenses; public access alone is not permission to redistribute. The alpha uses only the pinned, audited GBA components described in the experimental build documentation, not the other planned console candidates.

| Candidate | Preliminary license note (verify pinned source and dependencies) |
| --- | --- |
| [NES](https://github.com/RetroPortingToolKit/nesrecomp) | Noncommercial; verify exact revision |
| [SNES](https://github.com/RetroPortingToolKit/snesrecomp) | Noncommercial; verify exact revision |
| [Game Boy Advance](https://github.com/JRickey/gba-recomp) | MIT or Apache-2.0; audit dependencies |
| [Nintendo 64](https://github.com/N64Recomp/N64Recomp) | MIT translator; runtime separately licensed |
| [Nintendo DS](https://github.com/RetroPortingToolKit/ndsrecomp) | Mixed noncommercial, MIT and GPL components |
| [Nintendo 3DS](https://github.com/fearkov/3dsrecomp) | MIT indicated; pin and audit |
| [GameCube](https://github.com/ethannicholas/gcn-recomp) | MIT indicated; audit dependencies |
| [Wii](https://github.com/ExpansionPak/DolRecomp) | GPL-3.0 indicated |
| [Nintendo Switch 1](https://git.eden-emu.dev/simplysanatori/BananaNative) | Audit BananaNative and nxnative license files before integration |
| [PlayStation 1](https://github.com/RetroPortingToolKit/psxrecomp) | PolyForm Noncommercial; verify revision and permissions |
| [PSP](https://github.com/FermataRest/PSPRecomp) | MIT framework; audit profiles |
| [Dreamcast](https://github.com/Duw0ng/DreamcastRecompiled) | MIT original code; audit dependencies |
| [Original Xbox](https://github.com/TGP482/XboxXBERecomp) | License audit pending |
| [Xbox 360](https://github.com/hedge-dev/XenonRecomp) | MIT translator; audit ReXGlue and shader components |
| [N64ModernRuntime](https://github.com/N64Recomp/N64ModernRuntime) | GPL-3.0 indicated |
| [Zakuro](https://github.com/fearkov/zakuro) | MIT indicated |
| [ReXGlue](https://github.com/rexglue/rexglue-sdk) | Review exact terms and research scope; no assumption of production compatibility |
| [XenosRecomp](https://github.com/hedge-dev/XenosRecomp) | Verify exact license and dependencies |

## Audit gate (per backend)
Record URL, commit SHA, license text and SPDX identifier(s), copyright notices, dependency licenses, distribution obligations, upstream contribution policies, integration boundary and maintainer approval. No integration until approved. Permissive licenses still require notices; GPL components may require corresponding source and compatible licensing when distributed; noncommercial components have restrictions. Separate processes or repositories are not automatically sufficient to resolve incompatibility. Do not relicense third-party code. Maintain a dependency/provenance manifest for each release. Do not promise monetization or accept donations for restricted components without reviewing the applicable permissions.

No unauthorized game ROMs, assets, BIOS, firmware, proprietary translated code, keys or bundled game binaries. Use authorized test inputs and private local build output; ownership of a copy does not automatically grant distribution rights.
