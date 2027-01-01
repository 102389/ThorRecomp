package org.thorrecomp.gba;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileLock;
import java.util.*;

final class CrashDiagnostics {
    private static final long LIMIT=500_000_000L;
    private static final int REPORT_LIMIT=64*1024;
    private static File directory(Context c) { return new File(c.getFilesDir(),"diagnostics"); }
    private static File[] reports(File dir) {
        File[] files=dir.listFiles((d,n)->n.endsWith(".log"));
        if(files==null)return new File[0];
        Arrays.sort(files,Comparator.comparingLong(File::lastModified).thenComparing(File::getName));
        return files;
    }
    private static void trim(File dir,long incoming) throws IOException {
        File[] files=reports(dir); long total=0;
        for(File f:files)total+=f.length();
        for(File f:files) {
            if(total+incoming<=LIMIT)break;
            long size=f.length();
            if(!f.delete())throw new IOException("Cannot rotate diagnostics");
            total-=size;
        }
        if(total+incoming>LIMIT)throw new IOException("Diagnostics quota exceeded");
    }
    private static synchronized void store(Context c,String id,String report) {
        File dir=directory(c);
        if(!dir.isDirectory()&&!dir.mkdirs())return;
        try(RandomAccessFile lock=new RandomAccessFile(new File(dir,"rotation.lock"),"rw");
            FileLock ignored=lock.getChannel().lock()) {
            File file=new File(dir,id+".log");
            if(file.exists())return;
            byte[] data=report.getBytes(StandardCharsets.UTF_8);
            int length=Math.min(data.length,REPORT_LIMIT);
            trim(dir,length);
            try(FileOutputStream out=new FileOutputStream(file)){out.write(data,0,length);}
        } catch(IOException|RuntimeException ignored) {}
    }
    static void install(Context c) {
        Context app=c.getApplicationContext();
        Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try {
                StringBuilder report=new StringBuilder("Java crash\n"+new Date()+"\nProcess: "+android.app.Application.getProcessName()+"\n");
                Throwable cause=error;
                for(int depth=0;cause!=null&&depth<8;depth++,cause=cause.getCause()) {
                    report.append("Exception: ").append(cause.getClass().getName()).append('\n');
                    StackTraceElement[] frames=cause.getStackTrace();
                    for(int i=0;i<Math.min(frames.length,128);i++)report.append("  at ").append(frames[i]).append('\n');
                }
                store(app,"java-"+UUID.randomUUID(),report.toString());
            } catch(Throwable ignored) {}
            finally {
                if(previous!=null)previous.uncaughtException(thread,error);
                else { android.os.Process.killProcess(android.os.Process.myPid()); System.exit(10); }
            }
        });
    }
    static void event(Context c,String component,String code) {
        store(c,"event-"+UUID.randomUUID(),new Date()+"\n"+component+"\n"+code+"\n");
    }
    static void collect(Context c) {
        ActivityManager am=c.getSystemService(ActivityManager.class);
        if(am==null)return;
        long cursor=c.getSharedPreferences("diagnostic-cursor",0).getLong("timestamp",0);
        long newest=cursor;
        for(ApplicationExitInfo e:am.getHistoricalProcessExitReasons(null,0,64)) {
            if(e.getTimestamp()<=cursor)continue;
            newest=Math.max(newest,e.getTimestamp());
            int reason=e.getReason();
            if(reason!=ApplicationExitInfo.REASON_CRASH && reason!=ApplicationExitInfo.REASON_CRASH_NATIVE
                && reason!=ApplicationExitInfo.REASON_ANR && reason!=ApplicationExitInfo.REASON_LOW_MEMORY
                && reason!=ApplicationExitInfo.REASON_INITIALIZATION_FAILURE && reason!=ApplicationExitInfo.REASON_SIGNALED)continue;
            String report="ThorRecomp process exit\nTime: "+new Date(e.getTimestamp())
                +"\nProcess: "+e.getProcessName()+"\nReason: "+reasonName(reason)
                +"\nExit status/signal: "+e.getStatus()+"\nPSS KiB: "+e.getPss()+"\nRSS KiB: "+e.getRss()
                +"\nAndroid API: "+Build.VERSION.SDK_INT+"\nDevice model: "+Build.MODEL
                +"\nABI: "+Arrays.toString(Build.SUPPORTED_ABIS)+"\n";
            // OS trace may contain private paths or memory; do not persist raw tombstones.
            store(c,"exit-"+e.getTimestamp()+"-"+e.getPid(),report);
        }
        c.getSharedPreferences("diagnostic-cursor",0).edit().putLong("timestamp",newest).apply();
    }
    private static String reasonName(int reason) {
        switch(reason) {
            case ApplicationExitInfo.REASON_CRASH:return "Java crash";
            case ApplicationExitInfo.REASON_CRASH_NATIVE:return "Native crash";
            case ApplicationExitInfo.REASON_ANR:return "App not responding";
            case ApplicationExitInfo.REASON_LOW_MEMORY:return "Low memory";
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:return "Initialization failure";
            case ApplicationExitInfo.REASON_SIGNALED:return "Process signal";
            default:return "Other ("+reason+")";
        }
    }
    static String recent(Context c) throws IOException {
        File[] files=reports(directory(c));
        StringBuilder result=new StringBuilder("ThorRecomp diagnostics (latest 20 reports)\n");
        for(int i=files.length-1;i>=Math.max(0,files.length-20);i--) {
            try(InputStream in=new FileInputStream(files[i])) {
                byte[] data=in.readNBytes(REPORT_LIMIT);
                result.append("\n---\n").append(new String(data,StandardCharsets.UTF_8));
            } catch(FileNotFoundException ignored) {}
        }
        return result.toString();
    }
}
