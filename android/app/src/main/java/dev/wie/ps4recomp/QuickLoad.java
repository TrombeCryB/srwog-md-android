package dev.wie.ps4recomp;

/** Hold the reset chord briefly, then retain only OPTIONS during the title transition. */
final class QuickLoad {
    static final int CHORD = VirtualPad.L1 | VirtualPad.R1 | VirtualPad.OPTIONS;
    static int mask(long elapsed) {
        if (elapsed<0 || elapsed>=4500) return 0;
        return elapsed<250 ? CHORD : VirtualPad.OPTIONS;
    }
}
