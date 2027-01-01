"""Host execution of the pinned ARM64 Android TinyCC target, no ARM execution."""
import ctypes as c, pathlib, sys, struct
library, include, source, output = map(pathlib.Path,sys.argv[1:])
t=c.CDLL(str(library.resolve()))
t.tcc_new.restype=c.c_void_p
for func in ("tcc_set_options","tcc_add_sysinclude_path","tcc_add_file","tcc_output_file"):
    getattr(t,func).argtypes=[c.c_void_p,c.c_char_p]
t.tcc_set_output_type.argtypes=[c.c_void_p,c.c_int]
t.tcc_delete.argtypes=[c.c_void_p]
s=t.tcc_new()
assert s
try:
    assert t.tcc_set_options(s,b"-nostdlib -nostdinc -fPIC -Wl,-section-alignment=4000")==0
    assert t.tcc_add_sysinclude_path(s,str(include.resolve()).encode())==0
    assert t.tcc_set_output_type(s,4)==0
    assert t.tcc_add_file(s,str(source.resolve()).encode())==0
    assert t.tcc_output_file(s,str(output.resolve()).encode())==0
finally:
    t.tcc_delete(s)
b=output.read_bytes()
assert b[:7]==b"\x7fELF\x02\x01\x01" and struct.unpack_from("<HH",b,16)==(3,183)
off,=struct.unpack_from("<Q",b,32)
stride,count=struct.unpack_from("<HH",b,54)
assert stride==56
stack=False
for p in range(off,off+count*stride,stride):
    typ,flags,offset,vaddr,_,size,_,align=struct.unpack_from("<IIQQQQQQ",b,p)
    if typ==1:
        assert align>=16384 and offset%16384==vaddr%16384 and flags&3!=3
    if typ==0x6474e551:
        assert flags&1==0
        stack=True
    if typ==2:
        for d in range(offset,offset+size,16):
            tag,value=struct.unpack_from("<QQ",b,d)
            assert tag not in (1,22) and not (tag==30 and value&4)
            if tag==0:break
assert stack
print("Generated ARM64 ELF64 ET_DYN: 16 KiB LOAD alignment, non-executable stack, no NEEDED or TEXTREL")
