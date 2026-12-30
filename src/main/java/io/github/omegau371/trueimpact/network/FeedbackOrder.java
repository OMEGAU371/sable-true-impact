package io.github.omegau371.trueimpact.network;

import java.util.ArrayList;
import java.util.function.Predicate;

final class FeedbackOrder {
    private FeedbackOrder() {}

    /** A breaking striker can outrank every cell of the floor. Keep the best few ground hits too. */
    static <T> void insert(ArrayList<T> list, T b, int index, int limit, Predicate<T> terrainBreak) {
        if (index >= limit && !terrainBreak.test(b)) return;
        list.add(index, b);
        if (list.size() <= limit) return;
        int drop = limit;
        if (terrainBreak.test(list.getLast())) {
            int quota = limit / 3;
            int lastOther = -1;
            for (int i = limit; i >= 0 && quota >= 0; i--) {
                if (terrainBreak.test(list.get(i))) quota--;
                else if (lastOther < 0) lastOther = i;
            }
            if (quota >= 0 && lastOther >= 0) drop = lastOther;
        }
        list.remove(drop);
    }
}
