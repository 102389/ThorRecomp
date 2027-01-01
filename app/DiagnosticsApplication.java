package org.thorrecomp.gba;

public final class DiagnosticsApplication extends android.app.Application {
    @Override public void onCreate() {
        super.onCreate();
        CrashDiagnostics.install(this);
    }
}
