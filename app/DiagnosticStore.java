package org.thorrecomp.gba;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Caller holds the inter-process lock. No network access. */
final class DiagnosticStore {
    static final long LIMIT=500_000_000L;
    static final int REPORT_LIMIT=64*1024, COUNT_LIMIT=8192;
    static File[] reports(File dir) {
        File[] list=dir.listFiles((d,n)->n.endsWith(".log"));
        if(list==null)return new File[0];
        Arrays.sort(list,Comparator.comparingLong(File::lastModified).thenComparing(File::getName));
        return list;
    }
    static void write(File dir,String id,String report,boolean replace,long limit,int countLimit)throws IOException {
        if(!id.matches("[a-zA-Z0-9-]{1,128}"))throw new IOException("Invalid diagnostic ID");
        File file=new File(dir,id+".log"),tmp=new File(dir,"pending.tmp");
        if(file.exists()&&!replace)return;
        // Temp file from a killed writer is never interpreted as a report.
        Files.deleteIfExists(tmp.toPath());
        byte[] all=report.getBytes(StandardCharsets.UTF_8);
        if(all.length>REPORT_LIMIT) {
            int end=REPORT_LIMIT-32;
            while(end>0&&(all[end]&0xc0)==0x80)end--;
            byte[] suffix="\n[report truncated]\n".getBytes(StandardCharsets.UTF_8);
            byte[] limited=Arrays.copyOf(all,end+suffix.length);
            System.arraycopy(suffix,0,limited,end,suffix.length);all=limited;
        }
        if(all.length>limit)throw new IOException("Report exceeds quota");
        File[] files=reports(dir);long total=0;int count=files.length;
        for(File f:files)total+=f.length();
        // Include the temporary replacement in the peak disk usage.
        for(File f:files) {
            if(total+all.length<=limit && count+(file.exists()?0:1)<=countLimit)break;
            if(f.equals(file))continue;
            long bytes=f.length();
            if(!f.delete())throw new IOException("Cannot rotate diagnostics");
            total-=bytes;count--;
        }
        if(total+all.length>limit||count+(file.exists()?0:1)>countLimit)throw new IOException("Diagnostics quota exceeded");
        try {
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(all);out.getFD().sync();}
            Files.move(tmp.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally {Files.deleteIfExists(tmp.toPath());}
    }
    static String read(File f)throws IOException {
        try(InputStream in=new FileInputStream(f)){return new String(in.readNBytes(REPORT_LIMIT),StandardCharsets.UTF_8);}
    }
}
