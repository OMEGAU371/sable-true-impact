package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.glue.GlueRule;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GlueDialTest {
    @Test void finiteMajorStopsDescendAndIncludeBothConfigurationEdges() {
        var dial = new GlueDial(127, 4300);
        assertEquals(List.of(4300L, 2000L, 1000L, 500L, 200L, 127L),
                dial.ticks.stream().filter(GlueDial.Tick::major).map(GlueDial.Tick::joules).toList());
        assertEquals(0, dial.ticks.getFirst().position());
        assertEquals(1, dial.ticks.getLast().position());
        for (int i = 1; i < dial.ticks.size(); i++) {
            var prev = dial.ticks.get(i - 1);
            var tick = dial.ticks.get(i);
            assertTrue(prev.joules() > tick.joules());
            assertTrue(prev.position() < tick.position());
            assertEquals(i, dial.closest(tick.position(), false));
        }
    }

    @Test void wheelReachesUnlimitedAndShiftSkipsMinorStops() {
        var dial = new GlueDial(100, 100_000_000);
        assertEquals(0, dial.next(-1, 1, false));
        assertEquals(-1, dial.next(0, -1, true));
        assertEquals(1, dial.next(0, 1, false));
        assertEquals(50_000_000, dial.ticks.get(dial.next(0, 1, true)).joules());
        assertEquals(100_000, dial.ticks.get(dial.closest(.5, true)).joules());
        int last = dial.ticks.size() - 1;
        assertEquals(last, dial.next(last, 1, false));
    }

    @Test void narrowAndVeryLargeRangesHaveNoDuplicateStops() {
        assertEquals(1, new GlueDial(45, 45).ticks.size());
        assertEquals(2, new GlueDial(1, 2).ticks.size());
        var large = new GlueDial(1, GlueRule.MAX_ENERGY);
        assertEquals(GlueRule.MAX_ENERGY, large.ticks.getFirst().joules());
        assertEquals(1, large.ticks.getLast().joules());
        assertEquals(large.ticks.size(), large.ticks.stream().map(GlueDial.Tick::joules).distinct().count());
    }
}
