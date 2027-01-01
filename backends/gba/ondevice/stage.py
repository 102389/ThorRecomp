#!/usr/bin/env python3
"""Adapt only the platform configuration of the pinned upstream TCC adapter."""
import hashlib, pathlib, sys
src, dst = map(pathlib.Path, sys.argv[1:])
raw = src.read_bytes()
assert hashlib.sha256(raw).hexdigest() == "86e7d33105734d21489fe11694ec79c959b077c22a02f6e8101dc2e28d6c2fb5"
s = raw.decode()
def replace(old, new):
    global s
    assert s.count(old) == 1, old
    s = s.replace(old, new)
replace("lib_dir: &Path, c_files: &[String]", "lib_dir: &Path, include_dir: &Path, c_files: &[String]")
replace('let tcc_add_file = *lib', '''let tcc_set_options = *lib
            .get::<unsafe extern "C" fn(*mut c_void, *const c_char) -> c_int>(b"tcc_set_options\\0")
            .map_err(|e| format!("libtcc tcc_set_options: {e}"))?;
        let tcc_add_file = *lib''')
replace('let inc = lib_dir.join("include");', '''let inc = include_dir;
            let opts = CString::new("-nostdlib -nostdinc -fPIC -Wl,-section-alignment=4000").unwrap();
            if tcc_set_options(s, opts.as_ptr()) != 0 {
                return Err("TinyCC options rejected".into());
            }''')
replace('tcc_add_sysinclude_path(s, cpath(&inc)?.as_ptr());', '''if tcc_add_sysinclude_path(s, cpath(inc)?.as_ptr()) != 0 {
                    return Err("TinyCC include path rejected".into());
                }''')
dst.write_text(s)
