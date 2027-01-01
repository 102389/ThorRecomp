use std::sync::atomic::{AtomicBool, Ordering};
pub const API: u16 = 1;
pub const TARGET: &str = "android-33-arm64-v8a";
#[derive(Debug, PartialEq)]
pub enum Error {
    Cancelled,
    Unauthorized,
    Unsupported,
    Size,
    Duplicate,
    Version,
    Validation,
}
pub type Result<T> = std::result::Result<T, Error>;
pub struct Info {
    pub api: u16,
    pub id: &'static str,
    pub revision: &'static str,
    pub target: &'static str,
    pub input: &'static str,
    pub capabilities: &'static [&'static str],
    pub limit: usize,
}
pub struct Job<'a> {
    pub bytes: &'a [u8],
    pub authorized: bool,
    pub profile: &'a str,
    pub target: &'a str,
    pub cancel: &'a AtomicBool,
}
impl Job<'_> {
    pub fn check(&self) -> Result<()> {
        if self.cancel.load(Ordering::Relaxed) {
            Err(Error::Cancelled)
        } else {
            Ok(())
        }
    }
}
pub struct Plan {
    pub steps: usize,
}
pub struct Artifact {
    pub rust: String,
    pub c11: Vec<String>,
    pub diagnostic: &'static str,
}
pub trait Backend {
    fn info(&self) -> Info;
    fn probe(&self, bytes: &[u8]) -> bool;
    fn plan(&self, job: &Job) -> Result<Plan>;
    fn generate(&self, job: &Job, plan: &Plan) -> Result<Artifact>;
    fn verify(&self, job: &Job, artifact: &Artifact) -> Result<()>;
}
#[derive(Default)]
pub struct Registry(Vec<Box<dyn Backend>>);
impl Registry {
    pub fn register(&mut self, b: impl Backend + 'static) -> Result<()> {
        let meta = b.info();
        if meta.api != API {
            return Err(Error::Version);
        }
        if self.0.iter().any(|x| x.info().id == meta.id) {
            return Err(Error::Duplicate);
        }
        self.0.push(Box::new(b));
        Ok(())
    }
    pub fn build(&self, id: &str, j: &Job) -> Result<Artifact> {
        j.check()?;
        if !j.authorized {
            return Err(Error::Unauthorized);
        }
        let b = self
            .0
            .iter()
            .find(|x| x.info().id == id)
            .ok_or(Error::Unsupported)?;
        let m = b.info();
        if j.bytes.is_empty() || j.bytes.len() > m.limit {
            return Err(Error::Size);
        }
        if m.target != j.target || !b.probe(j.bytes) {
            return Err(Error::Unsupported);
        }
        let p = b.plan(j)?;
        j.check()?;
        let a = b.generate(j, &p)?;
        j.check()?;
        if a.rust.is_empty() == a.c11.is_empty() { return Err(Error::Validation); }
        let size = a.c11.iter().try_fold(a.rust.len(), |n, unit| n.checked_add(unit.len())).ok_or(Error::Size)?;
        if size > 8 * 1024 * 1024 {
            return Err(Error::Size);
        }
        b.verify(j, &a)?;
        j.check()?;
        Ok(a)
    }
}
