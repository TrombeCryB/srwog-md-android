package dev.wie.ps4recomp;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.regex.*;

/** CUSA04712 v4.5 scenario data. Edit only a private transaction copy. */
final class SaveFunds {
    static final int MAX = 99_999_999;
    static final class Unsupported extends IOException {}
    private static final Pattern FIELD = Pattern.compile("資金：([0-9]{1,8})(?=\\r?\\n|$)");
    private static void require(boolean valid) throws Unsupported {
        if (!valid) throw new Unsupported();
    }
    private static byte[] load(File f, int size) throws IOException {
        require(!Files.isSymbolicLink(f.toPath()) && f.isFile() && f.length()==size);
        byte[] data=new byte[size];
        try (DataInputStream in=new DataInputStream(new FileInputStream(f))) {
            in.readFully(data);
            require(in.read()==-1);
        }
        return data;
    }
    private static String text(byte[] data,int start) throws IOException {
        int end=start;
        while (end<start+1024 && data[end]!=0) end++;
        require(end<start+1024);
        return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data,start,end-start)).toString();
    }
    static String title(File slot) {
        try {
            require(!Files.isSymbolicLink(slot.toPath()) && !Files.isSymbolicLink(new File(slot,"sce_sys").toPath()));
            byte[] data=load(new File(slot,"sce_sys/param.bin"),1328);
            int end=128;
            while (end<256 && data[end]!=0) end++;
            String label=new String(data,128,end-128,StandardCharsets.UTF_8).trim();
            if (!label.isEmpty() && label.length()<36 && !label.contains("\n")) return label;
        } catch (IOException ignored) { /* Fall back to the slot name. */ }
        return slot.getName();
    }
    static int read(File slot) throws IOException { return edit(slot,-1,-1); }

    static int edit(File slot,int expected,int amount) throws IOException {
        require(slot.getName().matches("SAVEDATA-OMI-SCN[0-9]{14}") && SaveArchive.valid(slot)
                && !Files.isSymbolicLink(slot.toPath()) && !Files.isSymbolicLink(new File(slot,"sce_sys").toPath()));
        File file=new File(slot,"SYSDATA.SAV");
        byte[] raw=load(file,26164);
        ByteBuffer data=ByteBuffer.wrap(raw);
        int old=data.getInt(640);
        require(data.getInt(0)==0x40900000 && old>=0 && old<=MAX && data.getInt(644)==old);
        File meta=new File(slot,"sce_sys/param.sfo"), legacy=new File(slot,"sce_sys/param.bin");
        SaveMetadata.check(meta,slot.getName());
        byte[] sfo=load(meta,1600), bin=load(legacy,1328);
        ByteBuffer psf=ByteBuffer.wrap(sfo).order(ByteOrder.LITTLE_ENDIAN);
        // Only the runtime's own fixed DETAIL layout is supported.
        require(psf.getInt(12)==252 && psf.getInt(44)==1024 && psf.getInt(48)==8
                && psf.getShort(38)==0x204);
        int name=psf.getInt(8)+Short.toUnsignedInt(psf.getShort(36));
        require(name<=245 && new String(sfo,name,7,StandardCharsets.US_ASCII).equals("DETAIL\0"));
        String detail=text(sfo,260);
        require(detail.equals(text(bin,256)) && detail.getBytes(StandardCharsets.UTF_8).length+1==psf.getInt(40));
        Matcher m=FIELD.matcher(detail);
        require(m.find() && m.group(1).equals(Integer.toString(old)));
        int start=m.start(1),end=m.end(1);
        require(!m.find());
        if (amount==-1) return old;
        require(amount>=0 && amount<=MAX && old==expected && amount!=old);
        byte[] updated=(detail.substring(0,start)+amount+detail.substring(end)).getBytes(StandardCharsets.UTF_8);
        require(updated.length<1024);
        Arrays.fill(sfo,260,1284,(byte)0);
        Arrays.fill(bin,256,1280,(byte)0);
        System.arraycopy(updated,0,sfo,260,updated.length);
        System.arraycopy(updated,0,bin,256,updated.length);
        psf.putInt(40,updated.length+1);
        data.putInt(640,amount).putInt(644,amount);
        Files.write(file.toPath(),raw);
        Files.write(meta.toPath(),sfo);
        Files.write(legacy.toPath(),bin);
        require(read(slot)==amount);
        return amount;
    }
}
