// Original ThorRecomp diagnostic-only ring. No guest instruction bytes or memory.
const CAP: usize=16;
#[derive(Clone, Copy)]
struct Entry { key:u32, native:bool }

pub(super) struct DispatchTrace {
    entries:[Entry;CAP], next:usize, len:usize,
}
impl DispatchTrace {
    pub(super) const fn new()->Self {
        Self{entries:[Entry{key:0,native:false};CAP],next:0,len:0}
    }
    #[inline]
    pub(super) fn push(&mut self,key:u32,native:bool) {
        self.entries[self.next]=Entry{key,native};
        self.next=(self.next+1)%CAP;
        self.len=(self.len+1).min(CAP);
    }
    pub(super) fn render(&self)->String {
        use std::fmt::Write;
        let mut out=String::new();
        let start=(self.next+CAP-self.len)%CAP;
        for i in 0..self.len {
            let e=self.entries[(start+i)%CAP];
            let _=write!(out,"{}{:08x}/{} ",if e.native{"N@"}else{"I@"},e.key&!1,if e.key&1!=0{"T"}else{"A"});
        }
        out
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn chronological_bounded_modes() {
        let mut trace=DispatchTrace::new();
        assert!(trace.render().is_empty());
        for i in 0u32..20 {trace.push(0x08000000+i*4+(i&1),i%2==0);}
        let s=trace.render();
        let tokens=s.split_whitespace().collect::<Vec<_>>();
        assert_eq!(tokens.len(),16);
        assert_eq!(tokens[0],"N@08000010/A");
        assert_eq!(tokens[15],"I@0800004c/T");
    }
}
