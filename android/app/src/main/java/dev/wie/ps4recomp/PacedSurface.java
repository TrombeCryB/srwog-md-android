package dev.wie.ps4recomp;

import android.content.Context;
import android.graphics.Rect;
import android.view.Surface;
import android.view.SurfaceHolder;
import org.libsdl.app.SDLSurface;

/** Keep the original SDL surface for input and overlays. Only the native producer is redirected. */
final class PacedSurface extends SDLSurface {
    private final StartupSession session;
    private final int rate;
    private volatile DisplayRelay relay;

    PacedSurface(Context context, StartupSession session, int rate) {
        super(context);
        this.session = session;
        this.rate = rate;
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        Rect r = holder.getSurfaceFrame();
        relay = DisplayRelay.open(holder.getSurface(),Math.max(1,r.width()),Math.max(1,r.height()),rate);
        session.prefs.edit().putString("presentation", relay == null ?
                "显示限帧初始化失败，已恢复直出" : "显示上限 " + rate + " FPS").apply();
        super.surfaceCreated(holder);
    }

    @Override public Surface getNativeSurface() {
        DisplayRelay active = relay;
        return active == null ? super.getNativeSurface() : active.input();
    }

    @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height) {
        if (relay != null && width>0 && height>0) relay.resize(width,height);
        super.surfaceChanged(holder,format,width,height);
    }

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        try { super.surfaceDestroyed(holder); }
        finally {
            DisplayRelay previous = relay;
            relay = null;
            if (previous != null) previous.close();
        }
    }

    String output() {
        DisplayRelay active = relay;
        return active == null ? "直出" : active.sample();
    }
}
