package io.github.omegau371.trueimpact.glue;

import java.util.List;

/** An immutable quote. Equality includes the old coating on every actual contact, not just totals. */
record GluePlan(int tube, boolean creative, boolean replace, int remaining, List<Face> contacts) {
    static final int MAX_SIDE = 16;
    static final int MAX_BLOCKS = 512;

    record Face(long pos, int direction, int previous, int firstState, int secondState) {}
    record Counts(int added, int replaced, int skipped, int cost) {
        int changes() { return added + replaced; }
    }

    GluePlan {
        contacts = List.copyOf(contacts);
    }

    static boolean fits(long x, long y, long z) {
        return x > 0 && x <= MAX_SIDE && y > 0 && y <= MAX_SIDE && z > 0 && z <= MAX_SIDE
                && x * y * z <= MAX_BLOCKS;
    }

    static boolean allowed(int tube, boolean creative) {
        return tube == 1 || tube == 2 || creative && (tube == 0 || tube == 3);
    }

    boolean changes(Face face) {
        int old = face.previous;
        if (!allowed(tube, creative) || old == tube || old == 3 && !creative) return false;
        return old == 0 || replace || tube == 0;
    }

    Counts counts() {
        int added = 0;
        int replaced = 0;
        for (var face : contacts) {
            if (!changes(face)) continue;
            if (face.previous == 0) added++;
            else replaced++;
        }
        int total = added + replaced;
        return new Counts(added, replaced, contacts.size() - total, creative ? 0 : total);
    }

    String status() {
        if (!allowed(tube, creative)) return "denied";
        var totals = counts();
        if (totals.changes() == 0) return "empty";
        return totals.cost() > remaining ? "short" : "ready";
    }
}
