// The GBA analyzer, C emitter and TinyCC driver are sourced from the pinned
// JRickey/gba-recomp revision. This module only stages the job and validates it.
#[path = "../build/gba-upstream/crates/recomp-core/src/analyze.rs"]
pub(super) mod analyze;
#[path = "../build/gba-upstream/crates/recomp-core/src/emit.rs"]
mod emit;
#[path = "../build/gba-runtime/ondevice/tcc.rs"]
mod tcc;
use super::*;
use std::{ffi::{c_char, CStr}, fs, path::{Path, PathBuf}, os::unix::fs::PermissionsExt};

// Callback is active only on the synchronous compiler JNI thread.
#[cfg(target_os="android")]
unsafe extern "C" { fn thor_compiler_stage(stage: *const c_char); }
fn stage(name: &CStr) {
    #[cfg(target_os="android")]
    unsafe { thor_compiler_stage(name.as_ptr()); }
    #[cfg(not(target_os="android"))]
    let _ = name;
}
const MAX_INPUT: usize = 64 * 1024;
const MAX_C: usize = 8 * 1024 * 1024;
const MAX_ELF: usize = 16 * 1024 * 1024;
const MAX_BLOCKS: usize = 4096;

fn read_program(path: &Path) -> Result<Vec<u8>, String> {
    if fs::metadata(path).map_err(|e| e.to_string())?.len() > MAX_INPUT as u64 {
        return Err("on-device pilot limit: 64 KiB".into());
    }
    let p = fs::read(path).map_err(|e| e.to_string())?;
    if p.len() < 4 || p.len() > MAX_INPUT || p.len() % 4 != 0 {
        return Err("invalid homebrew input size".into());
    }
    Ok(p)
}
fn compile(program: &[u8], folder: &Path, libdir: &Path, include: &Path) -> Result<(), String> {
    stage(c"analyze guest instructions");
    let view = analyze::View { rom: program, ewram: None, iwram: None, bios: None };
    let analysis = analyze::analyze(&view, &[]);
    if analysis.blocks.is_empty() || analysis.blocks.len() > MAX_BLOCKS {
        return Err("block limit exceeded or no eligible blocks".into());
    }
    stage(c"emit generated C");
    let mut files = Vec::new();
    let mut size = 0usize;
    emit::emit_c_chunked(&analysis, &view, 256*1024, |source, _| {
        size = size.checked_add(source.len()).ok_or("C size overflow")?;
        if size > MAX_C { return Err("generated C limit exceeded".into()); }
        let path = folder.join(format!("chunk{:04}.c", files.len()));
        fs::write(&path, source).map_err(|e| e.to_string())?;
        files.push(path.to_string_lossy().into_owned());
        Ok(())
    }).map_err(|e| format!("C emission: {e}"))?;
    if files.is_empty() { return Err("no emitted C".into()); }
    let output = folder.join("guest.so");
    stage(c"TinyCC compile and link");
    let result = tcc::compile_to_dll(libdir, include, &files, &output);
    for f in files { let _ = fs::remove_file(f); }
    result.map_err(|e| format!("TinyCC compile/link: {e}"))?;
    stage(c"verify generated ELF");
    verify_elf(&output).map_err(|e| format!("ELF verification: {e}"))?;
    fs::set_permissions(&output, fs::Permissions::from_mode(0o400)).map_err(|e| e.to_string())?;
    Ok(())
}

// Only our generated, private ELF64 shared library is accepted. Reject
// writable/executable segments, executable stack and underaligned load pages.
fn verify_elf(path: &Path) -> Result<(), String> {
    if fs::metadata(path).map_err(|e| e.to_string())?.len() > MAX_ELF as u64 {
        return Err("ELF size limit".into());
    }
    let b = fs::read(path).map_err(|e| e.to_string())?;
    let invalid = || "invalid or unsupported generated ELF".to_string();
    let u16at = |i: usize| b.get(i..i+2).map(|s| u16::from_le_bytes(s.try_into().unwrap())).ok_or_else(invalid);
    let u32at = |i: usize| b.get(i..i+4).map(|s| u32::from_le_bytes(s.try_into().unwrap())).ok_or_else(invalid);
    let u64at = |i: usize| b.get(i..i+8).map(|s| u64::from_le_bytes(s.try_into().unwrap())).ok_or_else(invalid);
    if b.len() < 64 || b[..7] != *b"\x7fELF\x02\x01\x01" || u16at(16)? != 3 {
        return Err(invalid());
    }
    let machine = if cfg!(target_arch="aarch64") { 183 } else { 62 };
    if u16at(18)? != machine || u16at(54)? != 56 { return Err(invalid()); }
    let offset = usize::try_from(u64at(32)?).map_err(|_| invalid())?;
    let count = usize::from(u16at(56)?);
    if count == 0 || count > 64 || offset.checked_add(count*56).filter(|&i| i <= b.len()).is_none() {
        return Err(invalid());
    }
    let mut executable = false; let mut nonexec_stack = false;
    for i in 0..count {
        let p=offset+i*56; let kind=u32at(p)?; let flags=u32at(p+4)?;
        if (kind == 1 && flags & 3 == 3) || (kind == 0x6474e551 && flags & 1 == 1) {
            return Err("generated ELF requires unsafe executable mapping".into());
        }
        if kind == 0x6474e551 { nonexec_stack=true; }
        if kind == 2 {
            let start=usize::try_from(u64at(p+8)?).map_err(|_|invalid())?;
            let size=usize::try_from(u64at(p+32)?).map_err(|_|invalid())?;
            let end=start.checked_add(size).filter(|&i|i<=b.len()).ok_or_else(invalid)?;
            if size % 16 != 0 { return Err(invalid()); }
            for d in (start..end).step_by(16) {
                let tag=u64at(d)?;
                if tag==1 || tag==22 || (tag==30 && u64at(d+8)? & 4 != 0) {
                    return Err("generated ELF has external dependencies or text relocations".into());
                }
                if tag==0 { break; }
            }
        }
        if kind == 1 {
            if u64at(p+48)? < 16384 || u64at(p+8)? % 16384 != u64at(p+16)? % 16384 {
                return Err("generated ELF lacks 16 KiB load alignment".into());
            }
            if flags & 1 == 1 { executable=true; }
        }
    }
    if !executable || !nonexec_stack { return Err(invalid()); }
    Ok(())
}

fn load(program: Vec<u8>, libpath: &Path) -> Result<Runner,String> {
    verify_elf(libpath)?;
    if fs::metadata(libpath).map_err(|e|e.to_string())?.permissions().mode() & 0o222 != 0 {
        return Err("generated library is writable".into());
    }
    // Only the fixed file generated within the private per-job directory.
    // No external library paths or user-supplied ELF are accepted by the UI.
    let lib = unsafe { libloading::Library::new(libpath) }.map_err(|e| format!("Android dynamic loader: {e}"))?;
    let blocks = unsafe {
        let count = **lib.get::<*const u64>(b"rcg_block_count\0").map_err(|e| e.to_string())?;
        if count==0 || count>MAX_BLOCKS as u64 { return Err("invalid table size".into()); }
        let data = *lib.get::<*const RcgBlock>(b"rcg_blocks\0").map_err(|e| e.to_string())?;
        std::slice::from_raw_parts(data, count as usize).to_vec()
    };
    if !blocks.windows(2).all(|w| w[0].key < w[1].key) || blocks.iter().any(|b| b.key>>24 != 8) {
        return Err("invalid dispatch table".into());
    }
    Ok(Runner { machine: Machine::new(program), native_calls:0, fallback:0, blocks, trace:DispatchTrace::new(), _library:Some(lib) })
}
fn check(program: &[u8], path: &Path) -> Result<(), String> {
    stage(c"load generated ELF for differential verification");
    let mut native=load(program.to_vec(), path)?;
    let mut reference=Runner::new_program(program.to_vec(), vec![]);
    for (index,key) in [0,1,0].into_iter().enumerate() {
        stage(c"compare generated runtime to reference");
        if !native.frame(key,true) {
            return Err(format!("native frame {index} exceeded step budget; PC={:08x}",native.machine.cpu.regs[15]));
        }
        if !reference.frame(key,false) {
            return Err(format!("reference frame {index} exceeded step budget; PC={:08x}",reference.machine.cpu.regs[15]));
        }
        let reason=if native.machine.bus.framebuffer != reference.machine.bus.framebuffer { "framebuffer mismatch" }
        else if native.machine.bus.audio_buf != reference.machine.bus.audio_buf { "audio mismatch" }
        else if native.machine.bus.unhandled_swis != 0 { "unhandled guest BIOS call" }
        else { continue; };
        return Err(format!("frame {index}: {reason}; native PC={:08x} reference PC={:08x} native dispatches={} fallback={}",
            native.machine.cpu.regs[15],reference.machine.cpu.regs[15],native.native_calls,native.fallback));
    }
    if native.native_calls==0 { return Err("no native dispatch observed".into()); }
    Ok(())
}
unsafe fn path(p:*const c_char) -> Result<PathBuf,String> {
    if p.is_null() { return Err("missing path".into()); }
    Ok(PathBuf::from(unsafe { CStr::from_ptr(p) }.to_str().map_err(|e|e.to_string())?))
}
#[no_mangle]
pub unsafe extern "C" fn thor_gba_compile_local(dir:*const c_char, libdir:*const c_char, inc:*const c_char, err:*mut c_char, cap:usize) -> i32 {
    let result = (|| {
        stage(c"native input validation");
        let dir=unsafe { path(dir)? }; let libdir=unsafe { path(libdir)? }; let inc=unsafe { path(inc)? };
        let program=read_program(&dir.join("program.bin")).map_err(|e| format!("Input validation: {e}"))?;
        compile(&program,&dir,&libdir,&inc)?;
        check(&program,&dir.join("guest.so")).map_err(|e| format!("Runtime verification: {e}"))
    })();
    match result {
        Ok(()) => 0,
        Err(e) => {
            if !err.is_null() && cap>0 {
                let n=e.len().min(cap-1);
                unsafe { std::ptr::copy_nonoverlapping(e.as_ptr(), err.cast(), n); *err.add(n)=0; }
            }
            -1
        }
    }
}
#[no_mangle]
pub unsafe extern "C" fn thor_gba_reset_local(dir:*const c_char)->i32 {
    let r = (|| { let dir=unsafe {path(dir)?}; load(read_program(&dir.join("program.bin"))?,&dir.join("guest.so")) })();
    match (r,RUNNER.lock()) {
        (Ok(r),Ok(mut l)) => {
            *l=Some(r);
            if let Ok(mut err)=RESET_ERROR.lock() {*err=None;}
            0
        },
        (Err(e),Ok(mut l)) => {
            *l=None;
            if let Ok(mut err)=RESET_ERROR.lock() {*err=Some(format!("Local runtime loader: {e}"));}
            -1
        },
        _ => -1
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn upstream_tcc_and_runtime() {
        let libdir=PathBuf::from(std::env::var("THOR_TCC_HOST").unwrap());
        let inc=PathBuf::from(std::env::var("THOR_TCC_INCLUDE").unwrap());
        let root=PathBuf::from("build/gba-runtime");
        for sample in ["palette.bin","thumb.bin"] {
            let dir=root.join(format!("test-tcc-{sample}"));
            let _=fs::remove_dir_all(&dir); fs::create_dir(&dir).unwrap();
            let input=fs::read(root.join(sample)).unwrap();
            compile(&input,&dir,&libdir,&inc).unwrap();
            check(&input,&dir.join("guest.so")).unwrap();
            println!("{sample}: upstream TinyCC compiled shared object; three frames and audio match reference");
        }
    }
}
