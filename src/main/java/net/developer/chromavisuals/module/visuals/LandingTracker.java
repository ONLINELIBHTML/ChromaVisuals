package net.developer.chromavisuals.module.visuals;

/** Tracks one real airborne phase; reset at world/owner changes or teleport discontinuities. */
public final class LandingTracker {
    private double top, last;
    private boolean tracking, airborne;

    public void reset() {
        tracking = false;
        airborne = false;
    }

    public double sample(double y, boolean grounded, boolean suspended) {
        if (!Double.isFinite(y) || suspended) {
            reset();
            return 0;
        }
        if (!tracking || Math.abs(y - last) > 8) {
            top = last = y;
            tracking = true;
            airborne = !grounded;
            return 0;
        }
        last = y;
        if (!grounded) {
            if (!airborne) airborne = true;
            top = Math.max(top, y);
            return 0;
        }
        double drop = airborne ? Math.max(0, top - y) : 0;
        airborne = false;
        top = y;
        return drop;
    }
}
