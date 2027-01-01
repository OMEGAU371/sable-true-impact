package io.github.omegau371.trueimpact.client;

/** Local block space, before camera or interpolated body transforms. */
final class GlueMotion {
    record Box(double x0, double y0, double z0, double x1, double y1, double z1) {}

    private Object owner;
    private Box shown;
    private long previous;

    void reset() {
        owner = null;
        shown = null;
    }

    Box chase(Object owner, Box target, long nowMillis) {
        long elapsed = nowMillis - previous;
        previous = nowMillis;
        if (shown == null || this.owner != owner || elapsed > 250 || elapsed < 0) {
            this.owner = owner;
            return shown = target;
        }
        if (shown.equals(target) || elapsed == 0) return shown;
        // Close 90% of the distance in 100 ms regardless of render rate. Chase both
        // edges so reversing across the first corner never turns the box inside out.
        double left = Math.pow(.1, elapsed / 100.0);
        return shown = new Box(edge(shown.x0, target.x0, left), edge(shown.y0, target.y0, left),
                edge(shown.z0, target.z0, left), edge(shown.x1, target.x1, left),
                edge(shown.y1, target.y1, left), edge(shown.z1, target.z1, left));
    }

    private static double edge(double from, double to, double left) {
        double gap = (from - to) * left;
        return Math.abs(gap) < 1.0 / 1024 ? to : to + gap;
    }
}
