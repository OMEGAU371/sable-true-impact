package io.github.omegau371.trueimpact.sable;

/** Area of an oriented lower face within the contact band of a horizontal terrain surface. */
final class SupportPatch {
    // Rapier leaves small gaps and tolerates slight penetration at rest.
    static final double GAP = 1.0 / 32.0;
    static final double PENETRATION = 0.08;
    private static final double MIN_FRACTION = 1.0 / 256.0;

    // A convex quad clipped by six planes has at most ten vertices. Store coordinates
    // relative to the first corner to preserve area precision near the world border.
    private final double[] initial = new double[12];
    private final double[] a = new double[30];
    private final double[] b = new double[30];
    private double x, y, z;
    double minX, minY, minZ, maxX, maxY, maxZ;

    void set(double x, double y, double z, double ux, double uy, double uz,
             double vx, double vy, double vz) {
        this.x = x;
        this.y = y;
        this.z = z;
        // The first vertex is always the local origin.
        initial[3] = ux; initial[4] = uy; initial[5] = uz;
        initial[6] = ux + vx; initial[7] = uy + vy; initial[8] = uz + vz;
        initial[9] = vx; initial[10] = vy; initial[11] = vz;
        minX = x + Math.min(ux, 0) + Math.min(vx, 0);
        minY = y + Math.min(uy, 0) + Math.min(vy, 0);
        minZ = z + Math.min(uz, 0) + Math.min(vz, 0);
        maxX = x + Math.max(ux, 0) + Math.max(vx, 0);
        maxY = y + Math.max(uy, 0) + Math.max(vy, 0);
        maxZ = z + Math.max(uz, 0) + Math.max(vz, 0);
    }

    double areaOn(double left, double top, double near, double right, double far) {
        if (top < minY - GAP || top > maxY + PENETRATION || left >= maxX || right <= minX
                || near >= maxZ || far <= minZ) return 0;
        if (left <= minX && right >= maxX && near <= minZ && far >= maxZ
                && top >= maxY - GAP && top <= minY + PENETRATION) {
            return Math.abs(initial[3] * initial[11] - initial[5] * initial[9]);
        }
        // Clip the actual face, including its slope. An AABB overlap alone would
        // treat the air under a rotated corner or a wall touching the side as a support.
        int n = clip(initial, 4, a, 0, left - x, true);
        n = clip(a, n, b, 0, right - x, false);
        n = clip(b, n, a, 2, near - z, true);
        n = clip(a, n, b, 2, far - z, false);
        n = clip(b, n, a, 1, top - y - PENETRATION, true);
        n = clip(a, n, b, 1, top - y + GAP, false);
        double twice = 0;
        for (int i = 0, j = 3 * (n - 1); i < 3 * n; j = i, i += 3) {
            twice += b[j] * b[i + 2] - b[i] * b[j + 2];
        }
        return 0.5 * Math.abs(twice);
    }

    static double fraction(double area, double fullArea) {
        double part = area / fullArea;
        // Reject grazes smaller than a single 16x16 texture pixel.
        return Double.isFinite(part) && part + 1e-9 >= MIN_FRACTION ? Math.min(part, 1.0) : 0;
    }

    private static int clip(double[] in, int n, double[] out, int axis, double plane, boolean lower) {
        if (n < 3) return 0;
        int next = 0;
        for (int i = 0, j = 3 * (n - 1); i < 3 * n; j = i, i += 3) {
            double prev = in[j + axis] - plane;
            double curr = in[i + axis] - plane;
            if ((prev < 0 && curr > 0) || (prev > 0 && curr < 0)) {
                double t = prev / (prev - curr);
                for (int k = 0; k < 3; k++) out[next++] = in[j + k] + t * (in[i + k] - in[j + k]);
            }
            if (lower ? curr >= 0 : curr <= 0) {
                out[next++] = in[i]; out[next++] = in[i + 1]; out[next++] = in[i + 2];
            }
        }
        return next / 3;
    }
}
