import pathlib
import subprocess
import sys
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "apk-builder/symbolize-diagnostics.py"
ID = "0123456789abcdef"

class SymbolizerTest(unittest.TestCase):
    def test_requires_matching_build_id(self):
        with tempfile.TemporaryDirectory() as d:
            root = pathlib.Path(d)
            tools = root / "tools"
            tools.mkdir()
            symbols = root / "symbols" / ID
            symbols.mkdir(parents=True)
            (symbols / "libthor_gba.so").write_bytes(b"synthetic ELF placeholder")
            report = root / "report.txt"
            report.write_text(f"#00 pc 1234 libthor_gba.so (foo+0) (BuildId: {ID})\n")
            def tool(name, content):
                path = tools / name
                path.write_text("#!/bin/sh\n" + content + "\n")
                path.chmod(0o700)
            tool("llvm-readelf", "printf 'Build ID: deadbeefdeadbeef\\n'")
            tool("llvm-symbolizer", "printf 'thor_gba_frame\\ngba.rs:42:7\\n'")
            cmd = [sys.executable, str(SCRIPT), str(report), "--symbols", str(root / "symbols"),
                   "--llvm-bin", str(tools)]
            res = subprocess.run(cmd, capture_output=True, text=True)
            self.assertEqual(res.returncode, 1)
            self.assertIn("mismatch", res.stdout)
            self.assertNotIn("gba.rs", res.stdout)
            tool("llvm-readelf", f"printf 'Build ID: {ID}\\n'")
            res = subprocess.run(cmd, capture_output=True, text=True)
            self.assertEqual(res.returncode, 0)
            self.assertIn("gba.rs:42:7", res.stdout)

if __name__ == "__main__":
    unittest.main()
