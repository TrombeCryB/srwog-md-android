package dev.wie.ps4recomp;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only accept complete presentation windows emitted by this renderer. */
final class FrameStats {
    private static final Pattern WINDOW = Pattern.compile("\\[PRESENT\\] flip=\\d+ scene=(\\d+) mult=(\\d+) rate=(-?\\d+) frames=([1-9]\\d*) fps=([0-9]+\\.[0-9]+) interval_p95_ms=([0-9]+\\.[0-9]+) ");
    private static final Pattern TIMING = Pattern.compile(" (acquire|compose|submit|present|gpu_wait|queue_lock|display|driver_ms|emit_ms|gfx|spv|async)=([0-9]+(?:\\.[0-9]+)?)(?= |$)");

    static String[] parse(String line) {
        Matcher m = WINDOW.matcher(line);
        if (!m.find()) return null;
        String fps = m.group(5) + " FPS";
        String scene = "1".equals(m.group(1)) ? "地图/菜单" : "2".equals(m.group(1)) ? "战斗" : "其他";
        String brief = scene + " · " + fps + " · P95 " + m.group(6) + " ms · " + m.group(4)
                + " 帧 · mult=" + m.group(2) + " rate=" + m.group(3);
        StringBuilder details = new StringBuilder(brief);
        Matcher parts = TIMING.matcher(line);
        // 'present' includes GPU, lock and display waits. Compiler times are window totals.
        double longest = 0;
        String stage = "";
        while (parts.find()) {
            details.append(parts.group());
            String key = parts.group(1);
            if (key.equals("acquire") || key.equals("gpu_wait") || key.equals("queue_lock") || key.equals("display")) {
                double duration = Double.parseDouble(parts.group(2));
                if (duration > longest) {
                    longest = duration;
                    stage = key;
                }
            }
        }
        if (longest >= 1) details.append(" · 最长平均等待 ").append(stage).append(" ").append(longest).append(" ms");
        return new String[]{fps, details.toString()};
    }
}
