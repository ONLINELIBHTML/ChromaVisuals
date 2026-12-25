package net.developer.chromavisuals.module.visuals;

final class LandingTracker {
    private double top;
    private boolean tracking;

    void reset() {
        tracking = false;
    }

    double sample(double y, boolean grounded, boolean suspended) {
        if (suspended || !tracking) {
            top = y;
            tracking = !suspended;
            return 0;
        }
        top = Math.max(top,y);
        if (!grounded) return 0;
        double drop = top - y;
        top = y;
        return drop;
    }
}
