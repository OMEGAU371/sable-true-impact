package io.github.omegau371.trueimpact.glue;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/** An immutable quote. Equality includes the old coating on every actual contact, not just totals. */
record GluePlan(int tube, boolean creative, boolean replace, int remaining, List<Face> contacts, GlueRule rule) {
    static final int BATCH = 4096;

    record Face(long pos, int direction, int previous, int firstState, int secondState, GlueRule previousRule) {
        Face(long pos, int direction, int previous, int firstState, int secondState) {
            this(pos, direction, previous, firstState, secondState, GlueRule.DEFAULT);
        }
    }
    record Counts(int added, int replaced, int skipped, int cost) {
        int changes() { return added + replaced; }
    }

    GluePlan {
        contacts = List.copyOf(contacts);
    }

    GluePlan(int tube, boolean creative, boolean replace, int remaining, List<Face> contacts) {
        this(tube, creative, replace, remaining, contacts, GlueRule.DEFAULT);
    }

    /** A fixed-size receipt for streamed boxes. Encode each field, including the full
     * thresholds, before hashing. List.hashCode() can cancel edits to adjacent faces. */
    byte[] receipt() {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
        var bytes = ByteBuffer.allocate(40);
        bytes.putInt(tube).put((byte) (creative ? 1 : 0)).put((byte) (replace ? 1 : 0))
                .putInt(remaining).putInt(contacts.size());
        putRule(bytes, rule);
        digest.update(bytes.flip());
        for (var face : contacts) {
            bytes.clear().putLong(face.pos).putInt(face.direction).putInt(face.previous)
                    .putInt(face.firstState).putInt(face.secondState);
            putRule(bytes, face.previousRule);
            digest.update(bytes.flip());
        }
        return digest.digest();
    }

    private static void putRule(ByteBuffer bytes, GlueRule rule) {
        bytes.put((byte) (rule.unlimited() ? 1 : 0)).putLong(rule.joules()).putInt(rule.mask());
    }

    static boolean fits(int tube, long x, long y, long z) {
        if (x <= 0 || y <= 0 || z <= 0) return false;
        long limit = switch (tube) {
            case 1 -> 9;
            case 2 -> 16;
            case 0, 3 -> Integer.MAX_VALUE;
            default -> 0;
        };
        return x <= limit && y <= limit && z <= limit;
    }

    static boolean allowed(int tube, boolean creative) {
        return tube == 1 || tube == 2 || creative && (tube == 0 || tube == 3);
    }

    boolean changes(Face face) {
        int old = face.previous;
        if (!allowed(tube, creative) || old == 3 && !creative) return false;
        if (old == tube) return tube == 3 && !rule.equals(face.previousRule);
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
        return new Counts(added, replaced, contacts.size() - total, creative || total == 0 ? 0 : 1);
    }

    String status() {
        if (!allowed(tube, creative)) return "denied";
        var totals = counts();
        if (totals.changes() == 0) return "empty";
        return totals.cost() > remaining ? "short" : "ready";
    }
}
