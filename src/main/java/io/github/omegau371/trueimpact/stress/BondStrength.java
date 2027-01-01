package io.github.omegau371.trueimpact.stress;

/** Conservative, dimensionless tuning. A supported interior cell cannot shake free. */
public final class BondStrength {
    private BondStrength() {}

    public static double factor(int faces, int matching) {
        return faces == 0 ? 1 : 0.78 + 0.44 * matching / faces;
    }

    public static double chance(double fraction, int faces, int matching, boolean opposed, boolean supported) {
        return chance(fraction, faces, matching, opposed, supported, 0);
    }

    public static double chance(double fraction, int faces, int matching, boolean opposed, boolean supported,
                                double addedResistance) {
        if (!(fraction > 0.25 && fraction < 1) || faces < 1 || faces > 2 || opposed) return 0;
        // Detachment separates every surviving face. Each contributes one share, never a stack of multipliers.
        fraction /= 1 + addedResistance / faces;
        double onset = (faces == 1 ? 0.27 : 0.44) * factor(faces,matching);
        double excess = Math.max(0, (fraction - onset) / (1 - onset));
        return Math.min(0.95, excess * (faces == 1 ? 0.85 : 0.47) * (supported ? 0.35 : 1) / factor(faces,matching));
    }
}
