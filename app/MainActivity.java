package org.thorrecomp.dev;

import android.app.Activity;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.Gravity;

// Temporary device test harness. No external inputs or storage.
public final class MainActivity extends Activity {
    private static native int smoke();

    private void line(LinearLayout panel, String label, int size, int color) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        view.setPadding(0, 12, 0, 12);
        panel.addView(view);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout panel = new LinearLayout(this);
        panel.setBackgroundColor(0xff0b1522);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        line(panel, "THORRECOMP   /   ARM64 DEV", 14, 0xff91b8ec);
        line(panel, "GBA instruction test", 26, 0xfff4f8ff);
        try {
            System.loadLibrary("thor");
            int actual = smoke();
            line(panel, (actual == 42 ? "PASS" : "FAIL") + "   ·   r0 = " + actual,
                22, actual == 42 ? 0xff66e2b9 : 0xffff9487);
        } catch (UnsatisfiedLinkError error) {
            line(panel, "FAIL   ·   JNI unavailable", 20, 0xffff9487);
        }
        line(panel, "MOV + ADD   /   Expected 42\nSynthetic fixture only", 15, 0xffc1ccdb);
        setContentView(panel);
    }
}
