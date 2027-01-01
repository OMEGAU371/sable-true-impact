package io.github.omegau371.trueimpact.stress;

import io.github.omegau371.trueimpact.stress.SupportStress.Cell;
import io.github.omegau371.trueimpact.stress.SupportStress.Joint;
import io.github.omegau371.trueimpact.stress.SupportStress.Mode;
import io.github.omegau371.trueimpact.stress.SupportStress.Snapshot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass.*;
import static org.junit.jupiter.api.Assertions.*;

class JointSamplingTest {
   private static final double G = 10;
   private static final double EPS = 1e-9;

   private static JointShape box(double x0, double y0, double z0, double x1, double y1, double z1) {
      var builder = new JointShape.Builder();
      builder.add(x0, y0, z0, x1, y1, z1);
      return builder.build();
   }

   private static Cell block(int x, int y, double mass, JointShape shape) {
      return new Cell(x, y, 0, mass, 100*shape.occupiedFraction(), WOOD, false, 0, shape);
   }

   private static Cell base() {
      return new Cell(0, 0, 0, 0, 10_000, STONE, true);
   }

   private static Snapshot sample(List<Cell> cells, double scale) {
      Snapshot state = SupportStress.sample(cells, 0, -G, 0, scale);
      assertEquals(SupportStress.solve(cells, 0, -G, 0, scale), state.peak());
      if (state.critical() != null) {
         var peak = state.peak();
         Joint joint = state.critical();
         assertTrue(state.joints().contains(joint));
         assertEquals(peak.cell(), joint.weak());
         assertEquals(peak.other(), joint.low() == joint.weak() ? joint.high() : joint.low());
         assertEquals(peak.mode(), joint.mode());
         assertEquals(peak.ratio()*scale, joint.ratio(), EPS);
         assertEquals(peak.capacityJ(), joint.capacityJ(), EPS);
         assertEquals(peak.momentNm(), joint.momentNm(), EPS);
         assertEquals(peak.loadN(), joint.loadN(), EPS);
      }
      return state;
   }

   @Test void localDemandIncludesTheGameplayScaleOnlyOnce() {
      var cells = List.of(base(), block(1, 0, 0, JointShape.FULL), block(2, 0, 10, JointShape.FULL));
      var s = sample(cells, 2.5);
      assertEquals(2, s.joints().size());
      assertThrows(UnsupportedOperationException.class, s.joints()::clear);
      Joint a = s.critical();
      assertEquals(cells.get(0), a.low());
      assertEquals(cells.get(1), a.high());
      assertEquals(0, a.axis());
      assertEquals(Mode.BENDING, a.mode());
      assertEquals(100, a.loadN(), EPS);
      assertEquals(150, a.momentNm(), EPS);
      assertEquals(48, a.unscaledDemandJ(), EPS);
      assertEquals(120, a.demandJ(), EPS);
      assertEquals(100, a.capacityJ(), EPS);
      assertEquals(1.2, a.ratio(), EPS);
      assertEquals(0.48, s.peak().ratio(), EPS);
      assertEquals(0, sample(cells, 0).critical().ratio(), EPS);
   }

   @Test void opposingSweepsStoreOneReadingPerJointInStableOrder() {
      var bridge = new ArrayList<Cell>();
      for (int x = 0; x <= 4; x++)
         bridge.add(new Cell(x, 0, 0, x == 1 ? 100 : 0, 100, WOOD, x == 0 || x == 4));
      var s = sample(bridge, 1);
      assertEquals(4, s.joints().size());
      assertEquals(25*G, s.critical().loadN(), EPS);
      assertEquals(62.5*G, s.critical().momentNm(), EPS);
      for (int i = 0; i < 4; i++) {
         var j = s.joints().get(i);
         assertEquals(i, j.low().x());
         assertEquals(i+1, j.high().x());
         assertEquals(1, j.sectionArea(), EPS);
      }
      Collections.shuffle(bridge, new Random(12));
      assertEquals(s, sample(bridge, 1));
   }

   @Test void separatedOrEdgeOnlyShapesDoNotSupportTheOtherBranch() {
      var bottom = box(0, 0, 0, 1, .5, 1);
      var top = box(0, .5, 0, 1, 1, 1);
      var beam = List.of(base(), block(1, 0, 1, bottom), block(2, 0, 80, top),
            block(3, 0, 100, JointShape.FULL));
      var s = sample(beam, 1);
      assertEquals(2, s.unsupportedCells());
      assertEquals(1, s.joints().size());
      assertEquals(sample(beam.subList(0, 2), 1).peak(), s.peak());
      assertEquals(2, sample(beam.subList(2, 4), 1).unsupportedCells());
      var raised = box(0, .125, 0, 1, 1, 1);
      assertEquals(1, sample(List.of(base(), block(0, 1, 80, raised)), 1).unsupportedCells());
   }

   @Test void partialJointUsesTheCommonPatchWithoutPenalisingVolumeTwice() {
      var half = box(0, 0, 0, 1, .5, 1);
      var a = sample(List.of(base(), block(1, 0, 10, JointShape.FULL)), 1).critical();
      var b = sample(List.of(base(), block(1, 0, 10, half)), 1).critical();
      assertEquals(.5, b.area(), EPS);
      assertEquals(.5, b.sectionArea(), EPS);
      assertEquals(a.loadN(), b.loadN(), EPS);
      assertEquals(a.momentNm(), b.momentNm(), EPS);
      assertEquals(a.capacityJ()/2, b.capacityJ(), EPS);
      // A beam at half depth has one quarter of the bending capacity.
      assertEquals(4*a.ratio(), b.ratio(), EPS);
   }

   @Test void opposedOffsetFacesTransferThroughTheirIntersectionOnly() {
      var low = box(0, 0, 0, 1, .75, 1);
      var high = box(0, .5, 0, 1, 1, 1);
      var fixed = new Cell(0, 0, 0, 0, 75, WOOD, true, 1, low);
      var joint = sample(List.of(fixed, block(1, 0, 10, high)), 1).critical();
      assertEquals(.25, joint.area(), EPS);
      assertEquals(25, joint.capacityJ(), EPS);
   }

   @Test void twoFlangesBeatACentralStripOfTheSameArea() {
      var flanges = new JointShape.Builder();
      flanges.add(0, 0, 0, 1, .25, 1);
      flanges.add(0, .75, 0, 1, 1, 1);
      var middle = box(0, .25, 0, 1, .75, 1);
      var a = sample(List.of(base(), block(1, 0, 10, flanges.build())), 1).critical();
      var b = sample(List.of(base(), block(1, 0, 10, middle)), 1).critical();
      assertEquals(b.area(), a.area(), EPS);
      assertEquals(b.capacityJ(), a.capacityJ(), EPS);
      // Central moments about the centroid are 7/96 and 1/96. The distance
      // to the extreme fibre also doubles when the two flanges move apart.
      assertEquals(2.0/7, a.ratio()/b.ratio(), EPS);
   }

   @Test void eccentricPatchAddsAMomentToAnOtherwiseAxialLoad() {
      var right = box(.5, 0, 0, 1, 1, 1);
      var s = sample(List.of(base(), block(0, 1, 10, right)), 1);
      var j = s.critical();
      assertEquals(1, j.axis());
      assertEquals(Mode.BENDING, j.mode());
      assertEquals(25, j.momentNm(), EPS);
      assertEquals(100, j.loadN(), EPS);
   }

   @Test void reactionAtTerrainIsNotAFictitiousGlueJoint() {
      var root = new Cell(0, 0, 0, 100, 50, BRITTLE, true, .5);
      var s = sample(List.of(root), 1);
      assertNull(s.critical());
      assertNull(s.peak().other());
      assertTrue(s.joints().isEmpty());
      assertEquals(20, s.peak().capacityJ(), EPS);
      assertEquals(1.75, s.peak().ratio(), EPS);
   }

   @Test void reinforcementDoesNotIncreaseBearingStrengthOrHealATerrainContact() {
      var column = List.of(base(), block(0, 1, 10, JointShape.FULL));
      var plain = sample(column, 1);
      assertEquals(Mode.COMPRESSION, plain.critical().mode());
      assertEquals(plain, SupportStress.sample(column, 0, -G, 0, 1, (a,b,axis) -> 2));
      var hanging = List.of(base(), block(0, -1, 10, JointShape.FULL));
      var bare = sample(hanging, 1).critical();
      var reinforced = SupportStress.sample(hanging, 0, -G, 0, 1, (a,b,axis) -> 2).critical();
      assertEquals(Mode.TENSION, bare.mode());
      assertEquals(bare.ratio()/2, reinforced.ratio(), EPS);
   }

   @Test void strengtheningOnlyTheRootMovesThePeakWithoutInventingANewLoad() {
      var beam = new ArrayList<Cell>();
      beam.add(base());
      for (int x = 1; x <= 4; x++) beam.add(block(x, 0, x == 4 ? 10 : 0, JointShape.FULL));
      var before = sample(beam, 1);
      SupportStress.Reinforcement gain = (lo, hi, axis) -> lo.x() == 0 && axis == 0 ? 2 : 1;
      var after = SupportStress.sample(beam, 0, -G, 0, 1, gain);
      assertEquals(SupportStress.solve(beam, 0, -G, 0, 1, gain), after.peak());
      assertEquals(0, before.critical().low().x());
      assertEquals(1, after.critical().low().x());
      assertEquals(before.joints().get(1), after.critical());
      assertEquals(before.critical().ratio()/2, after.joints().getFirst().ratio(), EPS);
      assertTrue(before.critical().ratio() > 1 && after.critical().ratio() < 1);
   }

   @Test void shearUsesSectionTotalsButOnlyTheLocalShareOfWork() {
      var cells = new ArrayList<Cell>();
      for (int y = 0; y < 8; y++) {
         cells.add(new Cell(0, y, 0, 0, 1000, STONE, y == 0));
         cells.add(new Cell(1, y, 0, 1, 100, METAL, false));
      }
      var s = sample(cells, 1);
      // The vertical cut between the two columns transfers the weight of all
      // eight blocks. The horizontal cuts above the footing also carry bending.
      var j = s.joints().stream().filter(face -> face.axis() == 0).findFirst().orElseThrow();
      assertEquals(Mode.SHEAR, j.mode());
      assertEquals(8, j.sectionArea(), EPS);
      assertEquals(8*G, j.loadN(), EPS);
      assertEquals(.055*G, j.demandJ(), EPS);
      assertEquals(115, j.capacityJ(), EPS);
   }

   @Test void zeroLoadAndDisconnectedAreDistinct() {
      var s = sample(List.of(base(), new Cell(1, 0, 0, 1, 100, STONE, true)), 1);
      assertEquals(0, s.unsupportedCells());
      assertEquals(1, s.joints().size());
      assertEquals(0, s.joints().getFirst().demandJ(), EPS);
      assertNull(s.critical());
   }

   @Test void infiniteCapacityDoesNotEraseTheLoadOrInventAnOverload() {
      var anchor = new Cell(0, 0, 0, 0, Double.MAX_VALUE, GENERIC, true);
      var payload = new Cell(1, 0, 0, 10, Double.POSITIVE_INFINITY, GENERIC, false);
      var s = sample(List.of(anchor, payload), 1);
      assertNull(s.peak());
      var joint = s.joints().getFirst();
      assertEquals(Mode.BENDING, joint.mode());
      assertEquals(16, joint.demandJ(), EPS);
      assertEquals(0, joint.ratio(), EPS);
   }

   @Test void denseGridIncludesEachInternalFaceOnceEvenOnUnloadedPlanes() {
      var cells = new ArrayList<Cell>();
      for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++)
         cells.add(new Cell(x, y, z, 2, 100, STONE, y == 0));
      var s = sample(cells, 1);
      assertEquals(3*15*16*16, s.joints().size());
      assertEquals(0, s.unsupportedCells());
   }
}
