package org.thorrecomp.gba;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.*;
import android.media.*;
import android.view.*;
import android.widget.*;
import android.util.AtomicFile;
import java.io.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class GbaActivity extends Activity {
    static { System.loadLibrary("thor_gba"); }
    private static native int reset();
    private static native int resetLocal(String dir);
    private String localJob,localSha;
    private static native void stop();
    private static native long calls();
    private static native String diagnostic();
    private static native int readBackup(byte[] data);
    private static native int writeBackup(byte[] data);
    private AtomicFile backup;
    private static native int frame(int keys, int[] pixels, short[] audio);
    private final AtomicInteger keys = new AtomicInteger();
    private volatile boolean running, sound;
    private Thread worker;
    private final FrameTiming windowTiming=new FrameTiming();
    private android.os.HandlerThread timingThread;
    private Window.OnFrameMetricsAvailableListener timingListener;
    private TextView status;
    private Display panel;
    private final int[] pixels = new int[240 * 160];
    private final short[] samples = new short[8192];

    private final class Display extends View {
        final Bitmap bitmap = Bitmap.createBitmap(240,160,Bitmap.Config.ARGB_8888);
        final Paint paint = new Paint();
        final Rect dst = new Rect();
        Display() { super(GbaActivity.this); paint.setFilterBitmap(false); }
        synchronized void publish(int[] p) { bitmap.setPixels(p,0,240,0,0,240,160); postInvalidate(); }
        @Override protected synchronized void onDraw(Canvas c) {
            super.onDraw(c);
            float scale = Math.min(getWidth()/240f, getHeight()/160f);
            int w = Math.round(scale*240), h = Math.round(scale*160);
            int x = (getWidth()-w)/2, y = (getHeight()-h)/2;
            dst.set(x,y,x+w,y+h); c.drawColor(0xff111827); c.drawBitmap(bitmap,null,dst,paint);
        }
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if(getPackageName().equals("org.thorrecomp.gba.manager")){
            localJob=getIntent().getStringExtra("local_job");localSha=getIntent().getStringExtra("local_sha");
        }
        try (InputStream in=getAssets().open("program.sha256")) {
            String hash = new String(in.readNBytes(64), java.nio.charset.StandardCharsets.US_ASCII);
            if(hash.matches("[0-9a-f]{64}")) backup=new AtomicFile(new File(getFilesDir(),hash+".sav"));
        } catch(IOException ignored) { }
        if(localJob!=null && localSha!=null && localSha.matches("[0-9a-f]{64}"))
            backup=new AtomicFile(new File(getFilesDir(),localSha+".sav"));
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(18,18,18,18); col.setBackgroundColor(0xff0b1522);
        TextView title = new TextView(this); title.setText("ThorRecomp · GBA runtime");
        title.setTextColor(0xfff1f5f9); title.setTextSize(22); col.addView(title);
        status = new TextView(this); status.setTextColor(0xff93c5fd); status.setText("Starting original AOT diagnostic…"); col.addView(status);
        panel = new Display(); col.addView(panel,new LinearLayout.LayoutParams(-1,0,1));
        TextView hint = new TextView(this); hint.setText("A / controller input is forwarded to the prepared homebrew. Use the separate manager to prepare another homebrew. Default diagnostic: hold A to change color.");
        hint.setTextColor(0xffe2e8f0); col.addView(hint);
        Button a = new Button(this); a.setText("A"); a.setOnTouchListener((v,event) -> {
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN) { keys.getAndUpdate(k->k|1); return true; }
            if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) { keys.getAndUpdate(k->k&~1); if(action==MotionEvent.ACTION_UP) v.performClick(); return true; }
            return true;
        }); col.addView(a);
        Switch audio = new Switch(this); audio.setText("Audio output (default diagnostic is silent)"); audio.setTextColor(0xffe2e8f0); audio.setOnCheckedChangeListener((v,checked)->sound=checked); col.addView(audio);
        if(!getPackageName().equals("org.thorrecomp.gba.manager")) {
        Button logs=new Button(this); logs.setText("Crash diagnostics");
        logs.setOnClickListener(v->new Thread(()->{
            try {
                CrashDiagnostics.collect(this);
                String report=CrashDiagnostics.recent(this);
                runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())new android.app.AlertDialog.Builder(this)
                    .setTitle("Crash diagnostics").setMessage(report).setPositiveButton("Close",null)
                    .setNegativeButton("Export text file",(d,w)->{
                        android.content.Intent save=new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).addCategory(android.content.Intent.CATEGORY_OPENABLE)
                            .setType("text/plain").putExtra(android.content.Intent.EXTRA_TITLE,"ThorRecomp-diagnostics.txt");
                        startActivityForResult(save,44);
                    })
                    .setNeutralButton("Copy report",(d,w)->{
                        android.content.ClipboardManager clipboard=getSystemService(android.content.ClipboardManager.class);
                        if(clipboard!=null)clipboard.setPrimaryClip(android.content.ClipData.newPlainText("ThorRecomp diagnostics",report));
                    }).show();});
            } catch(Exception e){showStatus("Diagnostics unavailable");}
        },"diagnostics-reader").start());col.addView(logs);
        }
        setContentView(col);
    }
    @Override protected void onActivityResult(int request,int result,android.content.Intent intent) {
        super.onActivityResult(request,result,intent);
        if(request!=44||result!=RESULT_OK||intent==null||intent.getData()==null)return;
        android.net.Uri dest=intent.getData();
        new Thread(()->{
            try {
                CrashDiagnostics.collect(this);
                String report=CrashDiagnostics.recent(this,20*DiagnosticStore.REPORT_LIMIT+4096);
                try(OutputStream out=getContentResolver().openOutputStream(dest,"wt")) {
                    if(out==null)throw new IOException("No output stream");
                    out.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                showStatus("Diagnostics exported. Review before sharing.");
            } catch(Exception e){showStatus("Diagnostics export failed");}
        },"diagnostics-export").start();
    }
    private static int keyMask(int code) {
        switch(code) {
            case KeyEvent.KEYCODE_BUTTON_A: return 1; case KeyEvent.KEYCODE_BUTTON_B: return 2;
            case KeyEvent.KEYCODE_BUTTON_SELECT: return 4; case KeyEvent.KEYCODE_BUTTON_START: return 8;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 16; case KeyEvent.KEYCODE_DPAD_LEFT: return 32;
            case KeyEvent.KEYCODE_DPAD_UP: return 64; case KeyEvent.KEYCODE_DPAD_DOWN: return 128;
            case KeyEvent.KEYCODE_BUTTON_R1: return 256; case KeyEvent.KEYCODE_BUTTON_L1: return 512;
            default: return 0;
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int mask = keyMask(event.getKeyCode());
        if(mask==0) return super.dispatchKeyEvent(event);
        if(event.getAction()==KeyEvent.ACTION_DOWN) { keys.getAndUpdate(k->k|mask); return true; }
        if(event.getAction()==KeyEvent.ACTION_UP) { keys.getAndUpdate(k->k&~mask); return true; }
        return super.dispatchKeyEvent(event);
    }
    private void startWindowTiming() {
        if(timingThread!=null)return;
        timingThread=new android.os.HandlerThread("thor-window-metrics");
        timingThread.start();
        timingListener=(window,metrics,lost)->windowTiming.sample(
            metrics.getMetric(FrameMetrics.GPU_DURATION),metrics.getMetric(FrameMetrics.TOTAL_DURATION),lost);
        try {getWindow().addOnFrameMetricsAvailableListener(timingListener,new android.os.Handler(timingThread.getLooper()));}
        catch(RuntimeException unavailable) {
            timingThread.quitSafely();timingThread=null;timingListener=null;
        }
    }
    private void stopWindowTiming() {
        if(timingListener!=null) {
            try {getWindow().removeOnFrameMetricsAvailableListener(timingListener);}catch(RuntimeException ignored){}
            timingListener=null;
        }
        if(timingThread!=null){timingThread.quitSafely();timingThread=null;}
    }
    @Override protected void onResume() {
        super.onResume();
        if(worker!=null) return;
        startWindowTiming();
        running=true;
        worker=new Thread(this::runGuest,"gba-runtime"); worker.start();
    }
    private void runGuest() {
        AudioTrack track=null; long frames=0;
        long lastSample=0;
        long frameWindow=0, frameNanos=0, worstFrame=0;
        CrashDiagnostics.checkpoint(this,"runtime","Starting "+(localJob==null?"bundled diagnostic":"local job "+localJob+"; input sha256="+localSha),true);
        try {
            int initialized;
            if(localJob!=null) {
                try { initialized=resetLocal(CompileService.verifiedJob(this,localJob,localSha).getAbsolutePath()); }
                catch(Exception error){CrashDiagnostics.event(this,"runtime-init",CrashDiagnostics.stack(error));showStatus("Local build rejected: "+error.getMessage());return;}
            } else initialized=reset();
            if(initialized!=0) { CrashDiagnostics.event(this,"runtime","Initialization failed: "+initialized+"; "+diagnostic()); showStatus("Runtime initialization failed"); return; }
            if(backup!=null && backup.getBaseFile().exists()) {
                try (FileInputStream in=backup.openRead()) {
                    byte[] data=in.readNBytes(131073);
                    if(data.length<=131072 && writeBackup(data)!=0) {CrashDiagnostics.event(this,"backup","Backup rejected: size mismatch");showStatus("Backup rejected: size mismatch");}
                } catch(IOException error) { CrashDiagnostics.event(this,"backup-read",CrashDiagnostics.stack(error)); showStatus("Backup read failed"); }
            }
            CrashDiagnostics.checkpoint(this,"runtime","Initialized; "+diagnostic(),true);
            long deadline=System.nanoTime();
            int pending=0, head=0;
            long dropped=0;
            short[] queued=new short[16384];
            while(running) {
                long frameStart=System.nanoTime();
                int n=frame(keys.get(),pixels,samples);
                long nativeNanos=System.nanoTime()-frameStart;
                frameWindow++; frameNanos+=nativeNanos; worstFrame=Math.max(worstFrame,nativeNanos);
                if(n<0) { CrashDiagnostics.event(this,"runtime","Native frame error "+n+"; frame="+frames+"; "+diagnostic()); showStatus("Runtime error "+n); break; }
                panel.publish(pixels);
                if(sound && track==null) {
                    try {
                        int minimum=AudioTrack.getMinBufferSize(65536,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT);
                        if(minimum>0) {
                            track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
                                .setAudioFormat(new AudioFormat.Builder().setSampleRate(65536).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                                .setBufferSizeInBytes(Math.max(minimum,16384)).setTransferMode(AudioTrack.MODE_STREAM).build();
                            track.play();
                        } else {sound=false;CrashDiagnostics.event(this,"audio","Buffer size rejected: "+minimum);}
                    } catch(RuntimeException error) { CrashDiagnostics.event(this,"audio-init",CrashDiagnostics.stack(error)); if(track!=null) { track.release(); track=null; } sound=false; }
                }
                if(track!=null) {
                    if(sound) {
                        if ((n & 1)!=0 || n>samples.length) { CrashDiagnostics.event(this,"audio","Invalid stereo sample count "+n); showStatus("Invalid stereo audio batch"); break; }
                        int overflow=Math.max(0,pending+n-queued.length);
                        if(overflow>0) {
                            head=(head+overflow)%queued.length; pending-=overflow; dropped+=overflow;
                        }
                        int tail=(head+pending)%queued.length;
                        int first=Math.min(n,queued.length-tail);
                        System.arraycopy(samples,0,queued,tail,first);
                        System.arraycopy(samples,first,queued,0,n-first);
                        pending+=n;
                        while(pending>0) {
                            int request=Math.min(pending,queued.length-head);
                            int written=track.write(queued,head,request,AudioTrack.WRITE_NON_BLOCKING);
                            if(written<0 || written>request || (written&1)!=0) {
                                track.release(); track=null; sound=false; pending=0; head=0;
                                CrashDiagnostics.event(this,"audio","AudioTrack write error "+written);
                                showStatus("Audio output failed: "+written); break;
                            }
                            if(written==0) break;
                            head=(head+written)%queued.length; pending-=written;
                            if(written<request) break;
                        }
                    } else { track.release(); track=null; pending=0; head=0; }
                }
                long now=android.os.SystemClock.elapsedRealtime();
                if(now-lastSample>=5000) {
                    lastSample=now;
                    CrashDiagnostics.checkpoint(this,"runtime","frames="+frames+"; native frame mean us="+(frameNanos/Math.max(1,frameWindow)/1000)
                        +"; max us="+(worstFrame/1000)+"; queued samples="+pending+"; dropped audio frames="+(dropped/2)
                        +"; sound="+sound+"; "+windowTiming.drain()+"; "+diagnostic(),false);
                    frameWindow=0;frameNanos=0;worstFrame=0;
                }
                if((++frames%30)==1) showStatus("Guest frames: "+frames+" · native dispatches: "+calls()+" · dropped audio frames: "+(dropped/2));
                deadline += 16742706L; // GBA: 280896 cycles / 16,777,216 Hz
                long wait=deadline-System.nanoTime();
                if(wait>0) java.util.concurrent.locks.LockSupport.parkNanos(wait);
                else if(wait < -100_000_000L) deadline=System.nanoTime();
            }
        } finally {
            if(track!=null) track.release();
            if(backup!=null) {
                byte[] data=new byte[131072];
                int size=readBackup(data);
                if(size>0) {
                    FileOutputStream out=null;
                    try { out=backup.startWrite(); out.write(data,0,size); backup.finishWrite(out); }
                    catch(IOException error) { if(out!=null) backup.failWrite(out); CrashDiagnostics.event(this,"backup-write",CrashDiagnostics.stack(error)); showStatus("Backup write failed"); }
                }
            }
            stop();
            CrashDiagnostics.checkpoint(this,"runtime","Runtime worker stopped after "+frames+" frames",true);
        }
    }
    private void showStatus(String s) { runOnUiThread(()->status.setText(s)); }
    @Override protected void onPause() {
        running=false; keys.set(0);
        if(worker!=null) { worker.interrupt(); try { worker.join(); } catch(InterruptedException e){ Thread.currentThread().interrupt(); } worker=null; }
        stopWindowTiming();
        super.onPause();
    }
}
