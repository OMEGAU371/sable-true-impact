package io.github.omegau371.trueimpact.damage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for SublevelDamageAccumulator (Phase 3A physics-structure block damage).
 *
 * effectiveJ = min(kImpact, breakThresholdJ). No Minecraft runtime required.
 */
class SublevelDamageAccumulatorTest {

    private static final double STONE_BREAK_J = 490.0;

    @BeforeEach
    void reset() {
        SublevelDamageAccumulator.clear();
        ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION = true;
        ImpactRuntimeConfig.SUBLEVEL_ELASTIC_FLOOR = 0.0;
        ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS = 0;
    }

    @AfterEach
    void restoreConfig() {
        ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION = true;
        ImpactRuntimeConfig.SUBLEVEL_ELASTIC_FLOOR = 0.2;
        ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS = 60;
    }

    @Test
    void sameRuntimeIdAndLocalCoordinatesHaveIndependentDamageAndCrackProgress() {
        var stone = MaterialThresholdProfile.MaterialClass.STONE;
        var overworld = SublevelDamageAccumulator.accumulate(5, 1, -2, 3, stone, 350, STONE_BREAK_J, 1L);
        var nether = SublevelDamageAccumulator.accumulate("minecraft:the_nether", 5, 1, -2, 3, stone, 200, STONE_BREAK_J, 1L);
        assertEquals(new SublevelDamageAccumulator.AccKey(5, 1, -2, 3, stone), overworld.key());
        assertEquals("minecraft:overworld", overworld.key().levelKey());
        assertNotEquals(overworld.key(), nether.key());
        assertEquals(200, nether.accumulatedJ());
        assertEquals(1, nether.hitCount());
        assertEquals(7, SublevelDamageAccumulator.monotonicProgress(overworld.key(), 7));
        assertEquals(2, SublevelDamageAccumulator.monotonicProgress(nether.key(), 2));
        assertEquals(7, SublevelDamageAccumulator.monotonicProgress(overworld.key(), 3));
        SublevelDamageAccumulator.removeEntry(nether.key());
        assertNull(SublevelDamageAccumulator.getSnapshot("minecraft:the_nether", 5, 1, -2, 3, stone));
        assertEquals(overworld, SublevelDamageAccumulator.getSnapshot("minecraft:overworld", 5, 1, -2, 3, stone));
    }

    @Test
    void switchingCoverBackDoesNotReviveCracksOrClearOtherDimensions() {
        var wood = MaterialThresholdProfile.MaterialClass.WOOD;
        var stone = MaterialThresholdProfile.MaterialClass.STONE;
        String level = "test:shipyard";
        String oak = "create:copycat_panel|minecraft:oak_log";
        String rock = "create:copycat_panel|minecraft:stone";
        var local = SublevelDamageAccumulator.accumulate(3, -4, 1, 1, wood, 60, 100, 1L, oak);
        var a = SublevelDamageAccumulator.accumulate(level, 3, -4, 1, 1, wood, 60, 100, 1L, oak);
        var cleared = new java.util.ArrayList<Integer>();
        SublevelDamageAccumulator.monotonicProgress(a.key(), 6);
        SublevelDamageAccumulator.resetChangedCover(level, 3, -4, 1, 1, rock, cleared::add);
        var b = SublevelDamageAccumulator.accumulate(level, 3, -4, 1, 1, stone, 200, STONE_BREAK_J, 2L, rock);
        SublevelDamageAccumulator.resetChangedCover(level, 3, -4, 1, 1, oak, cleared::add);
        var fresh = SublevelDamageAccumulator.accumulate(level, 3, -4, 1, 1, wood, 20, 100, 3L, oak);
        assertEquals(java.util.List.of(SublevelDamageAccumulator.fakeBreakerIdFor(a.key()),
                SublevelDamageAccumulator.fakeBreakerIdFor(b.key())), cleared);
        assertEquals(1, fresh.hitCount());
        assertEquals(20, fresh.accumulatedJ());
        assertEquals(1, SublevelDamageAccumulator.monotonicProgress(fresh.key(), 1));
        assertEquals(local, SublevelDamageAccumulator.getSnapshot(3, -4, 1, 1, wood));
    }

    @Test
    void clearRuntimeIdOnlyAffectsTargetDimensionAndBody() {
        var wood = MaterialThresholdProfile.MaterialClass.WOOD;
        String level = "test:hangar";
        SublevelDamageAccumulator.accumulate(3, 0, 0, 0, wood, 40, 100);
        var a = SublevelDamageAccumulator.accumulate(level, 3, 0, 0, 0, wood, 40, 100);
        var b = SublevelDamageAccumulator.accumulate(level, 4, 0, 0, 0, wood, 40, 100);
        SublevelDamageAccumulator.clearForRuntimeId(3);
        assertNull(SublevelDamageAccumulator.getSnapshot(3, 0, 0, 0, wood));
        assertEquals(a, SublevelDamageAccumulator.getSnapshot(level, 3, 0, 0, 0, wood));
        SublevelDamageAccumulator.clearForRuntimeId(level, 3);
        assertNull(SublevelDamageAccumulator.getSnapshot(level, 3, 0, 0, 0, wood));
        assertEquals(b, SublevelDamageAccumulator.getSnapshot(level, 4, 0, 0, 0, wood));
    }

    @Test
    void changedCoverClearsOtherMaterialAndOverlayOnlyAtMatchingPosition() {
        var stone = MaterialThresholdProfile.MaterialClass.STONE;
        String old = "create:copycat_panel|minecraft:stone";
        var hit = SublevelDamageAccumulator.accumulate(3, 2, -1, 4, stone, 350, STONE_BREAK_J, 1L, old);
        SublevelDamageAccumulator.accumulate(4, 2, -1, 4, stone, 350, STONE_BREAK_J, 1L, old);
        SublevelDamageAccumulator.accumulate(3, 2, -1, 5, stone, 350, STONE_BREAK_J, 1L, old);
        var cleared = new java.util.ArrayList<Integer>();

        SublevelDamageAccumulator.resetChangedCover(3, 2, -1, 4, "create:copycat_panel|minecraft:oak_log", cleared::add);

        assertEquals(java.util.List.of(SublevelDamageAccumulator.fakeBreakerIdFor(hit.key())), cleared);
        assertNull(SublevelDamageAccumulator.getSnapshot(3, 2, -1, 4, stone));
        assertNotNull(SublevelDamageAccumulator.getSnapshot(4, 2, -1, 4, stone));
        assertNotNull(SublevelDamageAccumulator.getSnapshot(3, 2, -1, 5, stone));
    }

    @Test
    void unchangedCoverRetainsDamageButDifferentCoverOfSameClassResetsIt() {
        var wood = MaterialThresholdProfile.MaterialClass.WOOD;
        String oak = "create:copycat_panel|minecraft:oak_log";
        String birch = "create:copycat_panel|minecraft:birch_log";
        var hit = SublevelDamageAccumulator.accumulate(3, 0, 0, 0, wood, 60, 100, 1L, oak);
        var cleared = new java.util.ArrayList<Integer>();

        SublevelDamageAccumulator.resetChangedCover(3, 0, 0, 0, oak, cleared::add);
        assertTrue(cleared.isEmpty());
        assertEquals(hit, SublevelDamageAccumulator.getSnapshot(3, 0, 0, 0, wood));
        SublevelDamageAccumulator.resetChangedCover(3, 0, 0, 0, birch, cleared::add);
        var next = SublevelDamageAccumulator.accumulate(3, 0, 0, 0, wood, 60, 100, 2L, birch);
        assertEquals(1, next.hitCount());
        assertEquals(60, next.accumulatedJ());
        assertEquals(1, cleared.size());
    }

    @Test
    void removedCoverClearsOldCracksOnceEvenWithoutAnotherHit() {
        var wood = MaterialThresholdProfile.MaterialClass.WOOD;
        SublevelDamageAccumulator.accumulate(1, 0, 0, 0, wood, 60, 100, 1L, "create:copycat_panel|minecraft:oak_log");
        var cleared = new java.util.ArrayList<Integer>();
        SublevelDamageAccumulator.resetChangedCover(1, 0, 0, 0, null, cleared::add);
        SublevelDamageAccumulator.resetChangedCover(1, 0, 0, 0, null, cleared::add);
        assertEquals(1, cleared.size());
        assertNull(SublevelDamageAccumulator.getSnapshot(1, 0, 0, 0, wood));
    }

    // -- basic accumulation (mirrors BlockDamageAccumulatorTest) -------------------

    @Test
    void repeated_hits_accumulate_and_reach_critical() {
        SublevelDamageAccumulator.accumulate(1, 0, 0, 0,
                MaterialThresholdProfile.MaterialClass.STONE, 200.0, STONE_BREAK_J, 1L);
        SublevelDamageAccumulator.accumulate(1, 0, 0, 0,
                MaterialThresholdProfile.MaterialClass.STONE, 200.0, STONE_BREAK_J, 2L);
        SublevelDamageAccumulator.Snapshot snap = SublevelDamageAccumulator.accumulate(1, 0, 0, 0,
                MaterialThresholdProfile.MaterialClass.STONE, 200.0, STONE_BREAK_J, 3L);

        assertEquals(DamageState.CRITICAL, snap.damageState(), "200*3=600 > 490J threshold");
        assertEquals(3, snap.hitCount());
    }

    @Test
    void single_hit_below_elastic_floor_causes_zero_damage() {
        ImpactRuntimeConfig.SUBLEVEL_ELASTIC_FLOOR = 0.2;
        // floor = 0.2*490 = 98J. A 50J hit is purely elastic -- no entry created.
        SublevelDamageAccumulator.Snapshot snap = SublevelDamageAccumulator.accumulate(1, 0, 0, 0,
                MaterialThresholdProfile.MaterialClass.STONE, 50.0, STONE_BREAK_J, 1L);

        assertEquals(DamageState.INTACT, snap.damageState());
        assertEquals(0, snap.hitCount());
        assertNull(SublevelDamageAccumulator.getSnapshot(1, 0, 0, 0,
                MaterialThresholdProfile.MaterialClass.STONE));
    }

    // -- single-hit mode (ENABLE_DAMAGE_ACCUMULATION = false) -----------------------

    @org.junit.jupiter.api.Nested
    class SingleHitMode {
        @BeforeEach
        void disableAccumulation() {
            ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION = false;
        }

        @Test
        void single_hit_at_or_above_threshold_reaches_critical_immediately() {
            SublevelDamageAccumulator.Snapshot snap = SublevelDamageAccumulator.accumulate(1, 0, 0, 0,
                    MaterialThresholdProfile.MaterialClass.STONE, STONE_BREAK_J, STONE_BREAK_J, 1L);

            assertEquals(DamageState.CRITICAL, snap.damageState());
            assertEquals(1.0, snap.ratio(), 0.001);
            assertEquals(1, snap.hitCount());
            assertNull(SublevelDamageAccumulator.getSnapshot(1, 0, 0, 0,
                            MaterialThresholdProfile.MaterialClass.STONE),
                    "single-hit mode must never persist an entry");
        }

        @Test
        void repeated_sub_threshold_hits_never_accumulate() {
            // Ten 300J hits on a 490J-threshold block: 10*300=3000J would blow past the
            // threshold if accumulating. It must not -- each hit is judged alone.
            SublevelDamageAccumulator.Snapshot snap = null;
            for (long t = 1; t <= 10; t++) {
                snap = SublevelDamageAccumulator.accumulate(1, 0, 0, 0,
                        MaterialThresholdProfile.MaterialClass.STONE, 300.0, STONE_BREAK_J, t);
            }
            assertNotNull(snap);
            assertNotEquals(DamageState.CRITICAL, snap.damageState(),
                    "single 300J hit alone (ratio~0.61) must never reach CRITICAL");
            assertEquals(1, snap.hitCount(), "no carry-over between hits");
        }

        @Test
        void stale_entry_from_accumulation_mode_is_cleared_on_switch() {
            ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION = true;
            SublevelDamageAccumulator.accumulate(1, 0, 0, 0,
                    MaterialThresholdProfile.MaterialClass.STONE, 400.0, STONE_BREAK_J, 1L);
            assertNotNull(SublevelDamageAccumulator.getSnapshot(1, 0, 0, 0,
                    MaterialThresholdProfile.MaterialClass.STONE));

            ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION = false;
            SublevelDamageAccumulator.Snapshot snap = SublevelDamageAccumulator.accumulate(1, 0, 0, 0,
                    MaterialThresholdProfile.MaterialClass.STONE, 100.0, STONE_BREAK_J, 2L);

            assertNotEquals(DamageState.CRITICAL, snap.damageState(), "100J alone, no leftover 400J from before");
            assertNull(SublevelDamageAccumulator.getSnapshot(1, 0, 0, 0,
                    MaterialThresholdProfile.MaterialClass.STONE), "stale entry must be cleared");
        }
    }
}
