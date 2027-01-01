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
    private static native int readBackup(byte[] data);
    private static native int writeBackup(byte[] data);
    private AtomicFile backup;
    private static native int frame(int keys, int[] pixels, short[] audio);
    private final AtomicInteger keys = new AtomicInteger();
    private volatile boolean running, sound, resumed, destroyed;
    private volatile boolean initialized;
    private Thread worker;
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
        setContentView(col);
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
    @Override protected void onResume() {
        super.onResume();
        resumed=true;
        startWorker();
    }
    private void startWorker() {
        if(worker!=null || !resumed || destroyed) return;
        running=true;
        worker=new Thread(this::runGuest,"gba-runtime"); worker.start();
    }
    private void runGuest() {
        AudioTrack track=null; long frames=0;
        try {
            if (!initialized) {
            int result;
            if(localJob!=null) {
                try { result=resetLocal(CompileService.verifiedJob(this,localJob,localSha).getAbsolutePath()); }
                catch(Exception error){showStatus("Local build rejected: "+error.getMessage());return;}
            } else result=reset();
            if(result!=0) { showStatus("Runtime initialization failed"); return; }
            if(backup!=null && backup.getBaseFile().exists()) {
                try (FileInputStream in=backup.openRead()) {
                    byte[] data=in.readNBytes(131073);
                    if(data.length<=131072 && writeBackup(data)!=0) showStatus("Backup rejected: size mismatch");
                } catch(IOException error) { showStatus("Backup read failed"); }
            }
            initialized=true;
            }
            long deadline=System.nanoTime();
            int pending=0, head=0;
            long dropped=0;
            short[] queued=new short[16384];
            while(running) {
                int n=frame(keys.get(),pixels,samples);
                if(n<0) { showStatus("Runtime error "+n); break; }
                panel.publish(pixels);
                if(sound && track==null) {
                    try {
                        int minimum=AudioTrack.getMinBufferSize(65536,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT);
                        if(minimum>0) {
                            track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
                                .setAudioFormat(new AudioFormat.Builder().setSampleRate(65536).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                                .setBufferSizeInBytes(Math.max(minimum,16384)).setTransferMode(AudioTrack.MODE_STREAM).build();
                            track.play();
                        } else sound=false;
                    } catch(RuntimeException error) { if(track!=null) { track.release(); track=null; } sound=false; }
                }
                if(track!=null) {
                    if(sound) {
                        if ((n & 1)!=0 || n>samples.length) { showStatus("Invalid stereo audio batch"); break; }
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
                                showStatus("Audio output failed: "+written); break;
                            }
                            if(written==0) break;
                            head=(head+written)%queued.length; pending-=written;
                            if(written<request) break;
                        }
                    } else { track.release(); track=null; pending=0; head=0; }
                }
                if((++frames%30)==1) showStatus("Guest frames: "+frames+" · native dispatches: "+calls()+" · dropped audio frames: "+(dropped/2));
                deadline += 16742706L; // GBA: 280896 cycles / 16,777,216 Hz
                long wait=deadline-System.nanoTime();
                if(wait>0) java.util.concurrent.locks.LockSupport.parkNanos(wait);
                else if(wait < -100_000_000L) deadline=System.nanoTime();
            }
        } finally {
            if(track!=null) track.release();
            if(initialized && backup!=null) {
                byte[] data=new byte[131072];
                int size=readBackup(data);
                if(size>0) {
                    FileOutputStream out=null;
                    try { out=backup.startWrite(); out.write(data,0,size); backup.finishWrite(out); }
                    catch(IOException error) { if(out!=null) backup.failWrite(out); showStatus("Backup write failed"); }
                }
            }
            runOnUiThread(()->{
                worker=null;
                if(destroyed) { stop(); initialized=false; }
                else if(resumed && !running) startWorker();
            });
        }
    }
    private void showStatus(String s) { runOnUiThread(()->status.setText(s)); }
    @Override protected void onPause() {
        resumed=false; running=false; keys.set(0);
        if(worker!=null) worker.interrupt();
        super.onPause();
    }
    @Override protected void onDestroy() {
        destroyed=true; resumed=false; running=false;
        if(worker!=null) worker.interrupt();
        else if(initialized) { stop(); initialized=false; }
        super.onDestroy();
    }
}
