package io.github.omegau371.trueimpact.glue;

/** Immutable protection copied from one tube to each painted contact. */
public record GlueRule(boolean unlimited, long joules, int mask) {
    public static final int DIRECT = 1, SHEAR = 2, SHOCK = 4, WEIGHT = 8, DETACH = 16;
    public static final int IMPULSES = DIRECT | SHEAR | SHOCK;
    public static final int ALL = IMPULSES | WEIGHT | DETACH;
    public static final long MAX_ENERGY = 1_000_000_000_000L;
    public static final GlueRule DEFAULT = new GlueRule(true, 0, ALL);

    public GlueRule {
        if (!valid(unlimited, joules, mask)) throw new IllegalArgumentException("Invalid creative glue rule");
    }

    public static boolean valid(boolean unlimited, long joules, int mask) {
        return mask != 0 && (mask & ~ALL) == 0
                && (unlimited ? joules == 0 : joules >= 1 && joules <= MAX_ENERGY);
    }

    public boolean protects(int type, double energy) {
        if ((mask & type) == 0 || Integer.bitCount(type) != 1) return false;
        return (type & IMPULSES) == 0 || unlimited || energy >= 0 && energy <= joules;
    }
}
