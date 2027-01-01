package org.thorrecomp.gba;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.util.AtomicFile;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

public final class ImportActivity extends Activity {
    private static final int PICK = 41, EXPORT = 42, RECEIPT = 43, DIAGNOSTICS = 44;
    private static final int BG=0xff0b111b, PANEL=0xff162131, WHITE=0xfff1f5f9, MUTED=0xffa5b4c5, BLUE=0xff7dd3fc;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private byte[] program;
    private String hash, expectedSigner, name;
    private AtomicFile stored;
    private TextView details, status, step;
    private Button select, prepare, receipt, launch, clear;
    private boolean busy, closed;
    private boolean authorized, localEngine;
    private Button compileLocal, playLocal, sample;
    private String readyJob;
    private int dp(int v) { return Math.round(v*getResources().getDisplayMetrics().density); }
    private TextView text(String s, int size, int color) {
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setPadding(0,dp(6),0,dp(6)); return t;
    }
    private Button button(String value, Runnable action) {
        Button b=new Button(this); b.setText(value); b.setAllCaps(false); b.setOnClickListener(v->action.run()); return b;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try { getPackageManager().getServiceInfo(new ComponentName(this,CompileService.class),0); localEngine=true; }
        catch(PackageManager.NameNotFoundException ignored) {}
        stored=new AtomicFile(new File(getFilesDir(),"selected-homebrew.bin"));
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setPadding(dp(20),dp(16),dp(20),dp(20));
        col.addView(text("THORRECOMP / GBA",13,BLUE));
        col.addView(text("Homebrew library",26,WHITE));
        col.addView(text(localEngine?"Import → recompile locally → play":"Import → prepare request → build on computer → install → launch",14,MUTED));
        LinearLayout box=new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setBackgroundColor(PANEL);
        box.setPadding(dp(14),dp(10),dp(14),dp(10)); col.addView(box);
        details=text("No program selected",17,WHITE); box.addView(details);
        step=text("Awaiting import",14,BLUE); box.addView(step);
        CheckBox agree=new CheckBox(this); agree.setTextColor(WHITE); agree.setText("This is my original or expressly authorized trusted homebrew.");
        agree.setOnCheckedChangeListener((v,checked)->{authorized=checked; refresh();}); col.addView(agree);
        select=button("Import GBA / BIN file",()->pick(PICK,"application/octet-stream")); col.addView(select);
        if(localEngine) {
            sample=button("Use built-in test homebrew",this::importSample);col.addView(sample);
            compileLocal=button("Recompile on this device (experimental)",this::compileOnDevice); col.addView(compileLocal);
            playLocal=button("Play verified local build",()->{
                if(readyJob!=null && authorized)startActivity(new Intent(this,GbaActivity.class).putExtra("local_job",readyJob).putExtra("local_sha",hash));
            });col.addView(playLocal);
            col.addView(text("Local pilot: trusted homebrew ≤64 KiB. Desktop export remains available if compilation fails.",14,MUTED));
            col.addView(text("Uses JRickey/gba-recomp (MIT OR Apache-2.0) and TinyCC (LGPL 2.1). License texts are in APK assets/notices; complete source and rebuild instructions accompany the release. You may modify and rebuild the app and debug those modifications.",12,MUTED));
        }
        prepare=button("Prepare recompilation request",()->{
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE,"ThorRecomp-"+hash.substring(0,12)+".zip");
            startActivityForResult(i,EXPORT);
        }); col.addView(prepare);
        if(!localEngine) col.addView(text("Export a request, build it on a computer, then install the resulting APK.",14,MUTED));
        receipt=button("Import build receipt",()->pick(RECEIPT,"application/json")); col.addView(receipt);
        launch=button("Verify and launch installed homebrew",this::launchPrepared); col.addView(launch);
        clear=button("Remove selected program",this::clearSelected); col.addView(clear);
        col.addView(button("View crash diagnostics",()->io.submit(()->{
            try {
                CrashDiagnostics.collect(this);
                String report=CrashDiagnostics.recent(this);
                runOnUiThread(()->{if(!closed)new android.app.AlertDialog.Builder(this)
                    .setTitle("Crash diagnostics").setMessage(report)
                    .setPositiveButton("Close",null)
                    .setNegativeButton("Export text file",(d,w)->{
                        Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("text/plain").putExtra(Intent.EXTRA_TITLE,"ThorRecomp-diagnostics.txt");
                        startActivityForResult(save,DIAGNOSTICS);
                    })
                    .setNeutralButton("Copy report",(d,w)->{
                        android.content.ClipboardManager clipboard=getSystemService(android.content.ClipboardManager.class);
                        if(clipboard!=null)clipboard.setPrimaryClip(android.content.ClipData.newPlainText("ThorRecomp diagnostics",report));
                    }).show();});
            } catch(Exception e){runOnUiThread(()->{if(!closed)status.setText("Diagnostics unavailable");});}
        })));
        io.submit(()->{try{CrashDiagnostics.collect(this);}catch(RuntimeException ignored){}});
        col.addView(button("Run bundled runtime diagnostic",()->startActivity(new Intent(this,GbaActivity.class))));
        status=text("",14,BLUE); col.addView(status);
        scroll.addView(col); setContentView(scroll);
        restore();
    }
    private void refresh() {
        if(select==null) return;
        boolean loaded=program!=null;
        select.setEnabled(!busy && authorized);
        if(sample!=null)sample.setEnabled(!busy && authorized);
        prepare.setEnabled(!busy && authorized && loaded);
        if(compileLocal!=null)compileLocal.setEnabled(!busy && authorized && loaded && program.length<=65536);
        if(playLocal!=null)playLocal.setEnabled(!busy && authorized && loaded && readyJob!=null);
        receipt.setEnabled(!busy && loaded);
        launch.setEnabled(!busy && loaded && expectedSigner!=null);
        clear.setEnabled(!busy && loaded);
        details.setText(loaded ? (name==null?"Selected homebrew":name)+"\n"+program.length+" bytes · SHA-256 "+hash.substring(0,12)+"…" : "No program selected");
        step.setText(busy?"Working…":!loaded?"Awaiting import":readyJob!=null?"Local build verified":expectedSigner==null?(localEngine?"Imported · ready to compile":"Imported · desktop build required"):"Build receipt matched · installation not yet verified");
    }
    private void pick(int request,String mime) {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{mime,"application/octet-stream","*/*"});
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(i,request);
    }
    private void setBusy(boolean value) { busy=value; refresh(); }
    private void done(Runnable action) { runOnUiThread(()->{ if(!closed){setBusy(false); action.run(); refresh();} }); }
    private void fail(Exception e) { CrashDiagnostics.event(this,"manager",CrashDiagnostics.stack(e)); done(()->status.setText("Error: "+(e.getMessage()==null?"operation could not be completed":e.getMessage()))); }
    private String displayName(Uri uri) {
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(c!=null && c.moveToFirst()) { String s=c.getString(0); if(s!=null) return s.replaceAll("[\\p{Cntrl}]","").substring(0,Math.min(s.replaceAll("[\\p{Cntrl}]","").length(),80)); }
        } catch(Exception ignored) {}
        return "Local homebrew";
    }
    private void persist(byte[] data) throws IOException {
        FileOutputStream out=null;
        try { out=stored.startWrite(); out.write(data); stored.finishWrite(out); }
        catch(IOException e) { if(out!=null) stored.failWrite(out); throw e; }
    }
    private void restore() {
        setBusy(true);
        io.submit(()->{
            try {
                if(!stored.getBaseFile().exists()) { done(()->{}); return; }
                byte[] data;
                try(InputStream in=stored.openRead()){ data=HomebrewRequest.readBounded(in,HomebrewRequest.MAX_BYTES); }
                HomebrewRequest.validate(data); String sha=HomebrewRequest.hash(data);
                String saved=getPreferences(MODE_PRIVATE).getString("sha","");
                String label=getPreferences(MODE_PRIVATE).getString("name","Selected homebrew");
                String signer=getPreferences(MODE_PRIVATE).getString("signer","");
                done(()->{program=data;hash=sha;name=label;expectedSigner=sha.equals(saved)&&signer.matches("[0-9a-f]{64}")?signer:null;});
            } catch(Exception e){ fail(e); }
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent intent) {
        super.onActivityResult(request,result,intent);
        if(result!=RESULT_OK || intent==null || intent.getData()==null) return;
        if(request==DIAGNOSTICS) {
            Uri dest=intent.getData();
            io.submit(()->{
                try {
                    CrashDiagnostics.collect(this);
                    String report=CrashDiagnostics.recent(this,20*DiagnosticStore.REPORT_LIMIT+4096);
                    try(OutputStream out=getContentResolver().openOutputStream(dest,"wt")) {
                        if(out==null)throw new IOException("No output stream");
                        out.write(report.getBytes(StandardCharsets.UTF_8));
                    }
                    runOnUiThread(()->{if(!closed)status.setText("Diagnostics exported. Review before sharing.");});
                } catch(Exception e){runOnUiThread(()->{if(!closed)status.setText("Diagnostics export failed");});}
            });
            return;
        }
        if(busy)return;
        Uri uri=intent.getData();
        if(request==PICK && authorized) {
            setBusy(true);
            io.submit(()->{
                try {
                    byte[] data;
                    try(InputStream in=getContentResolver().openInputStream(uri)) { data=HomebrewRequest.readBounded(in,HomebrewRequest.MAX_BYTES); }
                    HomebrewRequest.validate(data);
                    String sha=HomebrewRequest.hash(data), label=displayName(uri);
                    persist(data);
                    getPreferences(MODE_PRIVATE).edit().putString("sha",sha).putString("name",label).remove("signer").commit();
                    done(()->{program=data;hash=sha;name=label;expectedSigner=null;readyJob=null;status.setText("Imported privately. Choose a recompilation method.");});
                } catch(Exception e) { fail(e); }
            });
        } else if(request==EXPORT && program!=null && authorized) {
            byte[] selected=program; setBusy(true);
            io.submit(()->{
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")) {
                    if(out==null) throw new IOException("Could not open output file");
                    HomebrewRequest.export(selected,out);
                    done(()->status.setText("Request exported. Transfer it to your computer and run the desktop builder."));
                } catch(Exception e){fail(e);}
            });
        } else if(request==RECEIPT && hash!=null) {
            String wanted=hash; setBusy(true);
            io.submit(()->{
                try {
                    byte[] bytes;
                    try(InputStream in=getContentResolver().openInputStream(uri)) { bytes=HomebrewRequest.readBounded(in,16384); }
                    JSONObject j=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
                    String signer=j.getString("signer_sha256");
                    if(j.getInt("schema")!=1 || !j.getString("backend").equals("gba") || !j.getString("sha256").equals(wanted)
                        || !j.getString("revision").equals(HomebrewRequest.REVISION)
                        || !j.getString("target").equals("android-33-arm64-v8a")
                        || !j.getString("package").equals(HomebrewRequest.packageId(wanted))
                        || !signer.matches("[0-9a-f]{64}") || !j.getString("apk_sha256").matches("[0-9a-f]{64}"))
                        throw new IOException("Receipt does not match this program and backend");
                    getPreferences(MODE_PRIVATE).edit().putString("sha",wanted).putString("signer",signer).commit();
                    done(()->{expectedSigner=signer;status.setText("Receipt matched. Install the APK from your own computer, then verify and launch.");});
                } catch(Exception e){fail(e);}
            });
        }
    }
    private void clearSelected() {
        readyJob=null; stored.delete(); getPreferences(MODE_PRIVATE).edit().clear().apply(); program=null;hash=null;name=null;expectedSigner=null;
        status.setText("Selection removed. Exported files and separately installed APKs are unchanged."); refresh();
    }
    private void importSample() {
        if(!localEngine||busy||!authorized)return;
        setBusy(true);
        io.submit(()->{
            try {
                byte[] data;
                try(InputStream in=getAssets().open("compiler/palette.bin")){data=HomebrewRequest.readBounded(in,65536);}
                HomebrewRequest.validate(data);
                String sha=HomebrewRequest.hash(data);
                persist(data);
                getPreferences(MODE_PRIVATE).edit().putString("sha",sha).putString("name","Original palette test").remove("signer").commit();
                done(()->{program=data;hash=sha;name="Original palette test";expectedSigner=null;readyJob=null;status.setText("Built-in test loaded. Recompile on this device.");});
            } catch(Exception e){fail(e);}
        });
    }
    private void compileOnDevice() {
        if(!localEngine||!authorized||program==null||busy||program.length>65536)return;
        final String job=java.util.UUID.randomUUID().toString().replace("-","");
        final String sha=hash;
        final byte[] input=program;
        readyJob=null;
        setBusy(true);status.setText("Compiling with upstream GBA + TinyCC…");
        try {
            File dir=CompileService.jobDirectory(this,job);
            if(!dir.mkdir())throw new IOException("Job directory unavailable");
            try(FileOutputStream out=new FileOutputStream(new File(dir,"program.bin"))){out.write(input);}
            android.os.Handler h=new android.os.Handler(android.os.Looper.getMainLooper());
            final boolean[] completed={false};
            android.os.ResultReceiver receiver=new android.os.ResultReceiver(h){
                @Override protected void onReceiveResult(int code,Bundle result){
                    if(completed[0]||closed)return;
                    completed[0]=true;
                    readyJob=code==1&&sha.equals(hash)?job:null;
                    status.setText(result.getString("message","Compiler returned no diagnostics"));setBusy(false);
                }
            };
            startService(new Intent(this,CompileService.class).putExtra("job",job).putExtra("sha",sha).putExtra("result",receiver));
            h.postDelayed(()->{
                if(!completed[0]&&!closed){completed[0]=true;CrashDiagnostics.event(this,"manager","Compiler response timeout; job="+job); status.setText("Compiler worker stopped or failed; no output approved.");setBusy(false);}
            },CompileService.TIMEOUT_MS+3000);
        } catch(Exception e){fail(e);}
    }
    private void launchPrepared() {
        if(hash==null || expectedSigner==null) return;
        try {
            String pkg=HomebrewRequest.packageId(hash);
            PackageInfo info=getPackageManager().getPackageInfo(pkg,PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES));
            android.content.pm.Signature[] signatures=info.signingInfo==null?null:info.signingInfo.getApkContentsSigners();
            if(signatures==null || signatures.length!=1 || !HomebrewRequest.hash(signatures[0].toByteArray()).equals(expectedSigner))
                throw new IOException("Installed APK signer does not match your receipt");
            try (InputStream in=getPackageManager().getResourcesForApplication(pkg).getAssets().open("program.sha256")) {
                String actual=new String(HomebrewRequest.readBounded(in,128),StandardCharsets.US_ASCII).trim();
                if(!actual.equals(hash)) throw new IOException("Installed program hash does not match");
            }
            Intent i=new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(pkg,"org.thorrecomp.gba.GbaActivity"));
            startActivity(i);
            status.setText("Matching package, signer and program hash. Launch requested.");
        } catch(PackageManager.NameNotFoundException e) { status.setText("Prepared APK is not installed or visible. Install your matching local build first."); }
        catch(Exception e){status.setText("Launch blocked: "+e.getMessage());}
    }
    @Override protected void onDestroy(){closed=true;io.shutdownNow();super.onDestroy();}
}
