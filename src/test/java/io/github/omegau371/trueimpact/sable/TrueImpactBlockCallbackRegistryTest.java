package io.github.omegau371.trueimpact.sable;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the world-block victim registry.
 * No Minecraft runtime required.
 *
 * <p>Regression cover for the plot-side filter. Sable fires every collision twice with pos/otherPos
 * swapped — one contact on the moving structure's plot, one on the world block it hit — and this
 * registry feeds Path 1, which damages blocks with world thresholds. Admitting the plot side made a
 * structure shatter itself on contact instead of the terrain it struck.
 *
 * <p>An earlier revision tried to separate the sides with a coordinate-range constant
 * ({@code MAX_WORLD_COORD = 3e7}). That premise was wrong and the constant is gone: plot coords sit at
 * ~2.05e7, inside the +/-3e7 world border, and GameTest arenas drift across the same range.
 */
class TrueImpactBlockCallbackRegistryTest {

    /** Plot centre one of the GameTest sublevels reported (global_plot=10000,10092; origin = index * 2048). */
    private static final int PLOT_CENTER_X = 20481024;
    private static final int PLOT_CENTER_Z = 20669440;

    @BeforeEach
    void resetBefore() {
        TrueImpactBlockCallbackRegistry.clear();
        TrueImpactBlockCallbackRegistry.addPlotCenter(PLOT_CENTER_X, PLOT_CENTER_Z);
    }

    // -- world coords are recorded -------------------------------------------------

    @Test
    void records_ordinary_world_pos() {
        TrueImpactBlockCallbackRegistry.record(5, 64, 5, "minecraft:stone", 10.0);
        assertTrue(TrueImpactBlockCallbackRegistry.hasContacts());
    }

    @Test
    void records_gametest_arena_pos() {
        // Arena coords drift run to run; this one was measured at -1.22e7.
        TrueImpactBlockCallbackRegistry.record(-12218373, 60, 7787796, "minecraft:glass", 12.5);
        List<TrueImpactBlockCallbackRegistry.BlockContact> contacts = TrueImpactBlockCallbackRegistry.snapshotAndClear();
        assertEquals(1, contacts.size());
        assertEquals("minecraft:glass", contacts.get(0).blockId());
    }

    @Test
    void records_pos_at_exact_world_border() {
        TrueImpactBlockCallbackRegistry.record(30000000, 64, -30000000, "minecraft:stone", 1.0);
        assertTrue(TrueImpactBlockCallbackRegistry.hasContacts());
    }

    // -- plot side is rejected -----------------------------------------------------

    @Test
    void rejects_pos_inside_a_plot() {
        // The measured case: plot blocks land at centre+8 on both axes.
        TrueImpactBlockCallbackRegistry.record(PLOT_CENTER_X + 8, 128, PLOT_CENTER_Z + 8, "minecraft:iron_block", 50.0);
        assertFalse(TrueImpactBlockCallbackRegistry.hasContacts());
    }

    @Test
    void rejects_pos_at_the_plot_centre() {
        TrueImpactBlockCallbackRegistry.record(PLOT_CENTER_X, 128, PLOT_CENTER_Z, "minecraft:stone", 50.0);
        assertFalse(TrueImpactBlockCallbackRegistry.hasContacts());
    }

    @Test
    void rejects_pos_near_the_plot_edge_but_still_inside() {
        TrueImpactBlockCallbackRegistry.record(PLOT_CENTER_X + 1023, 128, PLOT_CENTER_Z - 1023, "minecraft:stone", 50.0);
        assertFalse(TrueImpactBlockCallbackRegistry.hasContacts());
    }

    @Test
    void rejects_with_no_plot_centres_known_only_when_none_registered() {
        TrueImpactBlockCallbackRegistry.clear();
        // Nothing is known about plots, so the block is treated as world-side rather than dropped.
        TrueImpactBlockCallbackRegistry.record(PLOT_CENTER_X + 8, 128, PLOT_CENTER_Z + 8, "minecraft:stone", 1.0);
        assertTrue(TrueImpactBlockCallbackRegistry.hasContacts());
    }

    // -- the filter needs BOTH axes inside -----------------------------------------

    @Test
    void records_pos_just_outside_a_plot_on_x() {
        TrueImpactBlockCallbackRegistry.record(PLOT_CENTER_X + 1024, 128, PLOT_CENTER_Z, "minecraft:stone", 1.0);
        assertTrue(TrueImpactBlockCallbackRegistry.hasContacts());
    }

    @Test
    void records_pos_inside_a_plot_on_x_but_outside_on_z() {
        TrueImpactBlockCallbackRegistry.record(PLOT_CENTER_X + 8, 128, PLOT_CENTER_Z + 1024, "minecraft:stone", 1.0);
        assertTrue(TrueImpactBlockCallbackRegistry.hasContacts());
    }

    @Test
    void records_pos_outside_every_plot() {
        TrueImpactBlockCallbackRegistry.record(PLOT_CENTER_X + 5000, 128, PLOT_CENTER_Z, "minecraft:stone", 1.0);
        assertTrue(TrueImpactBlockCallbackRegistry.hasContacts());
    }

    // -- plot centres share the buffer's lifetime ----------------------------------

    @Test
    void clear_drops_plot_centres() {
        TrueImpactBlockCallbackRegistry.clear();
        TrueImpactBlockCallbackRegistry.record(PLOT_CENTER_X + 8, 128, PLOT_CENTER_Z + 8, "minecraft:stone", 1.0);
        assertTrue(TrueImpactBlockCallbackRegistry.hasContacts());
    }

    @Test
    void snapshot_does_not_drop_plot_centres() {
        // snapshotAndClear drains world contacts mid-tick; the plot centres must survive it, because the
        // rest of the same tick still has to classify more callbacks.
        TrueImpactBlockCallbackRegistry.snapshotAndClear();
        TrueImpactBlockCallbackRegistry.record(PLOT_CENTER_X + 8, 128, PLOT_CENTER_Z + 8, "minecraft:stone", 1.0);
        assertFalse(TrueImpactBlockCallbackRegistry.hasContacts());
    }

    // -- key packing must not alias the coords the registry admits -----------------

    @Test
    void does_not_collide_positions_4194304_apart() {
        // The old 22-bit packing aliased these two together.
        TrueImpactBlockCallbackRegistry.record(100, 64, 100, "minecraft:stone", 1.0);
        TrueImpactBlockCallbackRegistry.record(100 + 4194304, 64, 100, "minecraft:stone", 1.0);
        assertEquals(2, TrueImpactBlockCallbackRegistry.snapshotAndClear().size());
    }

    @Test
    void keeps_negatives_apart_from_their_positive_twins() {
        TrueImpactBlockCallbackRegistry.record(-20000000, 64, -20000000, "minecraft:stone", 1.0);
        TrueImpactBlockCallbackRegistry.record(20000000, 64, 20000000, "minecraft:dirt", 1.0);
        assertEquals(2, TrueImpactBlockCallbackRegistry.snapshotAndClear().size());
    }

    // -- dedup by pos, keep the fastest ---------------------------------------------

    @Test
    void keeps_highest_speed_for_same_pos() {
        TrueImpactBlockCallbackRegistry.record(1, 2, 3, "minecraft:stone", 5.0);
        TrueImpactBlockCallbackRegistry.record(1, 2, 3, "minecraft:stone", 9.0);
        TrueImpactBlockCallbackRegistry.record(1, 2, 3, "minecraft:stone", 3.0);
        List<TrueImpactBlockCallbackRegistry.BlockContact> contacts = TrueImpactBlockCallbackRegistry.snapshotAndClear();
        assertEquals(1, contacts.size());
        assertEquals(9.0, contacts.get(0).speed(), 1e-9);
    }

    @Test
    void snapshot_clears_the_buffer() {
        TrueImpactBlockCallbackRegistry.record(1, 2, 3, "minecraft:stone", 5.0);
        assertEquals(1, TrueImpactBlockCallbackRegistry.snapshotAndClear().size());
        assertFalse(TrueImpactBlockCallbackRegistry.hasContacts());
    }
}
