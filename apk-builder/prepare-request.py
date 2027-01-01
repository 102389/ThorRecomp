#!/usr/bin/env python3
"""Desktop-side trusted homebrew request verifier + existing Android AOT builder."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import zipfile

MAX = 262144
REV = "de4edf59b872d887046d6a3b005e2df551b6d44c"
TARGET = "android-33-arm64-v8a"
ROOT = Path(__file__).resolve().parents[1]


def read_member(archive, info, cap):
    if info.file_size > cap or info.is_dir() or info.flag_bits & 1:
        raise ValueError("Oversized, directory or encrypted entry")
    with archive.open(info) as stream:
        data = stream.read(cap + 1)
    if len(data) > cap or len(data) != info.file_size:
        raise ValueError("Invalid entry length")
    return data


def unique_json(pairs):
    obj = {}
    for key, value in pairs:
        if key in obj:
            raise ValueError("Duplicate manifest key")
        obj[key] = value
    return obj


def verify_request(path):
    if not path.is_file() or path.stat().st_size > MAX + 65536:
        raise ValueError("Request is not a regular bounded ZIP")
    with zipfile.ZipFile(path) as z:
        infos = z.infolist()
        if len(infos) != 2 or {i.filename for i in infos} != {"request.json", "program.bin"}:
            raise ValueError("Expected exactly request.json and program.bin")
        if any((i.external_attr >> 16) & 0o170000 == 0o120000 for i in infos):
            raise ValueError("Symlink entry not permitted")
        req = json.loads(read_member(z, z.getinfo("request.json"), 4096).decode("utf-8"), object_pairs_hook=unique_json)
        program = read_member(z, z.getinfo("program.bin"), MAX)
    sha = hashlib.sha256(program).hexdigest()
    expected = {"schema": 1, "backend": "gba", "revision": REV, "target": TARGET,
                "sha256": sha, "size": len(program), "authorized_homebrew": True}
    if (type(req) is not dict or type(req.get("schema")) is not int or type(req.get("size")) is not int
            or req.get("authorized_homebrew") is not True or req != expected
            or not 4 <= len(program) <= MAX or len(program) % 4):
        raise ValueError("Invalid request schema, revision, authorization, checksum or size")
    return program, sha


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("request", type=Path)
    parser.add_argument("--output", type=Path, default=Path("thorrecomp-output"))
    parser.add_argument("--authorized-homebrew", action="store_true", help="Confirm you have rights to build this trusted homebrew")
    parser.add_argument("--verify-only", action="store_true", help="Validate format and checksum without executing compiler")
    args = parser.parse_args()
    try:
        program, sha = verify_request(args.request)
        print(f"Verified request: {len(program)} bytes, SHA-256 {sha}")
        if args.verify_only:
            return
        if not args.authorized_homebrew:
            parser.error("Explicit trusted homebrew authorization required before compilation")
        args.output.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(prefix="thorrecomp-gba-") as tmp:
            path = Path(tmp) / "program.bin"
            path.write_bytes(program)
            env = {**os.environ, "GBA_HOMEBREW_FILE": str(path),
                   "GBA_HOMEBREW_SHA256": sha, "GBA_HOMEBREW_AUTHORIZED": "yes"}
            subprocess.run(["bash", "apk-builder/build-gba.sh"], cwd=ROOT, env=env, check=True)
        apk = ROOT / "build" / f"ThorRecomp-GBA-{sha[:24]}.apk"
        receipt = apk.with_suffix(".receipt.json")
        data = json.loads(receipt.read_text())
        if data["sha256"] != sha or data["apk_sha256"] != hashlib.sha256(apk.read_bytes()).hexdigest():
            raise ValueError("Build receipt mismatch")
        for source in (apk, receipt):
            dest = args.output / source.name
            shutil.copy2(source, dest)
            print(dest)
    except (OSError, ValueError, KeyError, zipfile.BadZipFile, subprocess.CalledProcessError) as error:
        parser.exit(1, f"Build request failed: {error}\n")


if __name__ == "__main__":
    main()
