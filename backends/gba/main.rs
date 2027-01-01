use armv4t::{decode_arm, AluOp, Cond, Op, Operand2};
use std::sync::atomic::AtomicBool;
use thor::*;
// Original headerless ARM snippet: MOV r0,#19; ADD r0,r0,#23
const SAMPLE: [u8; 8] = [19, 0, 160, 227, 23, 0, 128, 226];
const REV: &str = "de4edf59b872d887046d6a3b005e2df551b6d44c";
struct Gba;
impl Backend for Gba {
    fn info(&self) -> Info {
        Info {
            api: API,
            id: "gba",
            revision: REV,
            target: TARGET,
            input: "ARM immediate fixture v1",
            capabilities: &["MOV", "ADD"],
            limit: 8,
        }
    }
    fn probe(&self, x: &[u8]) -> bool {
        x.len() == 8 && x[1..4] == SAMPLE[1..4] && x[5..] == SAMPLE[5..]
    }
    fn plan(&self, j: &Job) -> Result<Plan> {
        if j.profile != "arm-immediate-v1" || !self.probe(j.bytes) {
            return Err(Error::Unsupported);
        }
        Ok(Plan { steps: 2 })
    }
    fn generate(&self, j: &Job, p: &Plan) -> Result<Artifact> {
        let mut rust = String::from("pub fn guest()->u32 {\n");
        for (i, word) in j.bytes.chunks_exact(4).take(p.steps).enumerate() {
            j.check()?;
            let ins = decode_arm(
                u32::from_le_bytes(word.try_into().unwrap()),
                0x08000000 + i as u32 * 4,
            );
            let (
                Cond::Al,
                Op::Alu {
                    op,
                    s: false,
                    rd: 0,
                    rn: 0,
                    op2: Operand2::Imm { value, ror: 0 },
                },
            ) = (ins.cond, ins.op)
            else {
                return Err(Error::Unsupported);
            };
            match (i, op) {
                (0, AluOp::Mov) => rust.push_str(&format!("let r0={value}u32;\n")),
                (1, AluOp::Add) => rust.push_str(&format!("r0.wrapping_add({value})\n")),
                _ => return Err(Error::Unsupported),
            }
        }
        rust.push_str("}\n");
        Ok(Artifact {
            rust,
            c11: Vec::new(),
            diagnostic: "ARM immediate fixture only",
        })
    }
    fn verify(&self, j: &Job, a: &Artifact) -> Result<()> {
        if !self.probe(j.bytes)
            || a.rust
                != format!(
                    "pub fn guest()->u32 {{\nlet r0={}u32;\nr0.wrapping_add({})\n}}\n",
                    j.bytes[0], j.bytes[4]
                )
        {
            return Err(Error::Validation);
        }
        Ok(())
    }
}
fn job(bytes: &[u8]) -> Job<'_> {
    static STOP: AtomicBool = AtomicBool::new(false);
    Job {
        bytes,
        authorized: true,
        profile: "arm-immediate-v1",
        target: TARGET,
        cancel: &STOP,
    }
}
fn main() -> Result<()> {
    let mut r = Registry::default();
    r.register(Gba)?;
    let a = r.build("gba", &job(&SAMPLE))?;
    eprintln!("gba {REV} {TARGET}: {}", a.diagnostic);
    print!("{}", a.rust);
    Ok(())
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn registry() {
        let mut r = Registry::default();
        r.register(Gba).unwrap();
        assert_eq!(r.register(Gba), Err(Error::Duplicate));
        assert!(matches!(
            r.build("nes", &job(&SAMPLE)),
            Err(Error::Unsupported)
        ));
        for (j, e) in [
            (job(&[]), Error::Size),
            (job(&[0; 9]), Error::Size),
            (job(&[0; 8]), Error::Unsupported),
            (
                Job {
                    authorized: false,
                    ..job(&SAMPLE)
                },
                Error::Unauthorized,
            ),
            (
                Job {
                    target: "other",
                    ..job(&SAMPLE)
                },
                Error::Unsupported,
            ),
            (
                Job {
                    profile: "other",
                    ..job(&SAMPLE)
                },
                Error::Unsupported,
            ),
            (
                Job {
                    cancel: &AtomicBool::new(true),
                    ..job(&SAMPLE)
                },
                Error::Cancelled,
            ),
        ] {
            assert_eq!(r.build("gba", &j).err(), Some(e));
        }
    }
    #[test]
    fn deterministic() {
        let mut r = Registry::default();
        r.register(Gba).unwrap();
        for n in 0..=255 {
            let mut x = SAMPLE;
            x[4] = n;
            let build = || r.build("gba", &job(&x)).unwrap().rust;
            assert_eq!(build(), build());
            assert!(build().contains(&format!("wrapping_add({n})")));
        }
    }
}
