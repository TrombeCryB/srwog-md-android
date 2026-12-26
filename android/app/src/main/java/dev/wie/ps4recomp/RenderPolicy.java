package dev.wie.ps4recomp;

import java.util.LinkedHashMap;
import java.util.Map;

/** Startup-only overrides supported by both bundled CPU variants. */
final class RenderPolicy {
    static final String[] LABELS = {"默认", "地图流畅", "纹理保守"};
    static final String[] NOTES = {
        "沿用运行库策略，不改变分辨率或游戏速度。",
        "尝试增加并行提交、关闭多重采样，可能增加输入延迟或锯齿。",
        "关闭部分纹理复用，强化同步。遇到头像或机体花屏时试用，可能降低帧率。"
    };

    static int mode(int value) { return value >= 0 && value < LABELS.length ? value : 0; }

    static Map<String,String> overrides(int mode, String async, boolean safe) {
        Map<String,String> values = new LinkedHashMap<>();
        if (safe) return values;
        if (mode == 1) {
            values.put("FRAMES_AHEAD","3");
            values.put("NO_MSAA","1");
            values.put("ASYNC_PRESENT","1");
        } else if (mode == 2) {
            values.put("FRAMES_AHEAD","1");
            values.put("PARTIAL_HEIGHT_VIEWS","0");
            values.put("FULL_BARRIERS","1");
            values.put("ASYNC_SHADERS","0");
            values.put("ASYNC_PRESENT","0");
        }
        if ("1".equals(async) || "0".equals(async)) values.put("ASYNC_PRESENT",async);
        return values;
    }
}
