package io.github.omegau371.trueimpact.stress;

import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.physics.LoadCell;
import io.github.omegau371.trueimpact.physics.RigidMotion;
import io.github.omegau371.trueimpact.stress.StructuralShock.Cell;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ImpactWaveTest {
    @Test void aCoatedFreeEndResistsBothTheIncomingPulseAndItsEchoWithoutDuplicatingWork() {
        var origin = new Cell(0,0,0,MaterialClass.WOOD,true,2000);
        var end = new Cell(1,0,0,MaterialClass.WOOD,true,100);
        var cells = List.of(origin,end);
        for (int kind : List.of(0,1,2,3)) {
            JointReinforcement seam=(x,y,z,a)->x == 0 && y == 0 && z == 0 && a == 0 ? kind : 0;
            for (double work : new double[]{150,210,280}) {
                var wave=ImpactWave.solve(cells,0,0,0,1,0,0,100,work,1,List.of(),seam);
                assertConserved(work,wave);
                double cost = 122 * (kind == 2 ? 2 : kind == 1 ? 1.5 : 1);
                boolean fails = kind != 3 && work*.945 > cost;
                assertEquals(fails ? List.of(end) : List.of(),wave.failures());
                assertEquals(fails ? cost : 0,wave.fractureJ(),1e-8);
            }
            // The same glued voxel remains vulnerable to a direct blow.
            var direct=ImpactWave.solve(cells,1,0,0,-1,0,0,100,150,1,List.of(),seam);
            assertConserved(150,direct);
            assertEquals(kind == 3 ? 0 : 122,direct.fractureJ(),1e-8);
        }
    }

    @Test void simultaneousSourcesOnlyReceiveCreditForTheirOwnFaces() {
        var cells=List.of(new Cell(-1,0,0,MaterialClass.WOOD,true,2000),
                          new Cell(0,0,0,MaterialClass.WOOD,true,100),
                          new Cell(1,0,0,MaterialClass.WOOD,true,2000));
        var contacts=List.of(new LoadCell(-1,0,0,.5,0,0,0),new LoadCell(1,0,0,.5,0,0,0));
        JointReinforcement one=(x,y,z,a)->x == -1 && a == 0 ? 2 : 0;
        var wave=ImpactWave.solve(cells,0,0,0,0,1,0,100,1000,1,contacts,one);
        assertConserved(1000,wave);
        assertEquals(List.of(cells.get(1)),wave.failures());
        // Bare straight beam costs 610 J. Half the pulse crosses a double-strength seam.
        assertEquals(610/(.5 + .5/2),wave.fractureJ(),1e-9);
        var both=ImpactWave.solve(cells,0,0,0,0,1,0,100,1000,1,contacts,(x,y,z,a)->a == 0 ? 2 : 0);
        assertConserved(1000,both);
        assertTrue(both.failures().isEmpty());
    }

    @Test void lockedCellsTransmitTheWaveToAnUnprotectedBranchAtNoFractureCost() {
        var cells=List.of(new Cell(0,0,0,MaterialClass.WOOD,true,1),
                          new Cell(1,0,0,MaterialClass.WOOD,true,1),
                          new Cell(2,0,0,MaterialClass.WOOD,true,10));
        JointReinforcement glue=(x,y,z,a)->x == 0 && y == 0 && z == 0 && a == 0 ? 3 : 0;
        var wave=ImpactWave.solve(cells,0,0,0,1,0,0,100,200,1,List.of(),glue);
        assertConserved(200,wave);
        assertEquals(List.of(cells.getLast()),wave.failures());
        assertEquals(12.2,wave.fractureJ(),1e-9);
    }

    @Test void reinforcedBranchedFramesConserveWorkThroughMergingPulsesAndReflections() {
        List<Cell> wall=new ArrayList<>();
        for (int x=-4;x<=4;x++) for (int y=0;y<5;y++) {
            var material=MaterialClass.values()[Math.floorMod(x+5*y,MaterialClass.values().length)];
            wall.add(new Cell(x,y,0,material,true,100));
        }
        var hits=List.of(new LoadCell(-1,0,0,.5,0,0,0),new LoadCell(1,0,0,.5,0,0,0));
        JointReinforcement glue=(x,y,z,a)->a == 2 || z != 0 ? 0 : Math.floorMod(7*x+3*y+a,7)%4;
        for (double work : new double[]{5,500,5000,50000}) {
            var wave=ImpactWave.solve(wall,0,0,0,0,1,0,50,work,1,hits,glue);
            assertConserved(work,wave);
            for (var c : wave.failures()) assertFalse(glue.protectedAt(c.lx(),c.ly(),c.lz()));
            assertEquals(ImpactWave.solve(wall,0,0,0,0,1,0,50,work,1,hits),
                         ImpactWave.solve(wall,0,0,0,0,1,0,50,work,1,hits,(x,y,z,a)->0));
        }
    }

    private static void assertConserved(double work, ImpactWave.Result result) {
        assertTrue(result.fractureJ() >= 0.0, "fracture must be non-negative");
        assertTrue(result.dissipatedJ() >= 0.0, "damping must be non-negative");
        assertTrue(result.residualJ() >= 0.0, "residual must be non-negative");
        assertEquals(work, result.fractureJ() + result.dissipatedJ() + result.residualJ(),
            1e-6 * Math.max(1.0, work), "wave must strictly conserve energy");
        assertDoesNotThrow(() -> ImpactBudget.consumed(work, result.fractureJ(), result.dissipatedJ(), result.residualJ()));
    }

    @Test
    void energyIsStrictlyConservedAcrossSimpleBranchedAndMultiContactGraphs() {
        // 1. Branched T-frame with mixed materials
        List<Cell> frame = new ArrayList<>();
        for (int y = 0; y <= 6; y++) frame.add(new Cell(0, y, 0, MaterialClass.WOOD, true, 100, 12));
        for (int x = -5; x <= 5; x++) {
            if (x == 0) continue;
            boolean tip = Math.abs(x) == 5;
            frame.add(new Cell(x, 6, 0, tip ? MaterialClass.BRITTLE : MaterialClass.WOOD, !tip, tip ? 45 : 100));
        }
        for (double work : new double[]{50, 500, 3500, 45000, 250000}) {
            var res = ImpactWave.solve(frame, 0, 0, 0, 0, 1, 0, 24.0, work, 1.0, List.of());
            assertConserved(work, res);
        }

        // 2. Multi-contact foundation with LoadCell distribution
        List<Cell> wall = new ArrayList<>();
        List<LoadCell> contacts = new ArrayList<>();
        for (int x = -3; x <= 3; x++) {
            wall.add(new Cell(x, 0, 0, MaterialClass.STONE, true, 500));
            contacts.add(new LoadCell(x, 0, 0, 1.0 / 7.0, x, -1, 0));
            for (int y = 1; y <= 4; y++) {
                boolean glass = y == 2 && Math.abs(x) == 2;
                wall.add(new Cell(x, y, 0, glass ? MaterialClass.BRITTLE : MaterialClass.WOOD, !glass, glass ? 45 : 100));
            }
        }
        var flat = ImpactWave.solve(wall, 0, 0, 0, 0, 1, 0, 24.0, 22000.0, 1.0, contacts);
        assertConserved(22000.0, flat);
        assertFalse(flat.failures().isEmpty(), "multi-contact impact should propagate upward into windows");
    }

    @Test
    void remainingEnergyContinuesBeyondBrokenCell() {
        // Impact at (0,0,0) -> brittle pane at (1,0,0) breaks -> remaining energy travels through
        // stone connector (2,0,0) to shatter brittle pane at (3,0,0).
        List<Cell> line = List.of(
            new Cell(0, 0, 0, MaterialClass.METAL, true, 1800),
            new Cell(1, 0, 0, MaterialClass.BRITTLE, false, 45),
            new Cell(2, 0, 0, MaterialClass.STONE, true, 500),
            new Cell(3, 0, 0, MaterialClass.BRITTLE, false, 45)
        );
        var res = ImpactWave.solve(line, 0, 0, 0, 1, 0, 0, 20.0, 1500.0, 1.0, List.of());
        assertConserved(1500.0, res);
        assertTrue(res.failures().contains(line.get(1)), "near glass breaks");
        assertTrue(res.failures().contains(line.get(3)), "far glass breaks from remaining energy past first fracture");
        assertFalse(res.failures().contains(line.get(0)), "metal striker survives");
    }

    @Test
    void branchForkSplitsEnergyWithoutCreatingWork() {
        // Symmetric 2-branch fork from (0,0,0): both branches end in brittle blocks at depth 2.
        // Total budget = 80 J: enough to shatter at most one branch if concentrated, or both only if
        // sum of costs + damping <= 80 J. Fracture + damping can NEVER exceed 80 J.
        List<Cell> fork = List.of(
            new Cell(0, 0, 0, MaterialClass.METAL, true, 1800),
            new Cell(1, 0, 0, MaterialClass.METAL, true, 1800),
            new Cell(1, 1, 0, MaterialClass.WOOD, true, 100),
            new Cell(1, -1, 0, MaterialClass.WOOD, true, 100),
            new Cell(2, 1, 0, MaterialClass.BRITTLE, false, 45),
            new Cell(2, -1, 0, MaterialClass.BRITTLE, false, 45)
        );
        var res = ImpactWave.solve(fork, 0, 0, 0, 1, 0, 0, 24.0, 80.0, 1.0, List.of());
        assertConserved(80.0, res);
        assertTrue(res.fractureJ() + res.dissipatedJ() <= 80.0 + 1e-9);
    }

    @Test
    void roofStrikePropagatesDownColumnsAndShattersDistantWindows() {
        // Roof struck from above at (0,5,0): wave travels down roof -> corner pillars -> side windows
        // and pillar bases, conserving 100% of energy.
        List<Cell> house = new ArrayList<>();
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                house.add(new Cell(x, 0, z, MaterialClass.STONE, true, 500));
                if (Math.abs(x) == 4 || Math.abs(z) == 4) {
                    boolean corner = Math.abs(x) == 4 && Math.abs(z) == 4;
                    for (int y = 1; y <= 4; y++) {
                        boolean window = !corner && y == 2;
                        house.add(new Cell(x, y, z,
                            window ? MaterialClass.BRITTLE : MaterialClass.WOOD,
                            !window,
                            window ? 45 : 100,
                            corner ? 12 : 0));
                    }
                }
                house.add(new Cell(x, 5, z, MaterialClass.WOOD, false, 100));
            }
        }
        var res = ImpactWave.solve(house, 0, 5, 0, 0, -1, 0, 24.0, 45000.0, 1.0, List.of());
        assertConserved(45000.0, res);
        long brokenWindows = res.failures().stream().filter(c -> c.material() == MaterialClass.BRITTLE).count();
        long brokenPillarBases = res.failures().stream()
            .filter(c -> c.axisMask() == 12 && c.ly() == 1).count();
        assertTrue(brokenWindows >= 8, "distant windows should shatter from roof strike (" + brokenWindows + ")");
        assertTrue(brokenPillarBases >= 1, "pillar base joints should fail under roof impact (" + brokenPillarBases + ")");
    }

    @Test
    void groundedFloorSlabDeliversInteriorWorkIntoWalls() {
        // Same 290-block house as the in-game fixture, dropped flat: all 81 floor cells touch soil.
        List<Cell> house = new ArrayList<>();
        List<LoadCell> contacts = new ArrayList<>();
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                house.add(new Cell(x, 0, z, MaterialClass.STONE, true, 500));
                contacts.add(new LoadCell(x, 0, z, 1.0 / 81.0, x, -1, z));
                if (Math.abs(x) == 4 || Math.abs(z) == 4) {
                    boolean corner = Math.abs(x) == 4 && Math.abs(z) == 4;
                    for (int y = 1; y <= 4; y++) {
                        boolean glass = !corner && y == 2;
                        house.add(new Cell(x, y, z, glass ? MaterialClass.BRITTLE : MaterialClass.WOOD,
                            !glass, glass ? 45 : 100, corner ? 12 : 0));
                    }
                }
                house.add(new Cell(x, 5, z, MaterialClass.WOOD, false, 100));
            }
        }
        double work = 41457.5;
        var res = ImpactWave.solve(house, 0, 0, 0, 0, 1, 0, 24.9, work, 1.0, contacts);
        assertConserved(work, res);
        long walls = res.failures().stream().filter(c -> c.material() == MaterialClass.WOOD && c.fullCube()).count();
        long interiorStone = res.failures().stream()
            .filter(c -> c.material() == MaterialClass.STONE && Math.abs(c.lx()) < 4 && Math.abs(c.lz()) < 4).count();
        assertTrue(res.residualJ() < 0.5 * work, "interior slab work must reach the walls, residual=" + res.residualJ());
        assertTrue(walls >= 20, "timber walls should fail, not just the glass (" + walls + ")");
        assertEquals(0, interiorStone, "interior stone foundation slab survives intact as a core piece");
    }

    @Test
    void echoSpallsSurvivingBoundaryWithoutCrossingOpenedCrack() {
        // Metal beam transmitting to a heavy high-strength wall with a brittle block behind an opened gap.
        // Forward sweep breaks the brittle cell at x=1; return echo from the beam must NOT jump across x=1.
        List<Cell> line = List.of(
            new Cell(0, 0, 0, MaterialClass.METAL, true, 1800),
            new Cell(1, 0, 0, MaterialClass.BRITTLE, false, 45),
            new Cell(2, 0, 0, MaterialClass.METAL, true, 1800),
            new Cell(3, 0, 0, MaterialClass.HIGH_STRENGTH, true, 4000)
        );
        var res = ImpactWave.solve(line, 0, 0, 0, 1, 0, 0, 24.0, 1200.0, 1.0, List.of());
        assertConserved(1200.0, res);
        assertTrue(res.failures().contains(line.get(1)));
        assertFalse(res.failures().contains(line.get(0)));
        assertFalse(res.failures().contains(line.get(3)));
    }

    @Test
    void structureVsStructureClosingSpeedTriggersEvenOnStationaryTarget() {
        var stationary = new RigidMotion(0, 0, 0, 0, 0, 0, 0, 0, 0);
        var roofHit = new DeferredSublevelDamageEvent(
            0, "minecraft:overworld", 2, 0, 5, 0, 45000, 0, 1, 0,
            Double.NaN, Double.NaN, Double.NaN, 0, 1, 0, 200, 1, 0, 0, 0,
            stationary, List.of(), true, 24.0);
        assertEquals(24.0, StructuralShock.effectiveCrashSpeed(roofHit), 1e-9);
        assertTrue(StructuralShock.qualifies(StructuralShock.effectiveCrashSpeed(roofHit), 45000));

        var graze = new DeferredSublevelDamageEvent(
            0, "minecraft:overworld", 2, 0, 5, 0, 45000, 0, 1, 0,
            Double.NaN, Double.NaN, Double.NaN, 0, 1, 0, 200, 1, 0, 0, 0,
            stationary, List.of(), false, 2.0);
        assertEquals(2.0, StructuralShock.effectiveCrashSpeed(graze), 1e-9);
        assertFalse(StructuralShock.qualifies(StructuralShock.effectiveCrashSpeed(graze), 45000));
    }
}
