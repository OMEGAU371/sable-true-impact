package io.github.omegau371.trueimpact.sable;

import java.util.WeakHashMap;

/** Key by body, not runtime ID, since different levels can reuse IDs. Server thread only. */
final class StaffLandingGuard<T> {
    private final WeakHashMap<T, Long> lastHeld = new WeakHashMap<>();

    boolean protects(T body, long tick, boolean held) {
        if (held) {
            lastHeld.put(body, tick);
            return true;
        }
        Long last = lastHeld.get(body);
        if (last == null) return false;
        if (tick >= last && tick - last <= 20) return true;
        lastHeld.remove(body);
        return false;
    }
}
