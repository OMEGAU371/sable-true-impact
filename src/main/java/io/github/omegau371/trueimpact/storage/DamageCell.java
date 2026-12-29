package io.github.omegau371.trueimpact.storage;

/** Immutable impact contribution. The reversible static load never crosses this boundary. */
public record DamageCell(short offset, String blockId, String materialId, String materialClass,
                         double energy, double threshold, long tick, int hits, double raw, double effective) {
}
