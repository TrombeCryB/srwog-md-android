package dev.wie.ps4recomp;

import java.io.*;
import java.nio.file.Files;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.Locale;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/** Accept only the exact local data archive paired with this build. */
final class GameArchive {
    interface Progress { void bytes(long done); }
    static class BadData extends IOException {}
    static final class Mismatch extends BadData {}
    static final class CorruptEntry extends BadData {
        final String name;
        CorruptEntry(String name) { this.name=name; }
    }
    static final class NoSpace extends IOException {}
    static final class ExistingData extends IOException {}
    private static final String STAGE = ".srw-import-1";
    private static final String IMAGE = "guest_image.bin";
    private static final String[] ESSENTIAL = {IMAGE, "app0/archive/common.zpsarc",
            "app0/archive/battle.zpsarc", "app0/movie/mv_archive.slim.cpk"};
    private static final long RESERVE = 256L * 1024 * 1024;

    static boolean ready(File root) {
        if (root == null) return false;
        for (String name : ESSENTIAL) {
            File file = new File(root, name);
            if (!file.isFile() || file.length() == 0) return false;
        }
        try { SaveMetadata.check(new File(root, "app0/sce_sys/param.sfo"), null); }
        catch (IOException invalid) { return false; }
        return true;
    }

    private static void removeStage(File file) throws IOException {
        if (Files.isSymbolicLink(file.toPath())) throw new BadData();
        if (!file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) throw new IOException();
            for (File child : children) removeStage(child);
        }
        if (!file.delete()) throw new IOException();
    }

    private static void move(File from, File to) throws IOException {
        if (to.exists() || !from.renameTo(to)) throw new IOException();
    }

    // A killed process can leave a verified guest image waiting for the second rename.
    static synchronized void recover(File root) throws IOException {
        File stage = new File(root, STAGE);
        if (Files.isSymbolicLink(stage.toPath())) throw new BadData();
        if (new File(stage, ".verified").isFile() && !new File(stage, IMAGE).exists()
                && new File(root, IMAGE).isFile() && !new File(root, "app0").exists())
            move(new File(stage, "app0"), new File(root, "app0"));
        removeStage(stage);
    }

    static synchronized void install(InputStream source, File root, String expected,
                                     long length, Progress progress) throws IOException {
        recover(root);
        File image = new File(root, IMAGE), data = new File(root, "app0");
        if (image.exists() || data.exists()) throw new ExistingData();
        if (root.getUsableSpace() < length + RESERVE) throw new NoSpace();
        File stage = new File(root, STAGE);
        if (!stage.mkdir()) throw new IOException();
        try {
            extract(source, stage, expected, length, progress);
            if (!ready(stage) || !new File(stage, ".verified").createNewFile()) throw new BadData();
            move(new File(stage, IMAGE), image);
            try {
                move(new File(stage, "app0"), data);
            } catch (IOException e) {
                move(image, new File(stage, IMAGE));
                throw e;
            }
        } finally {
            removeStage(stage);
        }
    }

    static long storedZip64(byte[] buf,int length) throws BadData {
        ByteBuffer extra=ByteBuffer.wrap(buf,0,length).order(ByteOrder.LITTLE_ENDIAN);
        while (extra.remaining()>=4) {
            int id=Short.toUnsignedInt(extra.getShort()), n=Short.toUnsignedInt(extra.getShort());
            if (n>extra.remaining()) throw new BadData();
            if (id==1) {
                if (n<16) throw new BadData();
                long size=extra.getLong();
                if (size!=extra.getLong()) throw new BadData();
                return size;
            }
            extra.position(extra.position()+n);
        }
        throw new BadData();
    }

    private static void extract(InputStream source, File stage, String expected, long length,
                                Progress progress) throws IOException {
        MessageDigest sha;
        try { sha = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IOException(e); }
        byte[] buf = new byte[256 * 1024];
        long next = 0;
        HashSet<String> seen = new HashSet<>();
        // The packer uses STORED records. Python may reserve ZIP64 size fields
        // even below 2 GiB. Consume the stream once with 64-bit totals. Do not use
        // skip() on the digest stream or trust a SAF provider's available() count.
        long consumed=0;
        byte[] header=new byte[30];
        ByteBuffer fields=ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        try (DataInputStream input = new DataInputStream(new DigestInputStream(
                new BufferedInputStream(source,buf.length),sha))) {
            while (true) {
                input.readFully(header);
                consumed+=header.length;
                if (fields.getInt(0)==0x02014b50) break;
                if (fields.getInt(0)!=0x04034b50 || (fields.getShort(6)&~0x800)!=0 ||
                        fields.getShort(8)!=0) throw new BadData();
                long crcExpected=Integer.toUnsignedLong(fields.getInt(14));
                long size=Integer.toUnsignedLong(fields.getInt(22));
                int names=Short.toUnsignedInt(fields.getShort(26));
                int extra=Short.toUnsignedInt(fields.getShort(28));
                if (names==0 || names>960 || size!=Integer.toUnsignedLong(fields.getInt(18)))
                    throw new BadData();
                input.readFully(buf,0,names);
                String name=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(buf,0,names)).toString();
                input.readFully(buf,0,extra);
                consumed+=names+extra;
                if (size==0xffffffffL) size=storedZip64(buf,extra);
                if (size<=0 || size>Integer.MAX_VALUE || size>length-consumed) throw new BadData();
                if (name.length()>240 || name.endsWith("/") || name.indexOf(0)>=0 ||
                        !(IMAGE.equals(name) || name.startsWith("app0/")) ||
                        name.contains("..") || name.contains("\\") || name.contains("//") ||
                        name.contains("/./") || !seen.add(name) || seen.size()>512) throw new BadData();
                File dest=new File(stage,name);
                if (!dest.getCanonicalPath().startsWith(stage.getCanonicalPath()+File.separator))
                    throw new BadData();
                File parent=dest.getParentFile();
                if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException();
                CRC32 crc=new CRC32();
                try (FileOutputStream out=new FileOutputStream(dest)) {
                    for (long left=size; left>0;) {
                        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                        int n=(int)Math.min(left,buf.length);
                        input.readFully(buf,0,n);
                        crc.update(buf,0,n);
                        out.write(buf,0,n);
                        consumed+=n;
                        left-=n;
                        if (consumed>=next) {
                            progress.bytes(consumed);
                            next=consumed+16L*1024*1024;
                        }
                    }
                    if (crc.getValue()!=crcExpected) throw new CorruptEntry(name);
                    out.getFD().sync();
                }
            }
            if (length-consumed>1024*1024 || length<consumed) throw new Mismatch();
            while (consumed<length) {
                int n=(int)Math.min(length-consumed,buf.length);
                input.readFully(buf,0,n);
                consumed+=n;
            }
            if (input.read()!=-1) throw new Mismatch();
        }
        StringBuilder actual = new StringBuilder();
        for (byte b : sha.digest()) actual.append(String.format(Locale.ROOT, "%02x", b & 255));
        if (!actual.toString().equals(expected)) throw new Mismatch();
    }
}
