package io.github.omegau371.trueimpact.physics;

import java.util.HashSet;
import java.util.Set;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProjectedFaceTest {
   private record Cell(int u, int v) {}
   private static final RigidMotion STILL = new RigidMotion(0, 0, 0, 0, 0, 0, 0, 0, 0);
   private static final double TICK = .05;

   private static ProjectedFace aligned(int normal, double x, double y, double z) {
      return new ProjectedFace(new Vector3d(x, y, z), new Vector3d(1, 0, 0),
         new Vector3d(0, 1, 0), new Vector3d(0, 0, 1), normal);
   }

   private static Set<Cell> cells(ProjectedFace face, int x, int y, int z, RigidMotion motion) {
      assertTrue(face.valid());
      var result = new HashSet<Cell>();
      face.project(x, y, z, motion, TICK, (u, v) -> {
         var cell = new Cell(u, v);
         assertTrue(result.add(cell), () -> "Duplicate visit for one voxel at " + cell);
      });
      return result;
   }

   @Test void quarterTurnMapsSignedLocalAxesToEachTerrainPlane() {
      // Local (2, -3, 5) has world centre (15.5, -6.5, 4.5).
      var expected = new Cell[]{new Cell(-7, 4), new Cell(4, 15), new Cell(15, -7)};
      for (int normal = 0; normal < 3; normal++) {
         var face = new ProjectedFace(new Vector3d(10, -4, 7), new Vector3d(0, 0, -1),
            new Vector3d(0, 1, 0), new Vector3d(1, 0, 0), normal);
         assertEquals(Set.of(expected[normal]), cells(face, 2, -3, 5, STILL));
      }
   }

   @Test void pitchedBlockProjectsItsHeightOntoTheFloor() {
      double q = Math.sqrt(.5);
      var face = new ProjectedFace(new Vector3d(0, 0, .5 - q), new Vector3d(1, 0, 0),
         new Vector3d(0, q, q), new Vector3d(0, -q, q), 1);
      assertEquals(Set.of(new Cell(-1, 0), new Cell(0, 0), new Cell(1, 0)),
         cells(face, 0, 0, 0, STILL));
   }

   @Test void rotatedThreeByThreeCoversTheDiamondEvenAtTheWorldBorder() {
      double q = Math.sqrt(.5);
      for (int x : new int[]{0, -28_000_000, 28_000_000}) {
         int z = -x;
         var face = new ProjectedFace(new Vector3d(x + .5, 75, z + .5 - q),
            new Vector3d(q, 0, q), new Vector3d(0, 1, 0), new Vector3d(-q, 0, q), 1);
         var actual = new HashSet<Cell>();
         for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            actual.addAll(cells(face, i, 0, j, STILL));
         }
         // The half diagonal is 3/sqrt(2). It clips all four sides of the
         // outer ring, but the nearest point of each corner is 3 units away in L1.
         var expected = new HashSet<Cell>();
         for (int u = -2; u <= 2; u++) for (int v = -2; v <= 2; v++) {
            if (Math.abs(u) + Math.abs(v) < 4) expected.add(new Cell(z + u, x + v));
         }
         assertEquals(expected, actual);
      }
   }

   @Test void spinningPlateSweepsOppositeCornersInOppositeDirections() {
      var face = aligned(1, 0, 0, 0);
      var spin = new RigidMotion(.5, .5, .5, 0, -100, 0, 0, 10, 0);
      assertEquals(Set.of(new Cell(0, 0)), cells(face, 0, 0, 0, spin));
      var swept = new HashSet<Cell>();
      for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
         swept.addAll(cells(face, x, 0, z, spin));
      }
      var expected = new HashSet<Cell>();
      for (int u = -1; u <= 1; u++) for (int v = -1; v <= 1; v++) expected.add(new Cell(u, v));
      for (int s : new int[]{-1, 1}) {
         expected.add(new Cell(2*s, -s));
         expected.add(new Cell(2*s, 0));
         expected.add(new Cell(s, 2*s));
         expected.add(new Cell(0, 2*s));
      }
      assertEquals(expected, swept);
   }

   @Test void normalTravelLeavesTheAirBetweenTwoRailsUntouched() {
      var face = aligned(1, 0, 0, 0);
      var drop = new RigidMotion(0, 0, 0, 0, -120, 0, 0, 0, 0);
      for (int x : new int[]{-1, 1}) for (int z = -1; z <= 1; z++) {
         assertEquals(Set.of(new Cell(z, x)), cells(face, x, 0, z, drop));
      }
   }

   @Test void diagonalSweepRejectsTwoGrazingCornersButKeepsASmallRealOverlap() {
      var face = aligned(2, -.25, -.25, 0);
      var diagonal = new RigidMotion(0, 0, 0, 10, 10, -80, 0, 0, 0);
      var expected = new HashSet<>(Set.of(new Cell(-1, -1), new Cell(-1, 0),
         new Cell(0, -1), new Cell(0, 0), new Cell(0, 1), new Cell(1, 0), new Cell(1, 1)));
      assertEquals(expected, cells(face, 0, 0, 0, diagonal));
      expected.add(new Cell(-1, 1));
      var steeper = new RigidMotion(0, 0, 0, 10, 10.01, -80, 0, 0, 0);
      assertEquals(expected, cells(face, 0, 0, 0, steeper));
   }

   @Test void extremeTangentTravelStopsAtOneBlockAndIgnoresEndpointTouches() {
      var face = aligned(0, 0, 0, 0);
      var fast = new RigidMotion(0, 0, 0, -40, -200, 0, 0, 0, 0);
      assertEquals(Set.of(new Cell(0, 0), new Cell(-1, 0)), cells(face, 0, 0, 0, fast));
   }
}
