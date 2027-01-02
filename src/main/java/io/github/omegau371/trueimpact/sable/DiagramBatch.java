package io.github.omegau371.trueimpact.sable;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;

/** One pull per viewer per five server ticks. Only budget misses carry over within a window. */
final class DiagramBatch<P, Q> {
    private static final int WINDOW = 5;
    private final Map<P, Q> incoming = new LinkedHashMap<>();
    private final Map<P, Q> ready = new LinkedHashMap<>();

    void offer(P player, Q query) {
        ready.remove(player);
        incoming.put(player, query);
    }

    boolean isEmpty() {
        return incoming.isEmpty() && ready.isEmpty();
    }

    @FunctionalInterface
    interface Receiver<P, Q, R> {
        /** Return false to retry on the next tick. A null reading means access was denied. */
        boolean accept(P player, Q query, R reading, boolean lastAttempt);
    }

    <B, R> void flush(int tick, BiFunction<P, Q, B> authorize, Function<B, R> inspect,
                      Receiver<P, Q, R> receiver) {
        int phase = Math.floorMod(tick, WINDOW);
        if (phase == 0 && !incoming.isEmpty()) {
            ready.putAll(incoming);
            incoming.clear();
        }
        if (ready.isEmpty()) return;
        // Use the live body object. Runtime IDs can be reused in another dimension.
        var readings = new IdentityHashMap<B, R>();
        ready.entrySet().removeIf(entry -> {
            P player = entry.getKey();
            Q query = entry.getValue();
            B body = authorize.apply(player, query);
            R result = body == null ? null : readings.computeIfAbsent(body, inspect);
            return receiver.accept(player, query, result, phase == WINDOW - 1) || phase == WINDOW - 1;
        });
    }

    void clear() {
        incoming.clear();
        ready.clear();
    }
}
