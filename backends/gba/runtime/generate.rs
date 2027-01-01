// Host-only AOT compiler bridge. Upstream analyzer and emitter are unmodified.
#[path = "../../../build/gba-upstream/crates/recomp-core/src/analyze.rs"]
mod analyze;
#[path = "../../../build/gba-upstream/crates/recomp-core/src/emit.rs"]
mod emit;
use std::{fs, path::PathBuf, sync::atomic::AtomicBool};
use thor::*;

fn fnv64(bytes: &[u8]) -> u64 { bytes.iter().fold(0xcbf29ce484222325u64, |h, b| (h ^ u64::from(*b)).wrapping_mul(0x100000001b3)) }
const REV: &str = "de4edf59b872d887046d6a3b005e2df551b6d44c";
struct Gba { approved: Vec<u8> }
impl Backend for Gba {
    fn info(&self) -> Info {
        Info { api: API, id: "gba", revision: REV, target: TARGET,
            input: "approved local homebrew", capabilities: &["ARM", "Thumb", "C11", "hardware-runtime"], limit: 262144 }
    }
    fn probe(&self, bytes: &[u8]) -> bool { bytes == self.approved && bytes.len() >= 4 && bytes.len() % 4 == 0 }
    fn plan(&self, job: &Job) -> Result<Plan> {
        if job.profile != "homebrew-v1" || !self.probe(job.bytes) { return Err(Error::Unsupported); }
        Ok(Plan { steps: 1 })
    }
    fn generate(&self, job: &Job, _: &Plan) -> Result<Artifact> {
        job.check()?;
        let view = analyze::View { rom: job.bytes, ewram: None, iwram: None, bios: None };
        let result = analyze::analyze(&view, &[]);
        if result.blocks.is_empty() || result.blocks.len() > 4096 { return Err(Error::Size); }
        let mut c11 = Vec::new();
        emit::emit_c_chunked(&result, &view, 256 * 1024, |source, _| {
            if job.check().is_err() { return Err("cancelled".into()); }
            c11.push(source.to_owned());
            Ok(())
        }).map_err(|_| if job.check().is_err() { Error::Cancelled } else { Error::Validation })?;
        Ok(Artifact { rust: String::new(), c11, diagnostic: "Local homebrew AOT" })
    }
    fn verify(&self, job: &Job, artifact: &Artifact) -> Result<()> {
        job.check()?;
        if !self.probe(job.bytes) || artifact.c11.is_empty() ||
            !artifact.c11.last().unwrap().contains("rcg_block_count") { return Err(Error::Validation); }
        Ok(())
    }
}
fn main() -> std::result::Result<(), Box<dyn std::error::Error>> {
    let out = PathBuf::from(std::env::args_os().nth(1).ok_or("output directory required")?);
    let path = PathBuf::from(std::env::args_os().nth(2).ok_or("approved staged program required")?);
    let meta = fs::metadata(&path)?;
    if !meta.is_file() || meta.len() > 262144 { return Err("program limit exceeded".into()); }
    let input = fs::read(&path)?;
    let mut r = Registry::default();
    r.register(Gba { approved: input.clone() }).map_err(|e| format!("{e:?}"))?;
    let cancel = AtomicBool::new(false);
    let j = Job { bytes: &input, authorized: true, profile: "homebrew-v1", target: TARGET, cancel: &cancel };
    let artifact = r.build("gba", &j).map_err(|e| format!("{e:?}"))?;
    for (i, c) in artifact.c11.iter().enumerate() { fs::write(out.join(format!("chunk{i:04}.c")), c)?; }
    eprintln!("{} C11 unit(s), {} bytes original input", artifact.c11.len(), input.len());
    Ok(())
}
