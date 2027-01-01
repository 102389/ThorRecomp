import hashlib
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
import zipfile
SPEC = importlib.util.spec_from_file_location("prepare_request", Path(__file__).resolve().parents[2]/"apk-builder/prepare-request.py")
MOD = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MOD)

class RequestTests(unittest.TestCase):
    def test_rejections_and_valid(self):
        data=b"1234"
        meta={"schema":1,"backend":"gba","revision":MOD.REV,"target":MOD.TARGET,"sha256":hashlib.sha256(data).hexdigest(),"size":4,"authorized_homebrew":True}
        with tempfile.TemporaryDirectory() as t:
            path=Path(t)/"request.zip"
            def write(m=meta,p=data,extra=None):
                with zipfile.ZipFile(path,"w",zipfile.ZIP_DEFLATED) as z:
                    z.writestr("request.json",json.dumps(m))
                    z.writestr("program.bin",p)
                    if extra is not None:z.writestr(extra,b"test")
            write()
            self.assertEqual(MOD.verify_request(path),(data,meta["sha256"]))
            for m,p,extra in [(meta,b"9999",None),({**meta,"authorized_homebrew":1},data,None),({**meta,"revision":"bad"},data,None),(meta,data,"../escape"),(meta,b"x"*262145,None),({**meta,"size":True},data,None)]:
                write(m,p,extra)
                with self.assertRaises(ValueError): MOD.verify_request(path)

if __name__=="__main__": unittest.main()
