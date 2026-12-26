package dev.wie.ps4recomp;

/** A display clock only. Never slow the guest, replay missed ticks or duplicate frames. */
final class DisplayPacing {
    static int valid(int rate) {
        return rate == 30 || rate == 45 || rate == 60 ? rate : 0;
    }

    private final int rate;
    private long origin = -1, lastSlot;

    DisplayPacing(int rate) {
        if (valid(rate) == 0) throw new IllegalArgumentException();
        this.rate = rate;
    }

    boolean due(long now) {
        if (origin < 0) {
            origin = now;
            return true;
        }
        // Tolerate sub-millisecond VSYNC jitter, including fractional refresh rates.
        long slot = ((now - origin + 500_000) * rate) / 1_000_000_000L;
        if (slot <= lastSlot) return false;
        lastSlot = slot;
        return true;
    }
}
