package dev.js.mtrheadlight.xiamen.ticket;

/** Client-only travel in degrees. One paid passage advances the three-arm spindle one notch. */
final class TripodMotion {
    private static final double STEP = 120;
    private static final double HALF_TIME = 4;
    private double last = Double.NaN;
    private double progress;
    private double target;
    private boolean wasOpen;

    float angle(boolean open, double now) {
        if (Double.isNaN(last) || now < last - 1) {
            progress = target = open ? .5 : 0;
            wasOpen = open;
            last = now;
        }
        // Do not rewind on a short OPEN pulse. Let the following arm complete the turn.
        if (open != wasOpen) {
            target += .5;
            wasOpen = open;
        }
        progress = Math.min(target, progress + Math.max(0, now - last) / (2 * HALF_TIME));
        last = Math.max(last, now);
        // Remove complete turns only. All three arms and the hub have 120-degree symmetry.
        double turns = Math.floor(progress);
        progress -= turns;
        target -= turns;
        double t = 2 * progress;
        double half = Math.floor(t);
        t -= half;
        return (float) (STEP * .5 * (half + t * t * (3 - 2 * t)));
    }
}
