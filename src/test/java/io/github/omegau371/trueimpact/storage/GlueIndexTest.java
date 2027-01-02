package io.github.omegau371.trueimpact.storage;

import io.github.omegau371.trueimpact.glue.GlueRule;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GlueIndexTest {
    private static final String DIM = "minecraft:overworld";
    private final UUID body = UUID.randomUUID();
    private final GlueIndex index = new GlueIndex(DIM);

    @Test void oppositeEndsShareOneEntryEvenAcrossNegativeSectionBoundaries() {
        var high = CellAddress.at(DIM, body, -16, 0, 32);
        for (int axis = 0; axis < 3; axis++) {
            var low = CellAddress.at(DIM, body, axis == 0 ? -17 : -16, axis == 1 ? -1 : 0, axis == 2 ? 31 : 32);
            assertEquals(low, GlueIndex.lower(high, axis, false));
            assertTrue(index.set(GlueIndex.lower(low, axis, true), axis, 1));
            assertFalse(index.set(GlueIndex.lower(high, axis, false), axis, 1));
            assertTrue(index.set(GlueIndex.lower(high, axis, false), axis, 2));
            assertEquals(2, index.get(low, axis));
            assertEquals(0, index.get(high, axis));
        }
        var counts = new ArrayList<Integer>();
        index.save((section, values, rules) -> counts.add(values.length));
        assertEquals(3, counts.size());
        assertTrue(counts.stream().allMatch(count -> count == 1));
    }

    @Test void repaintAndRemovalAreIsolatedByFaceAndBody() {
        var ground = CellAddress.at(DIM, null, 0, 0, 0);
        var local = CellAddress.at(DIM, body, 0, 0, 0);
        assertTrue(index.set(ground, 0, 1));
        assertTrue(index.set(local, 0, 3));
        assertTrue(index.set(local, 1, 3));
        assertTrue(index.set(local, 0, 0));
        assertFalse(index.set(local, 0, 0));
        assertEquals(3, index.get(local, 1));
        assertTrue(index.destroy(body));
        assertFalse(index.destroy(body));
        assertFalse(index.destroy(null));
        assertEquals(1, index.get(ground, 0));
        assertTrue(index.set(ground, 0, 0));
        assertTrue(index.bodies().isEmpty());
    }

    @Test void denseSectionAndDistantTerrainSurviveSnapshotWithoutRuntimeIds() {
        for (int x = -16; x < 0; x++) for (int y = 0; y < 16; y++) for (int z = 16; z < 32; z++) {
            var at = CellAddress.at(DIM, body, x, y, z);
            for (int axis = 0; axis < 3; axis++) assertTrue(index.set(at, axis, (x + y + z + axis) % 3 + 1));
        }
        var far = CellAddress.at(DIM, null, 29_999_999, -64, -29_999_999);
        index.set(far, 2, 3);
        var restored = new GlueIndex(DIM);
        index.save((key, faces, rules) -> {
            assertEquals(DIM, key.dimension());
            assertEquals(key.body() == null ? 1 : 12288, faces.length);
            assertEquals(0, rules.length);
            restored.restore(key.body(), key.x(), key.y(), key.z(), faces);
        });
        assertEquals(3, restored.get(far, 2));
        assertTrue(restored.anyCreative(null));
        assertTrue(restored.anyCreative(body));
        assertTrue(restored.bodies().contains(body));
        for (int x = -16; x < 0; x++) for (int y = 0; y < 16; y++) for (int z = 16; z < 32; z++) {
            for (int axis = 0; axis < 3; axis++) {
                assertEquals((x + y + z + axis) % 3 + 1, restored.get(body, x, y, z, axis));
            }
        }
        assertEquals(0, restored.get(UUID.randomUUID(), -1, 0, 16, 0));
    }

    @Test void creativeCountsFollowRepaintingRemovalAndDestruction() {
        var at = CellAddress.at(DIM, body, 3, 4, 5);
        var earth = CellAddress.at(DIM, null, 1, 2, 3);
        index.set(at, 0, 1);
        assertFalse(index.anyCreative());
        index.set(earth, 0, 3);
        assertFalse(index.anyCreative(body));
        index.set(at, 0, 3);
        index.set(at, 0, 3);
        index.set(at, 1, 3);
        index.set(at, 0, 2);
        assertTrue(index.anyCreative(body));
        index.set(at, 1, 0);
        assertFalse(index.anyCreative(body));
        assertTrue(index.anyCreative(null));
        index.set(at, 2, 3);
        index.destroy(body);
        index.set(earth, 0, 0);
        assertFalse(index.anyCreative());
    }

    @Test void customRulesAreKeyedByFaceAndSurviveReorderedSnapshots() {
        var local = CellAddress.at(DIM, body, -1, -17, 15);
        var full = new GlueRule(false, GlueRule.MAX_ENERGY, GlueRule.ALL);
        var partial = new GlueRule(true, 0, GlueRule.SHOCK | GlueRule.WEIGHT);
        var weakest = new GlueRule(false, 1, GlueRule.DIRECT);
        var terrain = CellAddress.at(DIM, null, -1, -17, 15);
        index.set(local, 0, 3, full);
        index.set(local, 1, 3, partial);
        index.set(local, 2, 3, weakest);
        index.set(terrain, 0, 3, partial);
        var reloaded = new GlueIndex(DIM);
        index.save((key, faces, rules) -> {
            assertEquals(faces.length, rules.length);
            int first = faces[0];
            faces[0] = faces[faces.length - 1];
            faces[faces.length - 1] = first;
            reloaded.restore(key.body(), key.x(), key.y(), key.z(), faces, rules);
        });
        assertEquals(full, reloaded.rule(local, 0));
        assertEquals(partial, reloaded.rule(local, 1));
        assertEquals(weakest, reloaded.rule(local, 2));
        assertEquals(partial, reloaded.rule(terrain, 0));
        assertTrue(reloaded.destroy(body));
        assertEquals(GlueRule.DEFAULT, reloaded.rule(local, 1));
        assertEquals(partial, reloaded.rule(terrain, 0));
    }

    @Test void repaintRollbackAndRemovalDoNotLeakRulesOrChangeCounts() {
        var a = CellAddress.at(DIM, body, 15, 0, 0);
        var b = CellAddress.at(DIM, body, 16, 0, 0);
        var fromB = GlueIndex.lower(b, 0, false);
        var old = new GlueRule(false, 100, GlueRule.DIRECT);
        var next = new GlueRule(false, 100, GlueRule.SHEAR);
        assertTrue(index.set(a, 0, 3, old));
        assertFalse(index.set(fromB, 0, 3, old));
        var saved = index.rule(fromB, 0);
        assertTrue(index.set(fromB, 0, 3, next));
        assertEquals(next, index.rule(a, 0));
        assertTrue(index.set(a, 0, 3, saved));
        assertEquals(old, index.rule(fromB, 0));
        assertTrue(index.set(a, 0, 2, old));
        assertEquals(GlueRule.DEFAULT, index.rule(fromB, 0));
        assertFalse(index.anyCreative());
        assertTrue(index.set(a, 0, 3, next));
        assertTrue(index.set(a, 0, 3, GlueRule.DEFAULT));
        index.save((key, faces, rules) -> assertEquals(0, rules.length));
        assertTrue(index.set(a, 0, 0));
        assertFalse(index.anyCreative());
        assertTrue(index.bodies().isEmpty());
    }

    @Test void maximumPerChannelAndIndependentFlagsUseBothSidesOfSectionBoundaries() {
        var left = CellAddress.at(DIM, body, -1, 0, 0);
        var center = CellAddress.at(DIM, body, 0, 0, 0);
        index.set(left, 0, 3, new GlueRule(false, 100, GlueRule.DIRECT | GlueRule.WEIGHT));
        index.set(center, 2, 3, new GlueRule(false, 300, GlueRule.DIRECT | GlueRule.DETACH));
        index.set(center, 1, 3, new GlueRule(true, 0, GlueRule.SHEAR));
        assertTrue(index.protectedAt(body, 0, 0, 0, GlueRule.DIRECT, 300));
        assertFalse(index.protectedAt(body, 0, 0, 0, GlueRule.DIRECT, 301));
        assertTrue(index.protectedAt(body, 0, 0, 0, GlueRule.WEIGHT, 0));
        assertTrue(index.protectedAt(body, 0, 0, 0, GlueRule.DETACH, 0));
        assertTrue(index.protectedAt(body, 0, 1, 0, GlueRule.SHEAR, 1.0e20));
        assertFalse(index.protectedAt(body, 0, 0, 0, GlueRule.SHOCK, 0));
        assertFalse(index.protectedAt(body, -1, 0, 0, GlueRule.DIRECT, 300));
        assertFalse(index.protectedAt(null, 0, 0, 0, GlueRule.DIRECT, 100));
        index.set(center, 2, 0);
        assertFalse(index.protectedAt(body, 0, 0, 0, GlueRule.DETACH, 0));
        assertFalse(index.protectedAt(body, 0, 0, 0, GlueRule.DIRECT, 101));
        assertTrue(index.protectedAt(body, 0, 0, 0, GlueRule.DIRECT, 100));
    }

    @Test void oldSavesAndInvalidRulesCannotMintASeamOrMigrateToAnOrdinaryOne() {
        var at = CellAddress.at(DIM, null, 0, 0, 0);
        int[] faces = {3 << 14, 2 << 14 | 1 << 12};
        index.restore(null, 0, 0, 0, faces);
        assertEquals(GlueRule.DEFAULT, index.rule(at, 0));
        assertTrue(index.protectedAt(null, 0, 0, 0, GlueRule.DIRECT, 1.0e20));
        long direct = 1L << 14;
        long valid = direct | 10L << 20;
        index.restore(null, 0, 0, 0, faces, direct, valid | 1L << 19, 1L << 20,
                direct | (GlueRule.MAX_ENERGY + 1) << 20, valid | 1L << 12, valid | 2L << 12, -1L);
        assertEquals(GlueRule.DEFAULT, index.rule(at, 0));
        assertEquals(GlueRule.DEFAULT, index.rule(at, 1));
        assertEquals(GlueRule.DEFAULT, index.rule(at, 2));
        assertEquals(2, index.get(at, 1));
        assertEquals(0, index.get(at, 2));
        index.save((key, oldFaces, rules) -> assertEquals(0, rules.length));
    }

    @Test void malformedStorageCannotAliasAnExistingSectionOrCreateProtection() {
        var origin = CellAddress.at(DIM, null, 0, 0, 0);
        index.restore(null, 0, 0, 0, new int[]{-1, 0, 1 << 16, 3 << 12 | 3 << 14});
        index.restore(null, 1 << 22, 0, 0, new int[]{3 << 14});
        assertTrue(index.bodies().isEmpty());
        for (int axis : new int[]{-1, 3, 16}) assertFalse(index.set(origin, axis, 1));
        for (int kind : new int[]{-1, 4, 16}) assertFalse(index.set(origin, 2, kind));
        assertTrue(index.bodies().isEmpty());
    }

    @Test void nearbyUsesSeamCentersAndOnlyTheRequestedGrid() {
        var low = CellAddress.at(DIM, body, -17, 16, -33);
        for (int axis = 0; axis < 3; axis++) index.set(low, axis, axis + 1);
        index.set(CellAddress.at(DIM, null, -17, 16, -33), 0, 3);
        var found = new HashSet<Integer>();
        GlueIndex.Visitor visit = (x, y, z, axis, kind, d2) -> {
            assertEquals(low, CellAddress.at(DIM, body, x, y, z));
            assertEquals(axis + 1, kind);
            assertEquals(axis == 0 ? 0.0 : 0.5, d2);
            assertTrue(found.add(axis));
        };
        index.nearby(body, -16, 16.5, -32.5, 0, visit);
        assertEquals(Set.of(0), found);
        found.clear();
        // Exercise the bounded section lookup as well as the sparse grid traversal.
        for (int i = 1; i <= 32; i++) index.set(CellAddress.at(DIM, body, i * 16, 16, -33), 0, 1);
        index.nearby(body, -16, 16.5, -32.5, 1, visit);
        assertEquals(Set.of(0, 1, 2), found);
    }
}
