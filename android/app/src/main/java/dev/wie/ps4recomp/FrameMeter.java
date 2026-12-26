package dev.wie.ps4recomp;

import android.content.SharedPreferences;
import android.os.Handler;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.io.*;

/** One optional reader for our PID and renderer tag. Never retain raw log lines. */
final class FrameMeter {
    private final TextView badge;
    private final SharedPreferences prefs;
    private final Handler ui;
    private volatile Process reader;
    private volatile int epoch;
    private final Runnable stale;

    private final PacedSurface paced;

    FrameMeter(FrameLayout parent, Handler handler, SharedPreferences settings, PacedSurface paced) {
        this.paced = paced;
        prefs = settings;
        ui = handler;
        badge = new TextView(parent.getContext());
        badge.setTextSize(13);
        badge.setTextColor(0xff81e4f4);
        badge.setBackgroundColor(0xb0091625);
        int pad = Math.round(5 * parent.getResources().getDisplayMetrics().density);
        badge.setPadding(pad*2, pad, pad*2, pad);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2,-2, Gravity.TOP | Gravity.START);
        lp.setMargins(pad*2,pad,0,0);
        parent.addView(badge, lp);
        stale = () -> badge.setText("FPS 暂无采样");
    }

    void start() {
        stop();
        int token = epoch;
        badge.setText("FPS 采样中");
        ui.postDelayed(stale,15000);
        new Thread(() -> {
            Process p = null;
            try {
                p = new ProcessBuilder("/system/bin/logcat", "-b", "main", "-T", "1", "-v", "raw",
                        "--pid=" + android.os.Process.myPid(), "-s", "M1C_TRACE:I").start();
                synchronized (this) {
                    if (token != epoch) return;
                    reader = p;
                }
                try (BufferedReader input = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String line;
                    while (epoch == token && (line = input.readLine()) != null) {
                        String[] stats = FrameStats.parse(line);
                        if (stats == null) continue;
                        ui.post(() -> {
                            if (token != epoch) return;
                            String output = paced == null ? "" : " · 送显 " + paced.output();
                            badge.setText((paced == null ? "" : "渲染 ") + stats[0] + output);
                            prefs.edit().putString("frameWindow", stats[1] + output).apply();
                            ui.removeCallbacks(stale);
                            ui.postDelayed(stale, 15000);
                        });
                    }
                }
            } catch (IOException | SecurityException ignored) {
                // A restricted device must not report display refresh as game FPS.
            } finally {
                if (p != null) p.destroy();
                ui.post(() -> { if (token == epoch) { ui.removeCallbacks(stale); badge.setText("FPS 不可用"); } });
            }
        }, "GameFrameMeter").start();
    }

    synchronized void stop() {
        ++epoch;
        ui.removeCallbacks(stale);
        if (reader != null) reader.destroy();
        reader = null;
    }
}
