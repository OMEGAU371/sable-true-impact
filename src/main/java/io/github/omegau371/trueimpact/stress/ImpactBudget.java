package io.github.omegau371.trueimpact.stress;

/** Joules on ONE side of a contact, after the gameplay multiplier. */
public final class ImpactBudget {
    private ImpactBudget() {}

    // The reserve is withheld even if a body does not split. Never feed it back to penetration.
    public static double reserve(double incoming, double multiplier) {
        if (!(incoming > 0 && multiplier > 0) || !Double.isFinite(incoming) || !Double.isFinite(multiplier)) return 0;
        return .08 * incoming / Math.max(1, multiplier);
    }

    public static double consumed(double allocated, double fracture, double damping, double residual) {
        if (!(allocated >= 0 && fracture >= 0 && damping >= 0 && residual >= 0)
                || !Double.isFinite(allocated + fracture + damping + residual)
                || Math.abs(allocated - fracture - damping - residual) > 1e-8 * Math.max(1,allocated)) {
            throw new IllegalArgumentException("Invalid energy balance");
        }
        return Math.min(allocated, fracture + damping);
    }

    public static double excess(double work, double threshold) {
        return work > threshold && threshold > 0 && Double.isFinite(work) ? work - threshold : 0;
    }
}
