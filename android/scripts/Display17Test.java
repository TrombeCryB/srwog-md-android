package dev.wie.ps4recomp;

import java.util.Map;

public final class Display17Test {
    private static void check(boolean value) { if (!value) throw new AssertionError(); }

    public static void main(String[] args) {
        for (int rate : new int[]{30,45,60}) {
            for (int hz : new int[]{30,60,90,120,144}) {
                DisplayPacing clock = new DisplayPacing(rate);
                int sent = 0;
                for (int tick=0; tick<60*hz; tick++) {
                    long now = tick*1_000_000_000L/hz;
                    if (clock.due(now)) sent++;
                    check(!clock.due(now));
                }
                check(sent == 60*Math.min(rate,hz));
                check(clock.due(500_000_000_000L) && !clock.due(500_001_000_000L));
            }
        }
        check(DisplayPacing.valid(59)==0 && DisplayPacing.valid(Integer.MAX_VALUE)==0);
        check(RenderPolicy.overrides(2,"1",true).isEmpty());
        check(RenderPolicy.overrides(0,"",false).isEmpty());
        Map<String,String> map = RenderPolicy.overrides(1,"0",false);
        check("0".equals(map.get("ASYNC_PRESENT")) && "3".equals(map.get("FRAMES_AHEAD")));
        check(!map.containsKey("RENDER_SCALE") && !map.containsKey("ENGINE_FPS"));
        Map<String,String> conservative = RenderPolicy.overrides(2,"",false);
        check("0".equals(conservative.get("PARTIAL_HEIGHT_VIEWS")) && "1".equals(conservative.get("FULL_BARRIERS")));
        String record = "|13b5|1|99|4206592|4206592|0|1|1|1|37";
        for (String name : new String[]{"Mali-G720","Maleoon 910"}) {
            StartupPolicy policy = new StartupPolicy(name+record,true);
            check(policy.preferred.isEmpty() && policy.unavailable().contains("BCn") && !policy.turnip);
        }
        String sample = "[PRESENT] flip=501 scene=2 mult=1 rate=0 frames=120 fps=28.9 interval_p95_ms=35.00 "
                + "avg_ms acquire=2.55 present=28.4 gpu_wait=16.50 queue_lock=0.60 display=11.30 async=1 "
                + "spv=13 emit_ms=88.1 gfx=14 driver_ms=540.4 time=5";
        String details = FrameStats.parse(sample)[1];
        check(details.contains("战斗") && details.contains("gfx=14") && details.endsWith("gpu_wait 16.5 ms"));
    }
}
