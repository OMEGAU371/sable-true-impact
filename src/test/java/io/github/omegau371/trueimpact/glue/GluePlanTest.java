package io.github.omegau371.trueimpact.glue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GluePlanTest {
    private static final List<GluePlan.Face> MIXED = List.of(new GluePlan.Face(11, 1, 0, 1, 4),
            new GluePlan.Face(11, 3, 1, 1, 2), new GluePlan.Face(14, 5, 2, 1, 2), new GluePlan.Face(20, 3, 3, 1, 2));

    @Test void fillOnlyChangesBareJointsAndReapplyingCostsNothing() {
        var plan = new GluePlan(2, false, false, 1, MIXED);
        assertEquals(new GluePlan.Counts(1, 0, 3, 1), plan.counts());
        assertEquals("ready", plan.status());
        var repeat = new GluePlan(2, false, true, 0, List.of(MIXED.get(2)));
        assertEquals("empty", repeat.status());
        assertEquals(0, repeat.counts().cost());
    }

    @Test void replaceCostsOneUseForTheWholeQuote() {
        var plan = new GluePlan(1, false, true, 1, MIXED);
        assertEquals(new GluePlan.Counts(1, 1, 2, 1), plan.counts());
        assertEquals("ready", plan.status());
        assertEquals("short", new GluePlan(1, false, true, 0, MIXED).status());
        assertEquals("ready", new GluePlan(1, false, true, 2, MIXED).status());
    }

    @Test void survivalCannotWriteEraseOrDowngradeCreativeGlue() {
        for (int tube : new int[]{-1, 0, 3, 4}) {
            var plan = new GluePlan(tube, false, true, 64, MIXED);
            assertEquals("denied", plan.status());
            assertEquals(0, plan.counts().changes());
        }
        for (int tube : new int[]{1, 2}) {
            var plan = new GluePlan(tube, false, true, 64, List.of(MIXED.get(3)));
            assertEquals("empty", plan.status());
            assertEquals(0, plan.counts().changes());
        }
    }

    @Test void creativePlayersCanSwapOrClearAllKindsForFree() {
        for (int tube = 1; tube <= 3; tube++) {
            var plan = new GluePlan(tube, true, true, 0, MIXED);
            assertEquals("ready", plan.status());
            assertEquals(new GluePlan.Counts(1, 2, 1, 0), plan.counts());
        }
        assertEquals(new GluePlan.Counts(0, 3, 1, 0), new GluePlan(0, true, false, 0, MIXED).counts());
    }

    @Test void equalTotalsDoNotAuthorizeStaleFacesCoatingsOrModes() {
        var contacts = new ArrayList<>(MIXED);
        var original = new GluePlan(2, false, false, 64, contacts);
        contacts.set(0, new GluePlan.Face(11, 5, 0, 1, 4));
        var other = new GluePlan(2, false, false, 64, contacts);
        assertEquals(original.counts(), other.counts());
        assertNotEquals(original, other);
        assertEquals(MIXED, original.contacts());
        contacts.set(0, new GluePlan.Face(11, 1, 0, 1, 6));
        assertNotEquals(original, new GluePlan(2, false, false, 64, contacts));
        contacts.set(0, MIXED.getFirst());
        contacts.set(1, new GluePlan.Face(11, 3, 2, 1, 2));
        assertNotEquals(original, new GluePlan(2, false, false, 64, contacts));
        assertNotEquals(original, new GluePlan(2, false, true, 64, MIXED));
        assertNotEquals(original, new GluePlan(2, false, false, 63, MIXED));
    }

    @Test void eachTubeHasItsOwnReachInEveryDirection() {
        assertTrue(GluePlan.fits(1, 9, 9, 9));
        assertFalse(GluePlan.fits(1, 10, 1, 1));
        assertFalse(GluePlan.fits(1, 1, 10, 1));
        assertTrue(GluePlan.fits(2, 16, 16, 16));
        assertFalse(GluePlan.fits(2, 1, 1, 17));
        assertTrue(GluePlan.fits(3, 4096, 16, 4096));
        assertTrue(GluePlan.fits(0, 4096, 16, 4096));
        assertFalse(GluePlan.fits(3, 0, 1, 1));
        assertFalse(GluePlan.fits(3, 4_294_967_296L, 4_294_967_296L, 1));
    }

    @Test void changingACreativeRuleRepaintsAndInvalidatesOldQuotes() {
        var old = MIXED.getLast();
        var limited = new GlueRule(false, 100, GlueRule.SHEAR);
        var paint = new GluePlan(3, true, false, 0, List.of(old), limited);
        assertEquals(new GluePlan.Counts(0, 1, 0, 0), paint.counts());
        var repainted = new GluePlan.Face(old.pos(), old.direction(), 3, 1, 2, limited);
        assertEquals("empty",new GluePlan(3, true, true, 0, List.of(repainted), limited).status());
        assertNotEquals(paint, new GluePlan(3, true, false, 0, List.of(repainted), limited));
        assertNotEquals(paint, new GluePlan(3, true, false, 0, List.of(old)));
    }

    @Test void streamedReceiptsDetectOpposingEditsWithTheSameListHashAndPrice() {
        var first = new GluePlan(3, true, true, 0, List.of(seam(11, 1000), seam(12, 1000)));
        var second = new GluePlan(3, true, true, 0, List.of(seam(11, 1001), seam(12, 969)));
        assertEquals(first.hashCode(), second.hashCode());
        assertEquals(first.counts(), second.counts());
        assertFalse(java.util.Arrays.equals(first.receipt(), second.receipt()));
        assertArrayEquals(first.receipt(), new GluePlan(3, true, true, 0,
                List.of(seam(11, 1000), seam(12, 1000))).receipt());
    }

    private static GluePlan.Face seam(long pos, long joules) {
        return new GluePlan.Face(pos, 1, 3, 4, 5, new GlueRule(false, joules, GlueRule.ALL));
    }

    @Test void streamedReceiptsIncludeBlockStateDirectionCoatingAndNewRule() {
        var original = new GluePlan(3, true, true, 0, MIXED);
        var receipt = original.receipt();
        var contacts = new ArrayList<>(MIXED);
        for (var other : List.of(new GluePlan.Face(11, 1, 0, 4, 4), new GluePlan.Face(11, 1, 0, 1, 5),
                new GluePlan.Face(11, 3, 0, 1, 4), new GluePlan.Face(11, 1, 1, 1, 4))) {
            contacts.set(0, other);
            assertFalse(java.util.Arrays.equals(receipt, new GluePlan(3, true, true, 0, contacts).receipt()));
        }
        var next = new GlueRule(true, 0, GlueRule.DIRECT);
        assertFalse(java.util.Arrays.equals(receipt, new GluePlan(3, true, true, 0, MIXED, next).receipt()));
    }
}
