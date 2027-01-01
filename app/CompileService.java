package org.thorrecomp.gba;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import java.io.*;
import java.nio.file.Files;

/** Development-only compiler worker; a separate process, not an Android security sandbox. */
public final class CompileService extends Service {
    static { System.loadLibrary("thor_gba"); }
    static final int TIMEOUT_MS=45000;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean busy;
    private native String compileNative(String path, String libraryDir, String includeDir);
    private void nativeStage(String stage) {
        CrashDiagnostics.checkpoint(this,"compiler-native",stage,true);
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        if(intent==null) { stopSelf(id); return START_NOT_STICKY; }
        ResultReceiver receiver=intent.getParcelableExtra("result",ResultReceiver.class);
        String job=intent.getStringExtra("job"), sha=intent.getStringExtra("sha");
        if(receiver==null) { if(!busy)stopSelf(id); return START_NOT_STICKY; }
        if(busy) { send(receiver,false,"Compiler already busy."); return START_NOT_STICKY; }
        busy=true;
        Runnable timeout=()->{
            CrashDiagnostics.event(this,"compiler","Timeout after "+TIMEOUT_MS+" ms; job="+job);
            send(receiver,false,"Compiler timed out; no output approved.");
            android.os.Process.killProcess(android.os.Process.myPid());
        };
        handler.postDelayed(timeout,TIMEOUT_MS);
        new Thread(()->{
            long started=System.nanoTime();
            String stage="validate input";
            CrashDiagnostics.checkpoint(this,"compiler","Starting job "+job+"; input sha256="+sha,true);
            String failure=null;
            try {
                File dir=jobDirectory(this,job);
                File input=new File(dir,"program.bin");
                byte[] data;
                try(InputStream in=new FileInputStream(input)){data=HomebrewRequest.readBounded(in,65536);}
                HomebrewRequest.validate(data);
                if(!HomebrewRequest.hash(data).equals(sha))throw new IOException("Input checksum mismatch");
                stage="stage compiler headers";
                CrashDiagnostics.checkpoint(this,"compiler",stage,true);
                File include=new File(dir,"include");
                if(!include.mkdir())throw new IOException("Include staging failed");
                for(String name:new String[]{"stdint.h","tccdefs.h"}) {
                    try(InputStream in=getAssets().open("compiler/"+name); OutputStream out=new FileOutputStream(new File(include,name))) {
                        out.write(HomebrewRequest.readBounded(in,262144));
                    }
                }
                stage="native analysis / C emission / TinyCC / differential verification";
                CrashDiagnostics.checkpoint(this,"compiler",stage,true);
                failure=compileNative(dir.getAbsolutePath(),getApplicationInfo().nativeLibraryDir,include.getAbsolutePath());
                if(failure==null) {
                    stage="verify artifact digest";
                    CrashDiagnostics.checkpoint(this,"compiler",stage,true);
                    File artifact=new File(dir,"guest.so");
                    if(!artifact.isFile()||artifact.length()>16*1024*1024)throw new IOException("Compiler output missing");
                    String elf;
                    try(InputStream in=new FileInputStream(artifact)){elf=HomebrewRequest.hash(HomebrewRequest.readBounded(in,16*1024*1024));}
                    Files.write(new File(dir,"verified.txt").toPath(),(sha+"\n"+elf+"\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                }
            } catch(Exception e){failure=stage+": "+(e.getMessage()==null?"Compiler failed":e.getMessage());
                CrashDiagnostics.event(this,"compiler-java",CrashDiagnostics.stack(e));}
            if(failure!=null)CrashDiagnostics.event(this,"compiler","job="+job+"; stage="+stage+"; elapsed ms="+((System.nanoTime()-started)/1000000)+"; "+failure);
            else CrashDiagnostics.checkpoint(this,"compiler","Verified job "+job,true);
            final String result=failure;
            handler.post(()->{
                handler.removeCallbacks(timeout);
                busy=false;
                send(receiver,result==null,result==null?"Compiled; three frames match reference.":result);
                stopSelf();
            });
        },"gba-compiler").start();
        return START_NOT_STICKY;
    }
    private static void send(ResultReceiver r,boolean ok,String message) {
        Bundle b=new Bundle();b.putString("message",message);r.send(ok?1:0,b);
    }
    static File jobDirectory(android.content.Context context,String id) throws IOException {
        if(id==null||!id.matches("[0-9a-f]{32}"))throw new IOException("Invalid job ID");
        return new File(context.getCacheDir(),"gba-job-"+id);
    }
    static File verifiedJob(android.content.Context context,String id,String sha)throws IOException {
        File dir=jobDirectory(context,id);
        byte[] info;
        try(InputStream in=new FileInputStream(new File(dir,"verified.txt"))){info=HomebrewRequest.readBounded(in,130);}
        String[] lines=new String(info,java.nio.charset.StandardCharsets.US_ASCII).split("\n");
        if(lines.length!=2||!lines[0].equals(sha)||!sha.matches("[0-9a-f]{64}"))throw new IOException("Job not verified");
        try(InputStream in=new FileInputStream(new File(dir,"program.bin"))){
            if(!HomebrewRequest.hash(HomebrewRequest.readBounded(in,65536)).equals(sha))throw new IOException("Input changed");
        }
        try(InputStream in=new FileInputStream(new File(dir,"guest.so"))){
            if(!HomebrewRequest.hash(HomebrewRequest.readBounded(in,16*1024*1024)).equals(lines[1]))throw new IOException("Compiled output changed");
        }
        return dir;
    }
}
