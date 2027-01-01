#!/usr/bin/env python3
"""Resolve native tombstone PCs against the exact matching unstripped ELF.
No shell, network or fallback to mismatched symbols."""
import argparse
import pathlib
import re
import subprocess
import sys

FRAME = re.compile(r"^#\d+ pc ([0-9a-f]+) ([A-Za-z0-9_.+-]+).*\(BuildId: ([a-f0-9]{8,128})\)$")
BUILD_ID = re.compile(r"Build ID:\s*([a-fA-F0-9]+)")

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("report", type=pathlib.Path)
    parser.add_argument("--symbols", type=pathlib.Path, default=pathlib.Path("build/diagnostics-symbols"))
    parser.add_argument("--llvm-bin", type=pathlib.Path, required=True)
    args = parser.parse_args()
    if args.report.stat().st_size > 2_000_000:
        parser.error("report too large")
    resolved = 0
    for line in args.report.read_text(errors="replace").splitlines():
        m = FRAME.fullmatch(line)
        if not m:
            continue
        pc, module, build_id = m.groups()
        if module in (".", ".."):
            continue
        obj = args.symbols / build_id / module
        print(line)
        if not obj.is_file():
            print("  matching symbols unavailable")
            continue
        notes = subprocess.run([str(args.llvm_bin / "llvm-readelf"), "-n", str(obj)],
                               capture_output=True, text=True, check=True, timeout=10).stdout
        ids = BUILD_ID.findall(notes)
        if build_id not in [i.lower() for i in ids]:
            print("  ELF build ID mismatch; refusing symbolization")
            continue
        output = subprocess.run([str(args.llvm_bin / "llvm-symbolizer"), "--demangle", "--inlines",
                                 "--obj=" + str(obj), "0x" + pc],
                                capture_output=True, text=True, check=True, timeout=10).stdout
        print(output.strip())
        resolved += 1
    return 0 if resolved else 1

if __name__ == "__main__":
    sys.exit(main())
