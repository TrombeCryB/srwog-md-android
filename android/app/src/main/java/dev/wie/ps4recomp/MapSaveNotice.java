package dev.wie.ps4recomp;

import android.content.Context;
import android.os.Handler;
import android.widget.Toast;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.*;

/** Observe actual writes from existing runtimes, never a tap on the save menu. */
final class MapSaveNotice {
    private final Context app;
    private final Handler ui;
    private final File root;
    private ScheduledExecutorService worker;
    private volatile int generation;

    MapSaveNotice(Context context, Handler handler) {
        app=context.getApplicationContext();
        ui=handler;
        root=context.getExternalFilesDir(null);
    }

    static File slot(File root) throws IOException {
        return new File(new SaveArchive(root).current,"SAVEDATA-OMI-SYS");
    }
    static long stamp(File dir) throws IOException {
        File map=new File(dir,"MAPDATA.SAV");
        if (!map.isFile() || map.length()<8 || Files.isSymbolicLink(dir.toPath())
                || Files.isSymbolicLink(map.toPath()) || !SaveArchive.valid(dir)) return 0;
        try (DataInputStream in=new DataInputStream(new FileInputStream(map))) {
            in.readInt();
            if (in.readInt()!=0x4d415043) return 0;
        }
        return Files.getLastModifiedTime(map.toPath()).to(TimeUnit.NANOSECONDS);
    }
    void start() {
        stop();
        final int token=generation;
        if (root==null) return;
        worker=Executors.newSingleThreadScheduledExecutor();
        worker.scheduleWithFixedDelay(new Runnable() {
            File dir;
            long observed=-1, pending;
            public void run() {
                try {
                    if (dir==null) dir=slot(root);
                    File map=new File(dir,"MAPDATA.SAV");
                    long stamp=map.isFile()?Files.getLastModifiedTime(map.toPath()).to(TimeUnit.NANOSECONDS):0;
                    if (observed<0) observed=stamp;
                    if (stamp==0 || stamp==observed) { pending=0; return; }
                    if (pending!=stamp) { pending=stamp; return; }
                    if (stamp(dir)!=stamp) return;
                    observed=stamp;
                    ui.post(()->{
                        if (generation==token)
                            Toast.makeText(app,"中途存档已写入 · 标题页选 CONTINUE 继续",Toast.LENGTH_LONG).show();
                    });
                } catch (IOException | SecurityException ignored) { /* No evidence of a save. */ }
            }
        },0,650,TimeUnit.MILLISECONDS);
    }
    void stop() {
        generation++;
        if (worker!=null) worker.shutdownNow();
        worker=null;
    }
}
