package dev.wie.ps4recomp;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static dev.wie.ps4recomp.VirtualPad.*;
import static dev.wie.ps4recomp.SaveReviewTest.*;

/** Regression fixtures are invented data; no game files or account data are required. */
public final class Controls16Test {
    static void layout() {
        VirtualPad pad=new VirtualPad();
        pad.layout(2400,1080,3);
        pad.hide(LS,true);
        pad.place(CIRCLE,1200,530);
        pad.size(CIRCLE,1.5f);
        String prefs=pad.encode();
        pad.restore(prefs);
        check(pad.encode().equals(prefs) && !pad.visible(LS));
        check(pad.hit(1200+45*pad.unit,530)==CIRCLE);
        check(pad.hit(pad.x(LS)*pad.unit,pad.y(LS)*pad.unit)==0);
        pad.layout(1600,900,2);
        check(pad.hit(800,442)==CIRCLE);
        pad.place(CIRCLE,1600,900);
        check((pad.x(CIRCLE)+54)*pad.unit<=1600-144+.01f);
        pad.restore(prefs.replace("1.5","NaN"));
        check(pad.visible(LS) && pad.scale(CIRCLE)==1);
        check(QuickLoad.mask(-1)==0 && QuickLoad.mask(0)==(OPTIONS|L1|R1));
        check(QuickLoad.mask(250)==OPTIONS && QuickLoad.mask(4499)==OPTIONS && QuickLoad.mask(4500)==0);
        TwoFinger gesture=new TwoFinger(2);
        gesture.begin(0,0,100,0,0,true);
        check(gesture.move(-12,0,112,0,16)==R2 && gesture.end(56)==0);
        check(FrameStats.parse("[PRESENT] flip=420 scene=1 mult=1 rate=0 frames=60 fps=30.0 interval_p95_ms=34.2 avg_ms")[0].equals("30.0 FPS"));
    }

    static void funds(Path root) throws Exception {
        SaveArchive save=new SaveArchive(root.toFile());
        Path slot=save.current.toPath().resolve(A);
        Files.createDirectories(slot.resolve("sce_sys"));
        byte[] detail="●資金：1234\n●總回合數：12\n\0".getBytes(UTF_8);
        byte[] bin=new byte[1328];
        System.arraycopy(detail,0,bin,256,detail.length);
        byte[] sfo=metadata(A);
        ByteBuffer b=ByteBuffer.wrap(sfo).order(ByteOrder.LITTLE_ENDIAN);
        // Reorder the synthetic PSF records to match the runtime's fixed layout.
        byte[] ordered=sfo.clone();
        int[] order={2,3,4,5,1,6,7,0};
        int offset=0;
        for (int i=0;i<order.length;i++) {
            int src=20+order[i]*16, dest=20+i*16, capacity=b.getInt(src+8);
            System.arraycopy(sfo,src,ordered,dest,16);
            System.arraycopy(sfo,252+b.getInt(src+12),ordered,252+offset,capacity);
            ByteBuffer.wrap(ordered).order(ByteOrder.LITTLE_ENDIAN).putInt(dest+12,offset);
            offset+=capacity;
        }
        System.arraycopy(detail,0,ordered,260,detail.length);
        ByteBuffer.wrap(ordered).order(ByteOrder.LITTLE_ENDIAN).putInt(40,detail.length);
        Files.write(slot.resolve("sce_sys/param.sfo"),ordered);
        Files.write(slot.resolve("sce_sys/param.bin"),bin);
        Files.write(slot.resolve("SYSFLAG.SAV"),new byte[]{1});
        Files.write(slot.resolve("PARMDAT.SAV"),new byte[]{2});
        byte[] data=ByteBuffer.allocate(26164).putInt(0x40900000).putInt(640,1234).putInt(644,1234).array();
        Path sys=slot.resolve("SYSDATA.SAV");
        Files.write(sys,data);
        check(SaveFunds.read(slot.toFile())==1234);
        save.changeFunds(A,save.reviewFunds(A),1234,SaveFunds.MAX);
        check(SaveFunds.read(slot.toFile())==SaveFunds.MAX);
        try { save.changeFunds(A,save.reviewFunds(A),1234,456); throw new AssertionError(); }
        catch (SaveFunds.Unsupported expected) {}
        save.commit(true,true);
        check(Arrays.equals(data,Files.readAllBytes(sys)));
        check(Arrays.equals(ordered,Files.readAllBytes(slot.resolve("sce_sys/param.sfo"))));
        check(Arrays.equals(bin,Files.readAllBytes(slot.resolve("sce_sys/param.bin"))));
        String reviewed=save.reviewFunds(A);
        Files.write(slot.resolve("PARMDAT.SAV"),new byte[]{3});
        try { save.changeFunds(A,reviewed,1234,456); throw new AssertionError(); }
        catch (SaveArchive.Changed expected) { check(Arrays.equals(data,Files.readAllBytes(sys))); }
        data[647]++;
        Files.write(sys,data);
        try { save.changeFunds(A,save.reviewFunds(A),1234,456); throw new AssertionError(); }
        catch (SaveFunds.Unsupported expected) { check(Arrays.equals(data,Files.readAllBytes(sys))); }
        check(save.preview(zip(1,metadata(A),"user_10000000/"+A))==1);
        save.discard();
        install(root.toFile(),1,B);
        File map=MapSaveNotice.slot(root.toFile());
        Path file=map.toPath().resolve("MAPDATA.SAV");
        Files.write(file,new byte[8]);
        check(MapSaveNotice.stamp(map)==0);
        Files.write(file,ByteBuffer.allocate(16).putInt(4,0x4d415043).array());
        check(MapSaveNotice.stamp(map)>0);
    }

    public static void main(String[] args) throws Exception {
        layout();
        Path root=Files.createTempDirectory("launcher16");
        try { funds(root); }
        finally {
            try (java.util.stream.Stream<Path> paths=Files.walk(root)) {
                for (Path p:paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new)) Files.delete(p);
            }
        }
    }
}
