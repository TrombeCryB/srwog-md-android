package dev.wie.ps4recomp;

import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.regex.*;

/** Extract only module names and relative PCs from Android's native tombstone.proto. */
final class CrashFrames {
    // The runtime may terminate with _exit(1) after logging a signal. Only
    // preserve a relative code location, never the raw path or register dump.
    private static final Pattern LOG = Pattern.compile(
            "^\\s*(\\d+)\\.(\\d{3})\\s+(\\d+)\\s+(\\d+) E PS4CRASH\\s*: (.*)$");
    private static final Pattern HOST = Pattern.compile(
            "Host PC=0x([0-9a-fA-F]{1,16}) .*?base=0x([0-9a-fA-F]{1,16}) dso=(?:.*/)?(lib[0-9A-Za-z_.+-]{1,64}\\.so) sym=.*");
    private static final Pattern SIGNAL = Pattern.compile("signal=(\\d{1,2}) si_code=(-?\\d{1,10}) .*");

    static String handled(BufferedReader lines, int pid, long start, long end) throws IOException {
        if (pid <= 0 || start <= 0 || end < start) return "";
        Map<String,String> locations = new HashMap<>();
        String answer = "";
        for (String line; (line = lines.readLine()) != null;) {
            Matcher log = LOG.matcher(line);
            if (!log.matches() || !log.group(3).equals(Integer.toString(pid))) continue;
            try {
                long at = Long.parseLong(log.group(1) + log.group(2));
                if (at < start || at > end) continue;
                String tid = log.group(4), msg = log.group(5);
                Matcher host = HOST.matcher(msg), signal = SIGNAL.matcher(msg);
                if (msg.startsWith("Host PC=")) {
                    locations.remove(tid);
                    if (!host.matches()) continue;
                    long pc = Long.parseUnsignedLong(host.group(1), 16);
                    long base = Long.parseUnsignedLong(host.group(2), 16);
                    long offset = pc - base;
                    if (base != 0 && Long.compareUnsigned(pc, base) >= 0 && offset < (1L << 32))
                        locations.put(tid, "\n" + host.group(3) + " +0x" + Long.toHexString(offset));
                } else if (signal.matches()) {
                    answer = "\n运行库记录  signal=" + signal.group(1) + " si_code=" + signal.group(2)
                            + locations.getOrDefault(tid, "");
                }
            } catch (NumberFormatException ignored) {}
        }
        return answer;
    }

    // Match the Android GPU sink in log_android.cpp. Reports never contain the
    // raw message, app paths, registers, thread IDs or arbitrary driver strings.
    private static final Pattern GPU = Pattern.compile(
            "^\\s*(\\d+)\\.(\\d{3})\\s+(\\d+)\\s+\\d+ ([EF]) PS4RT_GPU\\s*: (.*)$");
    private static final Pattern SITE = Pattern.compile(
            "^\\[[a-zA-Z0-9_.:]{1,60}\\] ([a-zA-Z0-9_+-]{1,64}\\.(?:cpp|c|cc|h|hpp|inl):\\d{1,6}) ");
    private static final Pattern RESULT = Pattern.compile(
            "\\b(?:e?Error(?:DeviceLost|OutOf(?:Host|Device)Memory|InitializationFailed|Unknown|"
            + "InvalidShaderNV|FeatureNotPresent|FormatNotSupported|OutOfPoolMemory|FragmentedPool|"
            + "SurfaceLostKHR|ValidationFailedEXT|OutOfDateKHR|ExtensionNotPresent)|"
            + "VK_ERROR_(?:DEVICE_LOST|OUT_OF_(?:HOST|DEVICE)_MEMORY|FORMAT_NOT_SUPPORTED|"
            + "INITIALIZATION_FAILED|INVALID_SHADER_NV|FEATURE_NOT_PRESENT|OUT_OF_DATE_KHR))\\b");

    static String gpu(BufferedReader lines, int pid, long start, long end) throws IOException {
        if (pid <= 0 || start <= 0 || end < start) return "";
        String fatal = "", error = "", result = "";
        for (String line; (line = lines.readLine()) != null;) {
            if (line.length() > 8192) continue;
            Matcher log = GPU.matcher(line);
            if (!log.matches() || !log.group(3).equals(Integer.toString(pid))) continue;
            long at;
            try { at = Long.parseLong(log.group(1) + log.group(2)); }
            catch (NumberFormatException ignored) { continue; }
            if (at < start || at > end) continue;
            String message = log.group(5);
            Matcher site = SITE.matcher(message), code = RESULT.matcher(message);
            if (site.find()) {
                if ("F".equals(log.group(4))) fatal = site.group(1);
                else error = site.group(1);
            }
            if (code.find()) result = code.group();
        }
        return (fatal.isEmpty() ? "" : "\nGPU 严重错误位置  " + fatal)
                + (error.isEmpty() || error.equals(fatal) ? "" : "\nGPU 错误位置  " + error)
                + (result.isEmpty() ? "" : "\n最近 Vulkan 错误  " + result);
    }

    private static long number(ByteBuffer in) throws IOException {
        long n = 0;
        for (int shift = 0; shift < 64; shift += 7) {
            int b = in.get() & 255;
            n |= (long)(b & 127) << shift;
            if (b < 128) return n;
        }
        throw new IOException();
    }
    interface Visit { void field(int id, long n, ByteBuffer bytes) throws IOException; }
    private static void scan(ByteBuffer in, Visit visitor) throws IOException {
        while (in.hasRemaining()) {
            int tag = (int)number(in);
            switch (tag & 7) {
                case 0: visitor.field(tag >>> 3, number(in), null); break;
                case 1: in.getLong(); break;
                case 5: in.getInt(); break;
                case 2:
                    long length = number(in);
                    if (length < 0 || length > in.remaining()) throw new IOException();
                    ByteBuffer sub = in.slice();
                    sub.limit((int)length);
                    in.position(in.position() + (int)length);
                    visitor.field(tag >>> 3, 0, sub);
                    break;
                default: throw new IOException();
            }
        }
    }
    static String extract(InputStream stream) {
        if (stream == null) return "";
        try (InputStream in = stream) {
            byte[] data = new byte[4 * 1024 * 1024];
            int used = 0;
            while (used < data.length) {
                int n = in.read(data, used, data.length-used);
                if (n <= 0) break;
                used += n;
            }
            if (used == data.length) return "";
            long[] tid = {0};
            List<ByteBuffer> threads = new ArrayList<>();
            scan(ByteBuffer.wrap(data,0,used), (id,n,b) -> {
                if (id == 6) tid[0] = n;
                if (id == 16 && b != null && threads.size() < 512) threads.add(b);
            });
            StringBuilder result = new StringBuilder();
            for (ByteBuffer entry: threads) {
                long[] key = {-1};
                ByteBuffer[] thread = {null};
                scan(entry, (id,n,b) -> { if (id == 1) key[0]=n; if (id == 2) thread[0]=b; });
                if (tid[0] == 0 || key[0] != tid[0] || thread[0] == null) continue;
                scan(thread[0], (id,n,b) -> {
                    if (id != 4 || b == null || result.length() > 220) return;
                    long[] pc = {0};
                    String[] file = {""};
                    scan(b, (field,value,bytes) -> {
                        if (field == 1) pc[0]=value;
                        if (field == 6 && bytes != null && bytes.remaining() < 1024) {
                            String path = java.nio.charset.StandardCharsets.UTF_8.decode(bytes).toString();
                            file[0] = path.substring(path.lastIndexOf('/')+1);
                        }
                    });
                    if (file[0].matches("lib[0-9A-Za-z_.+-]{1,64}\\.so"))
                        result.append("\n").append(file[0]).append(" +0x").append(Long.toHexString(pc[0]));
                });
                break;
            }
            return result.toString();
        } catch (IOException | RuntimeException ex) { return ""; }
    }
}
