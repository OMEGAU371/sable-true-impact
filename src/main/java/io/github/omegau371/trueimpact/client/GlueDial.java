package io.github.omegau371.trueimpact.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/** The unlimited stop lives outside this finite, descending logarithmic scale. */
final class GlueDial {
    record Tick(long joules, double position, boolean major) {}
    final List<Tick> ticks;

    GlueDial(long min, long max) {
        var stops = new TreeSet<Long>(Comparator.reverseOrder());
        stops.add(min);
        stops.add(max);
        for (long power = 1; power <= max; power *= 10) {
            for (int multiple : new int[] {1, 2, 5}) {
                long mark = multiple * power;
                if (mark > min && mark < max) stops.add(mark);
            }
        }
        var values = new ArrayList<Tick>();
        long prior = max;
        for (var stop : stops) {
            for (int k = 1; k < 5; k++) {
                long v = prior - (prior - stop) * k / 5;
                if (v < prior && v > stop && v != values.getLast().joules)
                    values.add(new Tick(v, position(v, min, max), false));
            }
            values.add(new Tick(stop, position(stop, min, max), true));
            prior = stop;
        }
        ticks = List.copyOf(values);
    }

    private static double position(long value, long min, long max) {
        if (min == max) return .5;
        return Math.log((double) max / value) / Math.log((double) max / min);
    }

    int closest(double position, boolean majorOnly) {
        int chosen = 0;
        double gap = Double.MAX_VALUE;
        for (int i = 0; i < ticks.size(); i++) {
            var mark = ticks.get(i);
            if (majorOnly && !mark.major) continue;
            double distance = Math.abs(mark.position - position);
            if (distance < gap) {
                gap = distance;
                chosen = i;
            }
        }
        return chosen;
    }

    int next(int index, int step, boolean majorOnly) {
        do {
            index += step;
            if (index < 0) return -1;
            if (index >= ticks.size()) return ticks.size() - 1;
        } while (majorOnly && !ticks.get(index).major);
        return index;
    }
}
