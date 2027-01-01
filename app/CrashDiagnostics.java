package org.thorrecomp.gba;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import android.os.Debug;
import android.os.PowerManager;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileLock;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;

final class CrashDiagnostics {
    private static final String SESSION=UUID.randomUUID().toString();
    private static final String PREFIX="thor-diag-v2:";
    private static final AtomicBoolean collecting=new AtomicBoolean();
    private static final ReentrantLock LOCAL_LOCK=new ReentrantLock();
    private static final AtomicBoolean sampling=new AtomicBoolean();
    private static final ExecutorService sampler=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"thor-diagnostics");t.setDaemon(true);return t;
    });
    private static final ArrayDeque<String> history=new ArrayDeque<>();
    private static String build="unknown";
    private static long lastCpu=-1,lastWall=-1;
    private static final ArrayDeque<String> resourceHistory=new ArrayDeque<>();
    private static File directory(Context c) { return new File(c.getFilesDir(),"diagnostics"); }
    private static String header(Context c) {
        return "ThorRecomp diagnostics v2\nTime: "+new Date()+"\nBuild: "+build+"\nBackend: gba / JRickey de4edf59b872d887046d6a3b005e2df551b6d44c\n"
            +"Compiler: TinyCC a338258d309c888bde96b2d1f206299231a54ddf\nSession: "+SESSION+"\nProcess: "+android.app.Application.getProcessName()
            +" (pid="+android.os.Process.myPid()+")\nAndroid API: "+Build.VERSION.SDK_INT+"\nDevice: "+DiagnosticTrace.clean(Build.MODEL,100)
            +"\nABI: "+Arrays.toString(Build.SUPPORTED_ABIS)+"\n";
    }
    private static boolean store(Context c,String id,String report,boolean replace) {
        File dir=directory(c);
        try {if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())return false;}catch(RuntimeException e){return false;}
        // Never block a crash handler or compiler timeout on another writer.
        if(!LOCAL_LOCK.tryLock())return false;
        try(RandomAccessFile lock=new RandomAccessFile(new File(dir,"rotation.lock"),"rw");
            FileLock held=lock.getChannel().tryLock()) {
            if(held==null)return false;
            DiagnosticStore.write(dir,id,report,replace,DiagnosticStore.LIMIT,DiagnosticStore.COUNT_LIMIT);
            return true;
        } catch(IOException|RuntimeException ignored) {return false;}
        finally {LOCAL_LOCK.unlock();}
    }
    static void install(Context c) {
        Context app=c.getApplicationContext();
        try(InputStream in=c.getAssets().open("diagnostic-build.txt")) {
            String val=new String(in.readNBytes(256),StandardCharsets.US_ASCII).trim();
            if(val.matches("[a-zA-Z0-9_.-]{1,160}"))build=val;
        } catch(IOException ignored){}
        try {
            ActivityManager am=c.getSystemService(ActivityManager.class);
            if(am!=null) {
                byte[] state=(PREFIX+SESSION+":"+build).getBytes(StandardCharsets.US_ASCII);
                if(state.length<=128)am.setProcessStateSummary(state);
            }
        } catch(RuntimeException ignored){}
        Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try {
                store(app,"java-"+SESSION,header(app)+"Java crash\nThread: "+DiagnosticTrace.clean(thread.getName(),100)+"\n"+stack(error)+timeline(),false);
            } catch(Throwable ignored) {}
            finally {
                if(previous!=null)previous.uncaughtException(thread,error);
                else { android.os.Process.killProcess(android.os.Process.myPid()); System.exit(10); }
            }
        });
    }
    static String stack(Throwable error) {
        StringBuilder report=new StringBuilder();
        Throwable cause=error;
        for(int depth=0;cause!=null&&depth<8;depth++,cause=cause.getCause()) {
            report.append("Exception: ").append(cause.getClass().getName()).append('\n');
            StackTraceElement[] frames=cause.getStackTrace();
            for(int i=0;i<Math.min(frames.length,96);i++) {
                StackTraceElement f=frames[i];
                report.append("  at ").append(f.getClassName()).append('.').append(f.getMethodName()).append('(')
                    .append(f.getFileName()==null?"Unknown Source":DiagnosticTrace.module(f.getFileName())).append(':')
                    .append(f.getLineNumber()).append(")\n");
            }
        }
        return report.toString();
    }
    private static synchronized String timeline() {
        return "Recent activity (elapsed ms since boot)\n"+String.join("\n",history)+"\n";
    }
    static synchronized void breadcrumb(String component,String code) {
        if(history.size()>=32)history.removeFirst();
        history.addLast(android.os.SystemClock.elapsedRealtime()+" "+DiagnosticTrace.clean(component,80)+": "+DiagnosticTrace.clean(code,1000));
    }
    private static String metrics(Context c) {
        long wall=android.os.SystemClock.elapsedRealtime(),cpu=android.os.Process.getElapsedCpuTime();
        long previousWall=lastWall;long previousCpu=lastCpu;lastWall=wall;lastCpu=cpu;
        String utilization=(previousWall>=0&&wall>previousWall)?String.format(Locale.ROOT,"%.1f%%",100.0*(cpu-previousCpu)/(wall-previousWall)):"unavailable";
        Debug.MemoryInfo info=new Debug.MemoryInfo();Debug.getMemoryInfo(info);
        ActivityManager am=c.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo sys=new ActivityManager.MemoryInfo();if(am!=null)am.getMemoryInfo(sys);
        PowerManager pm=c.getSystemService(PowerManager.class);
        return "Process CPU (one core=100%): "+utilization+"\nPSS KiB: "+info.getTotalPss()+"\nJava heap used bytes: "+(Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())
            +"\nSystem available bytes: "+(am==null?"unavailable":sys.availMem)+"\nThermal status: "+(pm==null?"unavailable":pm.getCurrentThermalStatus())
            +"\nWhole-device GPU utilization: unavailable via portable Android API; window GPU durations are separate\n";
    }
    // Replaces one bounded checkpoint per process. The periodic path never queues multiple jobs.
    static void checkpoint(Context c,String component,String state,boolean immediate) {
        breadcrumb(component,state);
        if(immediate) {writeCheckpoint(c,false);return;}
        if(!sampling.compareAndSet(false,true))return;
        Context app=c.getApplicationContext();
        sampler.execute(()->{try{writeCheckpoint(app,true);}finally{sampling.set(false);}});
    }
    private static void writeCheckpoint(Context c,boolean sample) {
        String extra="";
        if(sample) {
            try {
                String m=metrics(c);
                synchronized(resourceHistory) {
                    if(resourceHistory.size()>=8)resourceHistory.removeFirst();
                    resourceHistory.addLast("Sample at elapsed ms "+android.os.SystemClock.elapsedRealtime()+"\n"+m);
                }
            }catch(RuntimeException ignored){}
        }
        synchronized(resourceHistory) {extra=String.join("\n",resourceHistory);}
        store(c,"checkpoint-"+SESSION,header(c)+"Last recorded process activity\n"+timeline()+extra,true);
    }
    static void event(Context c,String component,String code) {
        breadcrumb(component,code);
        store(c,"event-"+UUID.randomUUID(),header(c)+DiagnosticTrace.clean(component,80)+"\n"+DiagnosticTrace.clean(code,16000)+"\n"+timeline(),false);
    }
    static void collect(Context c) {
        if(!collecting.compareAndSet(false,true))return;
        try {collectOnce(c);}finally{collecting.set(false);}
    }
    private static void collectOnce(Context c) {
        ActivityManager am=c.getSystemService(ActivityManager.class);
        if(am==null)return;
        long cursor=c.getSharedPreferences("diagnostic-cursor",0).getLong("timestamp",0);
        long newest=cursor;boolean saved=true;
        for(ApplicationExitInfo e:am.getHistoricalProcessExitReasons(null,0,64)) {
            if(e.getTimestamp()<=cursor)continue;
            newest=Math.max(newest,e.getTimestamp());
            int reason=e.getReason();
            if(reason!=ApplicationExitInfo.REASON_CRASH && reason!=ApplicationExitInfo.REASON_CRASH_NATIVE
                && reason!=ApplicationExitInfo.REASON_ANR && reason!=ApplicationExitInfo.REASON_LOW_MEMORY
                && reason!=ApplicationExitInfo.REASON_INITIALIZATION_FAILURE && reason!=ApplicationExitInfo.REASON_SIGNALED
                && reason!=ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE)continue;
            StringBuilder report=new StringBuilder("ThorRecomp process exit v2\nTime: "+new Date(e.getTimestamp())
                +"\nProcess: "+e.getProcessName()+" (pid="+e.getPid()+")\nReason: "+reasonName(reason)
                +"\nExit status/signal: "+e.getStatus()+"\nPSS KiB: "+e.getPss()+"\nRSS KiB: "+e.getRss()
                +"\nAndroid API (collector): "+Build.VERSION.SDK_INT+"\nDevice model: "+Build.MODEL+"\n");
            if(reason==ApplicationExitInfo.REASON_CRASH_NATIVE||reason==ApplicationExitInfo.REASON_ANR) {
                try(InputStream trace=e.getTraceInputStream()) {
                    if(trace==null)report.append("OS trace unavailable\n");
                    else report.append(reason==ApplicationExitInfo.REASON_CRASH_NATIVE?DiagnosticTrace.nativeTrace(trace):DiagnosticTrace.anrTrace(trace));
                } catch(IOException|RuntimeException ignored){report.append("OS trace unsupported, oversized or unreadable\n");}
            }
            try {
                byte[] bytes=e.getProcessStateSummary();
                String state=bytes==null?"":new String(bytes,StandardCharsets.US_ASCII);
                if(state.matches(PREFIX+"[0-9a-f-]{36}(:[a-zA-Z0-9_.-]{1,70})?")) {
                    String session=state.substring(PREFIX.length(),PREFIX.length()+36);
                    report.append("Exit session: ").append(session).append('\n');
                    if(state.length()>PREFIX.length()+37)report.append("Exit build: ").append(state.substring(PREFIX.length()+37)).append('\n');
                    File checkpoint=new File(directory(c),"checkpoint-"+session+".log");
                    if(checkpoint.isFile())report.append("\nLast persisted checkpoint (may precede crash):\n").append(DiagnosticStore.read(checkpoint));
                    else report.append("Previous checkpoint unavailable\n");
                } else report.append("Previous session unavailable\n");
            } catch(IOException|RuntimeException ignored){report.append("Previous checkpoint unreadable\n");}
            saved &=store(c,"exit-"+e.getTimestamp()+"-"+e.getPid(),report.toString(),false);
        }
        // Retry on next collection if any write failed. IDs deduplicate successful reports.
        if(saved)c.getSharedPreferences("diagnostic-cursor",0).edit().putLong("timestamp",newest).apply();
    }
    private static String reasonName(int reason) {
        switch(reason) {
            case ApplicationExitInfo.REASON_CRASH:return "Java crash";
            case ApplicationExitInfo.REASON_CRASH_NATIVE:return "Native crash";
            case ApplicationExitInfo.REASON_ANR:return "App not responding";
            case ApplicationExitInfo.REASON_LOW_MEMORY:return "Low memory";
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:return "Initialization failure";
            case ApplicationExitInfo.REASON_SIGNALED:return "Process signal";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:return "Excessive resource usage";
            default:return "Other ("+reason+")";
        }
    }
    static String recent(Context c) throws IOException {
        return recent(c,128*1024);
    }
    static String recent(Context c,int maxChars) throws IOException {
        File[] files=DiagnosticStore.reports(directory(c));
        StringBuilder result=new StringBuilder("ThorRecomp diagnostics (latest 20 reports)\nReview before sharing; no automatic upload.\n");
        int count=0;
        for(int i=files.length-1;i>=0&&count<20;i--) {
            if(files[i].getName().startsWith("checkpoint-"))continue;
            try {
                String next=DiagnosticStore.read(files[i]);
                if(result.length()+next.length()+8>maxChars){result.append("\n[Preview limit reached; export the latest 20 reports as a text file]\n");break;}
                result.append("\n---\n").append(next);count++;
            } catch(FileNotFoundException ignored) {}
        }
        if(count==0)result.append("\nNo recorded failures.\n");
        return result.toString();
    }
}
