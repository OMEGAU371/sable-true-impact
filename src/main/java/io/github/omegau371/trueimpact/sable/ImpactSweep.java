package io.github.omegau371.trueimpact.sable;

/** World bounds and the next 50 ms of travel (blocks), including a rotating tip's reach. */
record ImpactSweep(double x0, double y0, double z0, double x1, double y1, double z1,
                   double dx, double dy, double dz, double spin) {
    static final double STEP = 0.40;
    static final int MAX_STEPS = 10;

    /** Per-system scratch. No body references or terrain queries on the low-speed path. */
    static final class Motion {
        private double[] travel = new double[0];
        private double first, second;

        void reset(int count) {
            if (travel.length < 4 * count) travel = new double[Math.max(4 * count, travel.length * 2)];
            for (int i = 0; i < count; i++) travel[4*i + 3] = -1;
            first = second = 0;
        }

        void put(int i, double vx, double vy, double vz, double tipSpeed) {
            double speed = Math.sqrt(vx*vx + vy*vy + vz*vz) + tipSpeed;
            if (!Double.isFinite(speed)) return;
            if (speed > first) {
                second = first;
                first = speed;
            } else if (speed > second) second = speed;
            travel[4*i] = vx / 20;
            travel[4*i + 1] = vy / 20;
            travel[4*i + 2] = vz / 20;
            travel[4*i + 3] = tipSpeed / 20;
        }

        boolean valid(int i) { return travel[4*i + 3] >= 0; }

        boolean needsSweep(int base) {
            // Nothing can close faster than the sum of the two largest speed bounds.
            return first + second > base * STEP * 20;
        }

        ImpactSweep sweep(int i, double x0, double y0, double z0, double x1, double y1, double z1) {
            return new ImpactSweep(x0, y0, z0, x1, y1, z1,
                travel[4*i], travel[4*i + 1], travel[4*i + 2], travel[4*i + 3]);
        }
    }

    double left()   { return x0 + Math.min(0, dx) - spin; }
    double right()  { return x1 + Math.max(0, dx) + spin; }
    double bottom() { return y0 + Math.min(0, dy) - spin; }
    double top()    { return y1 + Math.max(0, dy) + spin; }
    double back()   { return z0 + Math.min(0, dz) - spin; }
    double front()  { return z1 + Math.max(0, dz) + spin; }

    int terrainSteps(int base) {
        return steps(base, dx, dy, dz, spin);
    }

    int pairSteps(int base, ImpactSweep other) {
        double x = dx - other.dx, y = dy - other.dy, z = dz - other.dz;
        double reach = spin + other.spin;
        if (!approaches(x0, x1, other.x0, other.x1, x, reach)
                || !approaches(y0, y1, other.y0, other.y1, y, reach)
                || !approaches(z0, z1, other.z0, other.z1, z, reach)) return base;
        return steps(base, x, y, z, reach);
    }

    private static boolean approaches(double lo, double hi, double a, double b, double travel, double spin) {
        if (hi <= a) return travel + spin > a - hi;
        if (lo >= b) return -travel + spin > lo - b;
        return true;
    }

    private static int steps(int base, double x, double y, double z, double spin) {
        double distance = Math.sqrt(x*x + y*y + z*z) + spin;
        return Math.max(base, Math.min(MAX_STEPS, (int)Math.ceil(distance / STEP)));
    }
}
