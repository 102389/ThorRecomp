# TinyCC changes and license notice

This distribution uses TinyCC from commit a338258d309c888bde96b2d1f206299231a54ddf, dynamically loaded as libtcc.so. TinyCC and the modifications in nonexec-stack.patch remain under the LGPL version 2.1 (or later where the existing file notice permits). See the unmodified upstream COPYING and source-file copyright notices. All original copyright notices are retained.

2026-12-31: ThorRecomp modifies tccelf.c to explicitly declare a non-executable GNU stack for the generated ELF. This narrow change is used only for the pilot's generated C, which uses no stack trampolines. The build uses Android ARM64, 16 KiB segment alignment, disabled default predefs and freestanding code generation.

The matching original source archive, patch, standalone rebuild script and full application's corresponding source and build instructions are supplied with the alpha release. The recipient may modify and rebuild the application and library, and reverse engineer the application for debugging such modifications. Use a signing key you control to install a modified application with Android's normal installation and signing model; no signing secret is needed to modify and rebuild it. No obligation to use the developer's test certificate.
