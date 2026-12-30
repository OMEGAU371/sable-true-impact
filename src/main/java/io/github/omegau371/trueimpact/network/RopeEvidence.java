package io.github.omegau371.trueimpact.network;

/** Create uses blocks at rest and a moving contraption during pulley travel. */
final class RopeEvidence {
    private RopeEvidence() {}

    static boolean segment(String namespace, String path) {
        return namespace.equals("create") && (path.equals("rope") || path.equals("pulley_magnet"));
    }

    static boolean extended(boolean running, float offset) {
        // Create still renders a retracted magnet through the first quarter block.
        return running && Float.isFinite(offset) && offset > 0.25F;
    }
}
