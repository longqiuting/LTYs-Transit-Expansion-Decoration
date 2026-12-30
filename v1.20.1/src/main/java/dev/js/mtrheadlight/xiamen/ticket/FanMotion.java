package dev.js.mtrheadlight.xiamen.ticket;

/** Client-side Xiamen wing drive. A brief pass can close OPEN before the stroke finishes. */
final class FanMotion {
    private static final double OPEN_TICKS=8, CLOSE_TICKS=9, DWELL_TICKS=2;
    private double last=Double.NaN, holdUntil=Double.NEGATIVE_INFINITY, progress;
    private boolean opening;

    float extension(boolean open,double now) {
        // Sample the edge before consuming elapsed time. A skipped render or a new
        // block entity must not turn a fresh opening into an instantaneous jump.
        double dt=Double.isNaN(last)?0:Math.max(0,now-last);
        if (open && !opening) {
            dt=0;
            holdUntil=now+(1-progress)*OPEN_TICKS+DWELL_TICKS;
        }
        double closingTime=open || opening ? 0 : Math.min(dt,Math.max(0,now-holdUntil));
        progress=Math.min(1,progress+(dt-closingTime)/OPEN_TICKS);
        progress=Math.max(0,progress-closingTime/CLOSE_TICKS);
        last=now;
        opening=open;
        return (float)(1-progress*progress*(3-2*progress));
    }
}
