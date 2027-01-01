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

    @Test void replaceChargesEachActualChangeAndRejectsTheWholeQuoteIfShort() {
        var plan = new GluePlan(1, false, true, 1, MIXED);
        assertEquals(new GluePlan.Counts(1, 1, 2, 2), plan.counts());
        assertEquals("short", plan.status());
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

    @Test void boundedBeforeVolumeMultiplicationOrIteration() {
        assertTrue(GluePlan.fits(16, 4, 8));
        assertTrue(GluePlan.fits(8, 8, 8));
        assertFalse(GluePlan.fits(9, 8, 8));
        assertFalse(GluePlan.fits(17, 1, 1));
        assertFalse(GluePlan.fits(0, 1, 1));
        assertFalse(GluePlan.fits(4_294_967_296L, 4_294_967_296L, 1));
    }
}
