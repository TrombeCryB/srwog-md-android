package dev.wie.ps4recomp;

import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import android.util.Log;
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
                check(updates.resolve(true,false).getParentFile().getName().equals("v15-7"));
                stage(8,true);
                session.prepare(new StartupPolicy.Plan("system",false));
                check(!"1".equals(System.getenv("PS4RT_COMPAT")));
                check(!signal.exists());
                session.vulkan("synthetic startup failure",true);
                break;
            case "rollback":
                check(updates.resolve(false,false).getParentFile().getName().equals("v15-7"));
                check(store.prefs.getInt("hotFailed",0)==8);
                check(stage(9,false).isDirectory());
                break;
            case "cleanup":
                check(Arrays.equals(nativeRoot.list(), new String[]{"v15-7"}));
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
