package dev.wie.ps4recomp;

import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import android.util.Log;
import android.view.MotionEvent;
import java.io.*;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.*;

/** Run only in the dedicated asset-free debug package. Never load fixture modules. */
public final class LauncherCheck extends Instrumentation {
    private String phase;
    private Context app;
    private UpdateStore store;
    private NativeUpdates updates;
    private File files;
    private StartupSession session;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        phase = args.getString("phase");
        start();
    }

    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }

    private File stage(int revision, boolean activate) throws Exception {
        byte[] raw = Files.readAllBytes(new File(files,"trial"+revision+".json").toPath());
        ReleaseFeed f = new ReleaseFeed(new String(raw,StandardCharsets.UTF_8),store.app);
        store.accept(f);
        File dir;
        try (InputStream in = new FileInputStream(new File(files,"test.zip"))) {
            dir = updates.stage(f,in,n -> {});
        }
        if (activate) updates.activate(f,dir);
        return dir;
    }

    private void saves() throws Exception {
        String slot = "SAVEDATA-OMI-SYS";
        SaveArchive saves = new SaveArchive(app.getExternalFilesDir(null));
        for (int value=1;value<=2;value++) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
                for (String name : new String[]{"PARMDAT.SAV","SYSFLAG.SAV","SYSDATA.SAV","sce_sys/param.bin"}) {
                    zip.putNextEntry(new ZipEntry(slot+"/"+name));
                    zip.write(name.endsWith("bin") ? new byte[1328] : new byte[]{(byte)value});
                }
            }
            check(saves.preview(new ByteArrayInputStream(bytes.toByteArray()))==1);
            saves.commit(false,true);
        }
        saves.commit(true,true);
        check(Files.readAllBytes(new File(saves.current,slot+"/PARMDAT.SAV").toPath())[0]==1);
        ByteArrayOutputStream exported = new ByteArrayOutputStream();
        saves.exportZip(exported,null);
        check(saves.preview(new ByteArrayInputStream(exported.toByteArray()))==1 && saves.conflicts==1);
        saves.discard();
    }

    // Exercise the app UID log reader and the main-thread badge using a synthetic sample.
    private void frameMeter() {
        android.widget.FrameLayout[] parent=new android.widget.FrameLayout[1];
        FrameMeter[] meter=new FrameMeter[1];
        runOnMainSync(()->{
            parent[0]=new android.widget.FrameLayout(app);
            meter[0]=new FrameMeter(parent[0],new android.os.Handler(app.getMainLooper()),store.prefs);
            meter[0].start();
        });
        try {
            for (int n=0; n<30; n++) {
                Log.i("M1C_TRACE","[PRESENT] flip=640 scene=1 mult=1 rate=0 frames=120 fps=42.6 interval_p95_ms=26.8 avg_ms acquire=1.0 ");
                android.os.SystemClock.sleep(100);
                if (store.prefs.getString("frameWindow","").contains("42.6 FPS")) break;
            }
            runOnMainSync(()->check("42.6 FPS".contentEquals(
                    ((android.widget.TextView)parent[0].getChildAt(0)).getText())));
        } finally { runOnMainSync(meter[0]::stop); }
    }

    private static void touch(TacticalInput input,long start,int action,float spread) {
        int count=(action==MotionEvent.ACTION_DOWN || action==MotionEvent.ACTION_UP)?1:2;
        MotionEvent.PointerProperties[] props=new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coords=new MotionEvent.PointerCoords[count];
        for (int i=0;i<count;i++) {
            props[i]=new MotionEvent.PointerProperties();
            props[i].id=i;
            props[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            coords[i]=new MotionEvent.PointerCoords();
            coords[i].x=600+(i==0?-1:1)*spread;
            coords[i].y=400;
        }
        MotionEvent e=MotionEvent.obtain(start,android.os.SystemClock.uptimeMillis(),action,count,props,
                coords,0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
        try { check(input.dispatch(e,true,false,2)); }
        finally { e.recycle(); }
    }

    private void pinch() throws Exception {
        for (int direction : new int[]{1,-1}) {
            java.util.concurrent.CountDownLatch released=new java.util.concurrent.CountDownLatch(1);
            java.util.List<Integer> events=new java.util.concurrent.CopyOnWriteArrayList<>();
            runOnMainSync(()->{
                TacticalInput input=new TacticalInput(new android.view.SurfaceView(app),
                        new android.os.Handler(app.getMainLooper()),(mask,down)->{
                            events.add(down ? mask : -mask);
                            if (!down) released.countDown();
                        },(x,y)->{},()->false);
                long t=android.os.SystemClock.uptimeMillis();
                touch(input,t,MotionEvent.ACTION_DOWN,200);
                int second=1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT;
                touch(input,t,MotionEvent.ACTION_POINTER_DOWN|second,200);
                touch(input,t,MotionEvent.ACTION_MOVE,200+direction*100);
                touch(input,t,MotionEvent.ACTION_POINTER_UP|second,200+direction*100);
                touch(input,t,MotionEvent.ACTION_UP,200);
            });
            check(released.await(2,java.util.concurrent.TimeUnit.SECONDS));
            int key=direction>0 ? VirtualPad.R2 : VirtualPad.L2;
            check(events.size()>=3 && events.get(events.size()-1)==-key);
            for (int i=0;i<events.size()-1;i++) check(events.get(i)==key);
        }
    }

    private void runPhase() throws Exception {
        app = getTargetContext();
        check("dev.wie.ps4recomp.launchertest".equals(app.getPackageName()));
        check("https://test.invalid/channel".equals(ReleaseFeed.CHANNEL));
        files = app.getFilesDir();
        session = new StartupSession(app);
        store = new UpdateStore(app);
        updates = new NativeUpdates(app);
        session.reconcile();
        store.prepare();
        updates.prepare();
        File signal = new File(files,"vk_driver_state.txt");
        File nativeRoot = new File(app.getNoBackupFilesDir(),"native-updates");
        switch (phase) {
            case "trial":
                pinch();
                frameMeter();
                saves();
                stage(7,true);
                check(updates.resolve(false,false).isFile());
                session.prepare(new StartupPolicy.Plan("system",true));
                check("1".equals(System.getenv("PS4RT_COMPAT")));
                check("0".equals(System.getenv("PS4RT_ASYNC_PRESENT")));
                Files.write(signal.toPath(),"track=system pending=0".getBytes(StandardCharsets.US_ASCII));
                break;
            case "confirm":
                check(!store.prefs.getBoolean("hotTrial",false) && "system".equals(session.value("stable")));
                check(updates.resolve(true,false).getParentFile().getName().equals("v16-7"));
                stage(8,true);
                session.prepare(new StartupPolicy.Plan("system",false));
                check(!"1".equals(System.getenv("PS4RT_COMPAT")));
                check(!signal.exists());
                session.vulkan("synthetic startup failure",true);
                break;
            case "rollback":
                check(updates.resolve(false,false).getParentFile().getName().equals("v16-7"));
                check(store.prefs.getInt("hotFailed",0)==8);
                check(stage(9,false).isDirectory());
                break;
            case "cleanup":
                check(Arrays.equals(nativeRoot.list(), new String[]{"v16-7"}));
                check(updates.resolve(true,false).isFile());
                break;
            default: throw new AssertionError("Unknown phase");
        }
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            runPhase();
            result.putString("result","PASS "+phase);
            finish(-1,result);
        } catch (Throwable t) {
            result.putString("failure", Log.getStackTraceString(t));
            finish(0,result);
        }
    }
}
