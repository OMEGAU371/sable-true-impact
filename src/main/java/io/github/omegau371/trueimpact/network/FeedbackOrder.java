package io.github.omegau371.trueimpact.network;

import java.util.ArrayList;
import java.util.function.Predicate;
import java.util.function.ToDoubleBiFunction;

final class FeedbackOrder {
    private FeedbackOrder() {}

    /** Reserve ground and moving breaks separately. A wall behind the nearest
     * corner needs a representative too. Only thin out the oversubscribed side. */
    static <T> T insert(ArrayList<T> list, T b, int index, int limit, Predicate<T> ground,
                           Predicate<T> moving, ToDoubleBiFunction<T,T> separation) {
        list.add(index, b);
        if (list.size() <= limit) return null;
        int keepGround = limit / 3, keepMoving = limit / 2;
        int drop = limit;
        for (int i = 0; i <= limit; i++) {
            T item = list.get(i);
            if (ground.test(item) && keepGround-- > 0) continue;
            if (moving.test(item) && keepMoving-- > 0) continue;
            drop = i;
        }
        T last = list.get(drop);
        var side = ground.test(last) ? ground : moving.test(last) ? moving : null;
        if (side != null) {
            // Keep the better-ranked member of each crowded pair. Outside a
            // four-block neighbourhood, fall back to normal energy/distance order.
            double closest = 16;
            for (int i = drop; i > 0; i--) {
                T low = list.get(i);
                if (!side.test(low)) continue;
                for (int k = 0; k < i; k++) {
                    T high = list.get(k);
                    if (!side.test(high)) continue;
                    double d = separation.applyAsDouble(high, low);
                    if (d < closest) { closest = d; drop = i; }
                }
            }
        }
        return list.remove(drop);
    }
}
