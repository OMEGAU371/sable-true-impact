package io.github.omegau371.trueimpact.stress;

public final class ResidualMotion {
    private ResidualMotion() {}
    public static double fraction(double linear, double quadratic, double budget) {
        if (!(budget > 0 && quadratic > 1e-9) || !Double.isFinite(linear + quadratic + budget)) return 0;
        double b = Math.max(0,linear);
        return Math.min(0.32, 2*budget / (Math.sqrt(b*b + 4*quadratic*budget) + b));
    }
}
