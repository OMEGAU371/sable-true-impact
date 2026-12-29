package io.github.omegau371.trueimpact.stress;

import io.github.omegau371.trueimpact.damage.BlockHardnessProfile;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.stress.SupportStress.Cell;
import io.github.omegau371.trueimpact.stress.SupportStress.Mode;
import io.github.omegau371.trueimpact.stress.SupportStress.Peak;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass.*;
import static org.junit.jupiter.api.Assertions.*;

class SupportStressTest {
   private static final double G = 9.81;

   // Same single-player fixtures as the client probe. Masses are Sable mass units.
   private static Cell block(int x, int y, int z, MaterialClass material, boolean support) {
      double mass = switch (material) {
         case WOOD -> 0.5;
         case BRITTLE -> 1;
         case HIGH_STRENGTH -> 4;
         default -> 2;
      };
      float resistance = switch (material) {
         case WOOD -> 2;
         case BRITTLE -> 0.3f;
         case HIGH_STRENGTH -> 1200;
         default -> 6;
      };
      return new Cell(x, y, z, mass, BlockHardnessProfile.breakThresholdJ(1, resistance), material, support);
   }

   private static Peak peak(List<Cell> cells) {
      Peak result = SupportStress.solve(cells, 0, -G, 0);
      assertNotNull(result);
      return result;
   }

   private static List<Cell> arm(int length, int depth, MaterialClass material) {
      var cells = new ArrayList<Cell>();
      for (int x = -5; x <= 0; x++) for (int y = 0; y < 3; y++) for (int z = -1; z <= 1; z++)
         cells.add(block(x, y, z, HIGH_STRENGTH, y == 0));
      for (int x = 1; x <= length; x++) for (int y = 1; y <= depth; y++)
         cells.add(block(x, y, 0, material, false));
      cells.add(block(length+1, 1, 0, HIGH_STRENGTH, false));
      return cells;
   }

   private static List<Cell> bridge(MaterialClass material, int centerHalfWidth) {
      var cells = new ArrayList<Cell>();
      for (int x = -7; x <= 7; x++)
         cells.add(block(x, 0, 0, material, Math.abs(x) == 7 || Math.abs(x) <= centerHalfWidth));
      for (int x = -1; x <= 1; x++) for (int y = 1; y <= 3; y++) for (int z = -1; z <= 1; z++)
         cells.add(block(x, y, z, HIGH_STRENGTH, false));
      return cells;
   }

   private static List<Cell> column(MaterialClass material, int radius) {
      var cells = new ArrayList<Cell>();
      for (int x = -radius; x <= radius; x++) for (int y = 0; y < 5; y++) for (int z = -radius; z <= radius; z++)
         cells.add(block(x, y, z, material, y == 0));
      for (int x = -2; x <= 2; x++) for (int y = 5; y <= 7; y++) for (int z = -2; z <= 2; z++)
         cells.add(block(x, y, z, HIGH_STRENGTH, false));
      return cells;
   }

   @Test void loadedCantileverBreaksAtRootButShortOrDeepBeamSurvives() {
      Peak p = peak(arm(12, 1, WOOD));
      assertEquals(Mode.BENDING, p.mode());
      assertEquals(1, p.cell().x());
      assertEquals(WOOD, p.cell().material());
      assertEquals((0.5*12*6 + 4*12.5)*G, p.momentNm(), 1e-6);
      assertTrue(p.ratio() > 1);
      assertTrue(peak(arm(4, 1, WOOD)).ratio() < 1);
      assertTrue(peak(arm(12, 2, WOOD)).ratio() < 1);
      assertTrue(peak(arm(12, 1, BRITTLE)).ratio() > p.ratio());
   }

   @Test void heavyBridgeUsesBothEndsAndRespondsToRemovalOfMiddleSupport() {
      Peak p = peak(bridge(BRITTLE, -1));
      assertEquals(2, p.supports());
      assertEquals(Mode.BENDING, p.mode());
      assertEquals(BRITTLE, p.cell().material());
      assertTrue(Math.abs(p.cell().x()) <= 2);
      assertTrue(p.ratio() > 1);
      assertTrue(peak(bridge(BRITTLE, 1)).ratio() < 1);
      assertTrue(peak(bridge(BRITTLE, 7)).ratio() < 1);
      assertTrue(peak(bridge(HIGH_STRENGTH, -1)).ratio() < 1);
   }

   @Test void thinGlassColumnCrushesButThickOrMetalColumnSurvives() {
      Peak p = peak(column(BRITTLE, 0));
      assertEquals(Mode.COMPRESSION, p.mode());
      assertEquals(BRITTLE, p.cell().material());
      assertEquals(305*G, p.loadN(), 1e-6);
      assertTrue(p.ratio() > 1);
      assertTrue(peak(column(BRITTLE, 1)).ratio() < 1);
      assertTrue(peak(column(HIGH_STRENGTH, 0)).ratio() < 1);
   }

   @Test void unsupportedPiecesNeitherCarryNorSupplyWeight() {
      var beam = arm(4, 1, WOOD);
      Peak before = peak(beam);
      var floating = new Cell(6, 2, 1, 9000, 0.001, BRITTLE, false);
      beam.add(floating); // touches the tip only by a corner
      assertEquals(before, peak(beam));
      assertNull(SupportStress.solve(List.of(floating), 0, -G, 0));
   }

   @Test void extraGroundedComponentsCannotBalanceAnotherBeamsMoment() {
      var beam = arm(12, 1, WOOD);
      Peak before = peak(beam);
      for (int x = -2; x <= 18; x++) beam.add(block(x, 1, 5, HIGH_STRENGTH, true));
      assertEquals(before, peak(beam));
   }

   @Test void weakInteriorLinkCanOutrankStrongerRoot() {
      var beam = arm(12, 1, HIGH_STRENGTH);
      beam.removeIf(cell -> cell.x() == 6);
      beam.add(block(6, 1, 0, BRITTLE, false));
      Peak p = peak(beam);
      assertEquals(6, p.cell().x());
      assertTrue(p.ratio() > 1);
   }

   @Test void projectionBalancesOffCenterLoadsEvenThroughMasslessMembers() {
      // 100 units at x=1 on a four-unit simply supported span. Reactions are 75/25.
      var span = new ArrayList<Cell>();
      for (int x = 0; x <= 4; x++) {
         span.add(new Cell(x, 0, 0, x == 1 ? 100 : 0, 100, WOOD, x == 0 || x == 4));
      }
      Peak p = peak(span);
      assertEquals(Mode.BENDING, p.mode());
      assertEquals(62.5*G, p.momentNm(), 1e-7); // measured at x=1.5, nearest face
      assertEquals(25*G, p.loadN(), 1e-7);
   }

   @Test void hangingMassPutsItsNeckInTension() {
      var p = peak(List.of(new Cell(0, 2, 0, 1, Double.POSITIVE_INFINITY, STONE, true),
            block(0, 1, 0, BRITTLE, false), new Cell(0, 0, 0, 150, 4000, METAL, false)));
      assertEquals(Mode.TENSION, p.mode());
      assertEquals(1, p.cell().y());
      assertEquals(151*G, p.loadN(), 1e-8);
   }

   @Test void deepShortConnectionsCanFailInShear() {
      // Two massive vertical faces are attached to a deep web along its outer edges.
      var web = new ArrayList<Cell>();
      for (int x = -5; x <= 5; x++) for (int y = 0; y < 8; y++) {
         boolean payload = Math.abs(x) == 5;
         boolean joint = Math.abs(x) == 4 && y > 0;
         web.add(new Cell(x, y, 0, payload ? 4 : 0, joint ? 1 : 8000, METAL, !payload && y == 0));
      }
      var p = peak(web);
      assertEquals(Mode.SHEAR, p.mode());
      assertEquals(4, Math.abs(p.cell().x()));
      assertTrue(p.ratio() > 1);
   }

   @Test void partialFootprintRaisesPressureWithoutAddingMass() {
      var full = peak(List.of(new Cell(0, 0, 0, 50, 100, WOOD, true)));
      var pad = peak(List.of(new Cell(0, 0, 0, 50, 100, WOOD, true, 0.125)));
      assertEquals(full.loadN(), pad.loadN());
      assertEquals(full.ratio()*8, pad.ratio(), 1e-9);
      assertTrue(full.ratio() < 1 && pad.ratio() > 1);
   }

   @Test void pillarLoadScalesWithHeight() {
      var cells = new ArrayList<Cell>();
      for (int y = 0; y < 24; y++) cells.add(block(0, y, 0, BRITTLE, y == 0));
      assertEquals(peak(cells.subList(0, 3)).ratio()*8, peak(cells).ratio(), 1e-8);
   }

   @Test void fullyGroundedGlassCubeDoesNotCrackAtRest() {
      var cells = new ArrayList<Cell>();
      for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++)
         cells.add(block(x, y, z, BRITTLE, y == 0));
      var p = peak(cells);
      assertEquals(9, p.supports());
      assertEquals(3*G, p.loadN(), 1e-8);
      assertTrue(p.ratio() < 0.1);
   }

   @Test void translationRotationAndEnumerationOrderDoNotChangeStress() {
      var beam = arm(12, 1, WOOD);
      var p = peak(beam);
      Collections.shuffle(beam, new Random(113));
      assertEquals(p, peak(beam));
      var rotated = beam.stream().map(c -> new Cell(20_480_000 + c.z(), -31 + c.x(), -18_000_000 + c.y(),
            c.mass(), c.capacityJ(), c.material(), c.support())).toList();
      var q = SupportStress.solve(rotated, 0, 0, -G);
      assertNotNull(q);
      assertEquals(p.mode(), q.mode());
      assertEquals(p.ratio(), q.ratio(), 1e-8);
      assertEquals(p.momentNm(), q.momentNm(), 1e-8);
   }

   @Test void extremeCoordinateGapsDoNotWrapAround() {
      var ground = block(Integer.MIN_VALUE, 0, 0, WOOD, true);
      var far = new Cell(Integer.MAX_VALUE, 0, 0, 9000, 1, BRITTLE, false);
      assertEquals(peak(List.of(ground)), peak(List.of(far, ground)));
   }

   @Test void tinyTiltsDoNotMoveThePeakBetweenSymmetricBridgeSections() {
      var cells = bridge(BRITTLE, -1);
      Cell expected = peak(cells).cell();
      for (int tick = 0; tick < 12; tick++) {
         Collections.shuffle(cells, new Random(23 + tick));
         double tilt = tick%2 == 0 ? -0.0003 : 0.0003;
         Peak sample = SupportStress.solve(cells, G*tilt, -G, 0);
         assertNotNull(sample);
         assertEquals(expected, sample.cell());
      }
   }

   @Test void tieToleranceNeverHidesAnOverload() {
      var below = new Cell(0, 0, 0, 100, G*3.501, WOOD, true);
      var above = new Cell(3, 0, 0, 100, G*3.499, WOOD, true);
      assertTrue(peak(List.of(below)).ratio() < 1);
      assertEquals(above, peak(List.of(below, above)).cell());
      assertTrue(peak(List.of(above, below)).ratio() > 1);
   }

   @Test void modeMultiplierMovesOnlyTheOverloadBoundaryForTies() {
      for (double scale : new double[]{0.6, 2.5}) {
         var below = new Cell(0, 0, 0, 100, scale*G*3.501, WOOD, true);
         var above = new Cell(3, 0, 0, 100, scale*G*3.499, WOOD, true);
         var p = SupportStress.solve(List.of(below, above), 0, -G, 0, scale);
         assertNotNull(p);
         assertEquals(above, p.cell());
         assertEquals(peak(List.of(above)).ratio(), p.ratio(), 1e-9);
         assertTrue(p.ratio()*scale > 1);
      }
   }

   @Test void invalidOrIncompleteSamplesDoNotCreateOverload() {
      var ground = block(0, 0, 0, WOOD, true);
      assertNull(SupportStress.solve(List.of(ground), 0, 0, 0));
      assertNull(SupportStress.solve(List.of(ground), 0, Double.NaN, 0));
      assertNull(SupportStress.solve(List.of(ground, ground), 0, -G, 0));
      assertNull(SupportStress.solve(List.of(new Cell(0, 0, 0, -1, 100, BRITTLE, true)), 0, -G, 0));
      assertNull(SupportStress.solve(List.of(new Cell(0, 0, 0, 1, Double.NaN, BRITTLE, true)), 0, -G, 0));
      assertNull(SupportStress.solve(List.of(new Cell(0, 0, 0, 1, 100, BRITTLE, true, 0)), 0, -G, 0));
      assertNull(SupportStress.solve(List.of(new Cell(0, 0, 0, 1, Double.MAX_VALUE, STONE, true)), 0, -G, 0));
   }

   @Test void largestSupportedGridAndOversizeGridRespectBudget() {
      var cells = new ArrayList<Cell>();
      for (int i = 0; i < SupportStress.MAX_CELLS; i++)
         cells.add(block(i%16, (i/16)%16, i/256, WOOD, (i/16)%16 == 0));
      assertEquals(256, peak(cells).supports());
      cells.add(block(16, 0, 0, WOOD, false));
      assertNull(SupportStress.solve(cells, 0, -G, 0));
   }
}
