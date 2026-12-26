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
            meter[0]=new FrameMeter(parent[0],new android.os.Handler(app.getMainLooper()),store.prefs,null);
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

    // Exercise actual SurfaceTexture -> GL -> BufferQueue presentation and orientation.
    private void displayRelay() {
        for (int rate : new int[]{30,45,60}) {
            try (android.media.ImageReader sink=android.media.ImageReader.newInstance(
                    64,48,android.graphics.PixelFormat.RGBA_8888,4)) {
                try (DisplayRelay relay=DisplayRelay.open(sink.getSurface(),64,48,rate)) {
                    check(relay!=null);
                    int received=0;
                    long start=android.os.SystemClock.elapsedRealtime();
                    while (android.os.SystemClock.elapsedRealtime()-start<1650) {
                        android.graphics.Canvas frame=relay.input().lockCanvas(null);
                        frame.drawColor(android.graphics.Color.BLUE);
                        frame.clipRect(0,0,64,24);
                        frame.drawColor(android.graphics.Color.RED);
                        relay.input().unlockCanvasAndPost(frame);
                        android.os.SystemClock.sleep(6);
                        try (android.media.Image image=sink.acquireLatestImage()) {
                            if (image==null) continue;
                            android.media.Image.Plane plane=image.getPlanes()[0];
                            java.nio.ByteBuffer data=plane.getBuffer();
                            check((data.get(8*plane.getRowStride()+8)&255)>220);
                            check((data.get(36*plane.getRowStride()+10)&255)>220);
                            ++received;
                        }
                    }
                    long duration=android.os.SystemClock.elapsedRealtime()-start;
                    Log.i("LauncherCheck","cap="+rate+" received="+received+" ms="+duration+" sample="+relay.sample());
                    check(received>5 && received<=2+duration*rate/1000 && relay.sample().contains("FPS"));
                }
            }
        }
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

    private StartupActivity settings() {
        android.content.Intent intent = new android.content.Intent(app, StartupActivity.class)
                .setAction("dev.wie.ps4recomp.SETTINGS").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        return (StartupActivity)startActivitySync(intent);
    }

    private void finishLauncher(StartupActivity activity) throws Exception {
        runOnMainSync(activity::finish);
        check(activity.worker.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS));
        waitForIdleSync();
        check(activity.isDestroyed());
    }

    private void settingsTrial(boolean upgrade) throws Exception {
        // Only the disposable launchertest package reaches this fixture.
        android.content.SharedPreferences.Editor reset = store.prefs.edit().clear();
        if (upgrade) reset.putInt("hotCode",store.code-1).putInt("runtimeCode",store.code-1);
        check(reset.commit());
        StartupActivity activity = settings();
        try {
            stage(7,true);
            check(store.prefs.getInt("hotCode",0)==store.code && store.prefs.getInt("runtimeCode",0)==store.code);
            check(store.prefs.getBoolean("hotTrial",false) && updates.resolve(false,false).isFile());
        } finally { finishLauncher(activity); }
    }

    private void checkTrial() throws Exception {
        File slot = new File(app.getNoBackupFilesDir(),"native-updates/v"+store.code+"-7");
        check(store.prefs.getInt("hotCode",0)==store.code && store.prefs.getInt("runtimeCode",0)==store.code);
        check(store.prefs.getBoolean("hotTrial",false) && slot.isDirectory());
        check(slot.equals(updates.resolve(false,false).getParentFile()));
        check(slot.equals(updates.resolve(true,false).getParentFile()));
    }

    private File titleFixture(String mode) throws Exception {
        File root = GameLocation.current(app);
        for (String name : new String[]{"guest_image.bin","app0/archive/common.zpsarc",
                "app0/archive/battle.zpsarc","app0/movie/mv_archive.slim.cpk"}) {
            File part = new File(root,name);
            Files.createDirectories(part.getParentFile().toPath());
            Files.write(part.toPath(),new byte[]{1});
        }
        File sfo = new File(root,"app0/sce_sys/param.sfo");
        Files.createDirectories(sfo.getParentFile().toPath());
        byte[] title = Files.readAllBytes(new File(files,"title.sfo").toPath());
        Files.write(sfo.toPath(),title);
        check(GameArchive.ready(root));
        if (mode.equals("missing")) Files.delete(sfo.toPath());
        if (mode.equals("mismatch")) {
            int id = new String(title,StandardCharsets.ISO_8859_1).indexOf("CUSA04712");
            check(id>=0);
            title[id+8]='3';
            Files.write(sfo.toPath(),title);
        }
        return root;
    }

    private void lostTitle() throws Exception {
        check(store.prefs.edit().putBoolean("mediaRoot",phase.equals("mismatch"))
                .putString("probe","Synthetic|13b5|1|99|4206592|4206592|1|1|1|1|37")
                .putString("stable","system").putBoolean("automatic",false).commit());
        File root = titleFixture(phase);
        check(!GameArchive.ready(root));
        StartupPolicy.Plan cached = session.auto(new StartupPolicy(session.value("probe"),false));
        check(cached!=null && "system".equals(cached.driver));
        try {
            session.prepare(cached);
            throw new AssertionError("Accepted a cached plan with "+phase+" title metadata");
        } catch (IOException expected) {
            check(!StartupSession.running && !store.prefs.getBoolean("pending",false));
        }
        // Trigger Android's real cold Activity entry. Missing files must redirect before SDL.
        ActivityMonitor monitor = addMonitor(StartupActivity.class.getName(),null,false);
        try {
            app.startActivity(new android.content.Intent(app,MainActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            StartupActivity launcher = (StartupActivity)monitor.waitForActivityWithTimeout(6000);
            check(launcher!=null);
            waitForIdleSync();
            check(!StartupSession.running && !store.prefs.getBoolean("pending",false));
            java.lang.reflect.Field created = org.libsdl.app.SDLActivity.class.getDeclaredField("mActivityCreated");
            created.setAccessible(true);
            check(!created.getBoolean(null));
            finishLauncher(launcher);
        } finally { removeMonitor(monitor); }
    }

    private static android.widget.Button findButton(android.view.View view, String label) {
        if (view instanceof android.widget.Button && label.contentEquals(((android.widget.Button)view).getText()))
            return (android.widget.Button)view;
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup)view;
            for (int n=0; n<group.getChildCount(); n++) {
                android.widget.Button found = findButton(group.getChildAt(n),label);
                if (found!=null) return found;
            }
        }
        return null;
    }

    private void cancelPreview() throws Exception {
        File root = app.getExternalFilesDir(null);
        StartupActivity activity = settings();
        SaveArchive candidate = new SaveArchive(root);
        byte[] zip = Files.readAllBytes(new File(files,"save.zip").toPath());
        check(candidate.preview(new ByteArrayInputStream(zip))==1);
        // Inject the file-picker result at the preview boundary, then use real UI callbacks.
        java.lang.reflect.Field owner = PlayerTools.class.getDeclaredField("pending");
        owner.setAccessible(true);
        SavePreview preview = (SavePreview)owner.get(activity.tools);
        preview.offer(candidate);
        java.lang.reflect.Method show = PlayerTools.class.getDeclaredMethod("preview");
        show.setAccessible(true);
        java.lang.reflect.Field busy = PlayerTools.class.getDeclaredField("transferring");
        busy.setAccessible(true);
        runOnMainSync(() -> {
            try {
                show.invoke(activity.tools);
                busy.setBoolean(null,phase.startsWith("busy"));
                if (phase.endsWith("Cancel")) check(findButton(activity.column,"取消").performClick());
                if (phase.endsWith("Back")) activity.onBackPressed();
            } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
        });
        busy.setBoolean(null,false);
        if (phase.equals("busyCancel")) check(preview.get()==candidate);
        finishLauncher(activity);
        check(preview.get()==null);
        SaveArchive.recover(root);
        File[] leftovers = root.listFiles(f->f.getName().startsWith(".moon-transfer-"));
        if (leftovers==null || leftovers.length!=0) throw new AssertionError("Leaked preview after "+phase);
        check(!new File(candidate.current,"SAVEDATA-OMI-SYS").exists());
    }

    private static final String ADRENO_850 =
            "Adreno (TM) 850|5143|44051431|2151133193|4210688|4211039|1|1|1|1|37";

    private void exit23() throws Exception {
        check(store.prefs.edit().clear().commit());
        session.identify(ADRENO_850);
        store.prepare();
        session.prepare(new StartupPolicy.Plan("system",false));
        Files.write(new File(files,"vk_driver_state.txt").toPath(),
                "track=system pending=1".getBytes(StandardCharsets.US_ASCII));
        check(!StartupSession.sample(store.prefs,new File(files,"vk_driver_state.txt")));
        session.stage("渲染器就绪，等待稳定显示");
        Log.e("PS4RT_GPU","[Render.Vulkan] vk_pipeline.cpp:117 Create: ErrorFormatNotSupported /private/fixture");
        Log.println(Log.ASSERT,"PS4RT_GPU","[Debug] vk_pipeline.cpp:118 Create: Assertion Failed! /private/fixture");
        // Reproduce the exit classification, not a real hardware driver assertion.
        Thread.sleep(50);
        System.exit(23);
    }

    private void afterExit23() throws Exception {
        session.reconcile();
        String summary = session.value("exit");
        if (!summary.endsWith("exit=1 status=23")) throw new AssertionError(summary);
        check(session.failures()==1 && !store.prefs.getBoolean("pending",true));
        session.reconcile();
        check(session.failures()==1);
        String evidence = session.crashFrames();
        if (!evidence.contains("vk_pipeline.cpp:118") || !evidence.contains("ErrorFormatNotSupported")
                || evidence.contains("fixture")) throw new AssertionError("Missing or unsafe GPU evidence: "+evidence);
        StartupPolicy gpu = new StartupPolicy(ADRENO_850,true);
        StartupPolicy.Plan plan = session.auto(gpu);
        check(plan!=null && plan.gpuRecovery && plan.safe && plan.driver.equals("system"));
        check(store.prefs.edit().putInt("failures",7).commit());
        check(session.auto(gpu)==null && session.repair(gpu).gpuRecovery);
        check(session.report(gpu.details,"").contains("退出码 23"));

        // Exercise the actual recovery action up to the foreground gate. The
        // asset-free test must not start the SDL activity with fixture data.
        StartupActivity activity = settings();
        try {
            runOnMainSync(() -> {
                try {
                    java.lang.reflect.Field probe = StartupActivity.class.getDeclaredField("gpu");
                    probe.setAccessible(true);
                    probe.set(activity,gpu);
                    java.lang.reflect.Method show = StartupActivity.class.getDeclaredMethod("show",String.class);
                    show.setAccessible(true);
                    show.invoke(activity,"");
                    java.lang.reflect.Field active = StartupActivity.class.getDeclaredField("foreground");
                    active.setAccessible(true);
                    active.setBoolean(activity,false);
                    check(findButton(activity.column,"GPU 恢复启动 · 系统 Vulkan").performClick());
                    java.lang.reflect.Field deferred = StartupActivity.class.getDeclaredField("deferred");
                    deferred.setAccessible(true);
                    StartupPolicy.Plan action = (StartupPolicy.Plan)deferred.get(activity);
                    check(action!=null && action.gpuRecovery && action.driver.equals("system"));
                    deferred.set(activity,null);
                } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            });
        } finally { finishLauncher(activity); }

        // Upgrade from the old formatted report, with no structured exit flag.
        check(store.prefs.edit().remove("gpuExit").remove("selfExitAt").putInt("runtimeCode",15)
                .putInt("renderMode",1).putInt("presentLimit",45).commit());
        store.prepare();
        check(session.gpuExit() && session.auto(gpu).gpuRecovery);
        check(session.crashFrames().contains("未获取到"));
        check(store.prefs.edit().putString("exit",summary.replace("status=23","status=1")).commit());
        check(!session.gpuExit() && !session.auto(gpu).gpuRecovery);
        check(store.prefs.edit().putString("exit",summary).commit());
        plan = session.auto(gpu);
        session.prepare(plan);
        check("1".equals(System.getenv("PS4RT_NO_MSAA")) && "1".equals(System.getenv("PS4RT_FRAMES_AHEAD")));
        check("0".equals(System.getenv("PS4RT_PARTIAL_HEIGHT_VIEWS")));
        check("0".equals(System.getenv("PS4RT_PIPELINE_CACHE")));
        check("0".equals(System.getenv("PS4RT_ASYNC_PRESENT")));
        check("0".equals(System.getenv("PS4_USE_TURNIP")));
        check(System.getenv("PS4RT_RENDER_SCALE")==null && System.getenv("PS4RT_ENGINE_FPS")==null);
        check(System.getenv("PS4RT_GPU_USER_DIR").endsWith("/recovery_system/"));
        check(StartupSession.relayFps==0 && store.prefs.getInt("presentLimit",0)==45);
        check(store.prefs.getInt("renderMode",0)==1 && !session.gpuExit());
        File signal = new File(files,"vk_driver_state.txt");
        Files.write(signal.toPath(),"track=system pending=0".getBytes(StandardCharsets.US_ASCII));
        check(StartupSession.sample(store.prefs,signal) && session.auto(gpu).gpuRecovery);
        check(session.failures()==0 && session.value("stable").equals("system"));
        session.identify(ADRENO_850.replace("850","840"));
        check(!session.auto(gpu).gpuRecovery);
    }

    private void runPhase() throws Exception {
        app = getTargetContext();
        check("dev.wie.ps4recomp.launchertest".equals(app.getPackageName()));
        check("https://test.invalid/channel".equals(ReleaseFeed.CHANNEL));
        files = app.getFilesDir();
        session = new StartupSession(app);
        store = new UpdateStore(app);
        updates = new NativeUpdates(app);
        switch (phase) {
            case "exit23": exit23(); return;
            case "afterExit23": afterExit23(); return;
            case "files": case "media":
                check(GameLocation.media(app)==phase.equals("media"));
                File root = GameLocation.current(app);
                if (!GameArchive.ready(root)) throw new AssertionError("Unreadable debug data: "+root);
                check(Arrays.equals(Files.readAllBytes(new File(root,"guest_image.bin").toPath()),
                        phase.getBytes(StandardCharsets.US_ASCII)));
                for (String name : new String[]{"archive/common.zpsarc","archive/battle.zpsarc","movie/mv_archive.slim.cpk"})
                    check(Arrays.equals(Files.readAllBytes(new File(root,"app0/"+name).toPath()),
                            "fixture".getBytes(StandardCharsets.US_ASCII)));
                check(!new File(root,"app0/guest_image.bin").exists());
                // The location picker creates the media directory before saving the preference.
                if (phase.equals("files")) check(GameLocation.shared(app)!=null);
                check(store.prefs.edit().putBoolean("mediaRoot",phase.equals("files")).commit());
                return;
            case "missing": case "mismatch": lostTitle(); return;
            case "busyCancel": case "busyBack": case "idleCancel": case "idleBack": case "destroy":
                cancelPreview(); return;
            case "fresh": case "upgrade": settingsTrial(phase.equals("upgrade")); return;
        }
        session.reconcile();
        store.prepare();
        updates.prepare();
        File signal = new File(files,"vk_driver_state.txt");
        File nativeRoot = new File(app.getNoBackupFilesDir(),"native-updates");
        switch (phase) {
            case "relaunch": checkTrial(); break;
            case "trial":
                checkTrial();
                titleFixture("valid");
                displayRelay();
                pinch();
                frameMeter();
                saves();
                check(session.prefs.edit().putInt("presentLimit",45).putInt("renderMode",1).commit());
                session.prepare(new StartupPolicy.Plan("system",true));
                check(StartupSession.relayFps==0 && System.getenv("PS4RT_FRAMES_AHEAD")==null);
                check("1".equals(System.getenv("PS4RT_COMPAT")));
                check("0".equals(System.getenv("PS4RT_ASYNC_PRESENT")));
                Files.write(signal.toPath(),"track=system pending=0".getBytes(StandardCharsets.US_ASCII));
                break;
            case "confirm":
                check(!store.prefs.getBoolean("hotTrial",false) && "system".equals(session.value("stable")));
                check(updates.resolve(true,false).getParentFile().getName().equals("v18-7"));
                stage(8,true);
                session.prepare(new StartupPolicy.Plan("system",false));
                check(!"1".equals(System.getenv("PS4RT_COMPAT")));
                check(StartupSession.relayFps==45 && "3".equals(System.getenv("PS4RT_FRAMES_AHEAD")));
                check("1".equals(System.getenv("PS4RT_ASYNC_PRESENT")));
                check(System.getenv("PS4RT_ENGINE_FPS")==null && System.getenv("PS4RT_PRESENT_LIMIT")==null);
                check(!signal.exists());
                session.vulkan("synthetic startup failure",true);
                break;
            case "rollback":
                check(updates.resolve(false,false).getParentFile().getName().equals("v18-7"));
                check(store.prefs.getInt("hotFailed",0)==8);
                check(stage(9,false).isDirectory());
                break;
            case "cleanup":
                check(Arrays.equals(nativeRoot.list(), new String[]{"v18-7"}));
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
