package io.github.omegau371.trueimpact.storage;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CrackSyncTest {
    private static final CellAddress CELL = CellAddress.at("minecraft:overworld", null, -1, 63, 2);
    private static final int POS = 41;
    private record Packet(int id, int pos, int stage) {}

    private static CrackSync.View<Integer> view(List<Packet> out) {
        return new CrackSync.View<>((id, pos, stage) -> out.add(new Packet(id, pos, stage)));
    }

    @Test
    void decaysFromTheLastHitWithoutCompoundingOrPersistingTheStaticLoad() {
        var hit = new DamageCell(CELL.offset(), "minecraft:glass", "minecraft:glass", "BRITTLE",
                8, 10, 100, 1, 8, 8);
        var crack = new CrackSync.Crack(-1, hit, 0);
        assertEquals(7, crack.progress(100, 60));
        assertEquals(3, crack.progress(160, 60));
        assertEquals(-1, crack.progress(220, 60));
        assertEquals(4, new CrackSync.Crack(-1, hit, .3).progress(220, 60));
        assertEquals(7, crack.progress(100_000, 0));
        assertEquals(9, new CrackSync.Crack(-1, hit, .2).progress(100, 60));
        assertEquals(3, new CrackSync.Crack(-1, null, .4).progress(100_000, 60));
        assertEquals(-1, new CrackSync.Crack(-1, null, 0).progress(100, 60));
    }

    @Test
    void sameStageIsSilentExceptForVanillaKeepAliveAndClearIsIdempotent() {
        List<Packet> out = new ArrayList<>();
        var view = view(out);
        for (int tick = 0; tick <= 300; tick++) view.show(CELL, -10, POS, 3, tick);
        view.show(CELL, -10, POS, 2, 301);
        view.clear(CELL);
        view.clear(CELL);
        assertEquals(List.of(new Packet(-10, POS, 3), new Packet(-10, POS, 3),
                new Packet(-10, POS, 2), new Packet(-10, POS, -1)), out);
    }

    @Test
    void observersAndReconnectHaveIndependentInitialState() {
        List<Packet> first = new ArrayList<>(), second = new ArrayList<>();
        var a = view(first);
        var b = view(second);
        a.show(CELL, -4, POS, 2, 1);
        a.show(CELL, -4, POS, 2, 2);
        b.show(CELL, -4, POS, 2, 2);
        assertEquals(first, second);
        a.clear(CELL);
        a.show(CELL, -4, POS, 2, 4);
        view(second).show(CELL, -4, POS, 2, 4);
        assertEquals(List.of(2, -1, 2), first.stream().map(Packet::stage).toList());
        assertEquals(List.of(2, 2), second.stream().map(Packet::stage).toList());
    }

    @Test
    void dimensionSwitchClearsTheOldConnectionBeforeShowingSameCoordinates() {
        List<Packet> out = new ArrayList<>();
        var view = view(out);
        var nether = CellAddress.at("minecraft:the_nether", null, CELL.x(), CELL.y(), CELL.z());
        view.show(CELL, -9, POS, 4, 1);
        view.clearAll();
        view.clearAll();
        view.show(nether, -9, POS, 4, 2);
        assertEquals(List.of(new Packet(-9, POS, 4), new Packet(-9, POS, -1), new Packet(-9, POS, 4)), out);
    }

    @Test
    void collisionAndPlotReassignmentClearOnlyTheAffectedOverlay() {
        List<Packet> out = new ArrayList<>();
        var view = view(out);
        var other = CellAddress.at("minecraft:overworld", null, -1, 63, 3);
        view.show(CELL, -1, POS, 3, 1);
        view.show(other, -1, POS + 1, 4, 1);
        int allocated = out.get(1).id();
        assertTrue(allocated < 0 && allocated != -1);
        view.show(CELL, -1, POS + 2, 3, 2);
        view.show(other, -1, POS + 1, 4, 2);
        view.clear(other);
        assertEquals(List.of(new Packet(-1, POS, 3), new Packet(allocated, POS + 1, 4),
                new Packet(-1, POS, -1), new Packet(-1, POS + 2, 3),
                new Packet(allocated, POS + 1, -1)), out);
    }
}
