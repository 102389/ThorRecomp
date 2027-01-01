package org.thorrecomp.gba;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
final class DiagnosticTest {
    private static void require(boolean b,String message){if(!b)throw new AssertionError(message);}
    private static byte[] concat(byte[]... a)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();for(byte[] x:a)b.write(x);return b.toByteArray();}
    private static byte[] var(long n){ByteArrayOutputStream b=new ByteArrayOutputStream();do {int x=(int)n&127;n>>>=7;b.write(n==0?x:x|128);}while(n!=0);return b.toByteArray();}
    private static byte[] number(int tag,long n)throws IOException{return concat(var(tag*8),var(n));}
    private static byte[] field(int tag,byte[] data)throws IOException{return concat(var(tag*8+2),var(data.length),data);}
    private static byte[] str(int tag,String s)throws IOException{return field(tag,s.getBytes(StandardCharsets.UTF_8));}
    private static InputStream input(byte[] b){return new ByteArrayInputStream(b);}
    public static void main(String[] args)throws Exception {
        byte[] frame=concat(number(1,0x12345),number(2,0xdeadbeef),str(4,"thor_gba_frame"),number(5,7),str(6,"/private/user/libthor_gba.so"),str(8,"abcdef0123456789"));
        byte[] thread=concat(field(4,frame),str(5,"SECRET_MEMORY"));
        byte[] entry=concat(field(2,thread),number(1,42));
        byte[] nativeData=concat(field(16,entry),str(14,"PRIVATE_ABORT_PAYLOAD"),str(18,"PRIVATE_LOGCAT"),number(6,42));
        String s=DiagnosticTrace.nativeTrace(input(nativeData));
        require(s.contains("pc 12345 libthor_gba.so (thor_gba_frame+7) (BuildId: abcdef0123456789)"),s);
        for(String secret:List.of("/private","deadbeef","SECRET_MEMORY","PRIVATE_ABORT","PRIVATE_LOGCAT"))require(!s.contains(secret),"leaked "+secret);
        require(DiagnosticTrace.nativeTrace(input(concat(number(6,1),field(16,entry)))).contains("unavailable"),"wrong thread");
        require(DiagnosticTrace.nativeTrace(input(concat(nativeData,str(14,"ThorRecomp Rust panic at gba.rs:42:9")))).contains("gba.rs:42:9"),"panic location");
        byte[] bad={8,(byte)0x80};try{DiagnosticTrace.nativeTrace(input(bad));throw new AssertionError("truncation accepted");}catch(IOException expected){}
        try{DiagnosticTrace.nativeTrace(input(new byte[DiagnosticTrace.MAX_TRACE+1]));throw new AssertionError("size cap ignored");}catch(IOException expected){}
        String anr="\"main\" prio=5 tid=1\n  at org.thorrecomp.gba.GbaActivity.onPause(GbaActivity.java:19)\nsecret data\n\"worker\"\n at other.Work.run(Work.java:5)\n";
        s=DiagnosticTrace.anrTrace(input(anr.getBytes(StandardCharsets.UTF_8)));
        require(s.contains("GbaActivity.java:19")&&!s.contains("secret")&&!s.contains("Work.java"),s);
        s=DiagnosticTrace.clean("TinyCC: /data/user/0/app/cache/chunk0001.c:37: error /private/file https://private.example/",200);
        require(s.contains("chunk0001.c:37")&&!s.contains("/private")&&!s.contains("private.example"),s);
        FrameTiming timing=new FrameTiming();
        timing.sample(-1,1000,2); timing.sample(1000000,2000000,0); timing.sample(3000000,-1,1);
        String timingReport=timing.drain();
        require(timingReport.contains("GPU duration mean us=2000, max us=3000, samples=2")
            &&timingReport.contains("lost frame-metric callbacks=3"),timingReport);
        require(timing.drain().contains("GPU duration unavailable"),"drain reset");
        File dir=Files.createTempDirectory("thor-diagnostics-test").toFile();
        try {
            DiagnosticStore.write(dir,"first","123456",false,16,4);
            File first=new File(dir,"first.log");first.setLastModified(1000);
            DiagnosticStore.write(dir,"second","abcdef",false,16,4);
            DiagnosticStore.write(dir,"third","uvwxyz",false,16,4);
            require(!first.exists()&&DiagnosticStore.reports(dir).length==2,"oldest rotation");
            DiagnosticStore.write(dir,"third","x",false,16,4);
            require(DiagnosticStore.read(new File(dir,"third.log")).equals("uvwxyz"),"duplicate");
            DiagnosticStore.write(dir,"third","xyz",true,16,4);
            require(DiagnosticStore.read(new File(dir,"third.log")).equals("xyz"),"replacement");
            DiagnosticStore.write(dir,"fourth","123",false,100,2);
            require(DiagnosticStore.reports(dir).length==2,"count cap");
            DiagnosticStore.write(dir,"unicode","€".repeat(30000),false,100000,4);
            String trunc=DiagnosticStore.read(new File(dir,"unicode.log"));
            require(trunc.endsWith("[report truncated]\n")&&!trunc.contains("\ufffd"),"UTF-8 truncation");
            require(new File(dir,"unicode.log").length()<=DiagnosticStore.REPORT_LIMIT,"report cap");
            try{DiagnosticStore.write(dir,"../escape","x",false,100000,4);throw new AssertionError("path accepted");}catch(IOException expected){}
        } finally {for(File f:Objects.requireNonNull(dir.listFiles()))Files.delete(f.toPath());Files.delete(dir.toPath());}
        System.out.println("PASS: native trace metadata, privacy filters, malformed input, ANR, source line, rotation, deduplication, replacement, count limit, UTF-8 and safe IDs");
    }
}
