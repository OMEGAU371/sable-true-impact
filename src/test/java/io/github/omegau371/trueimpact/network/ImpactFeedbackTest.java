package io.github.omegau371.trueimpact.network;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ImpactFeedbackTest {
   private record Source(int x, boolean terrainBreak) {}

   @Test
   void contactDustFitsTheExistingFlagsAndRanksBelowAllRegularFeedback() {
      int regular = ImpactBurst.BREAK | ImpactBurst.MOVING | ImpactBurst.SHEAR | ImpactBurst.SCRAPE
         | ImpactBurst.ROPE | ImpactBurst.FAST_IMPACT;
      assertEquals(0, regular & ImpactBurst.DUST_ONLY);
      int dust = ImpactBurst.DUST_ONLY | ImpactBurst.FAST_IMPACT;
      assertEquals(dust, Byte.toUnsignedInt((byte)dust));
      for (int flags : new int[]{0, ImpactBurst.SCRAPE, ImpactBurst.BREAK, ImpactBurst.BREAK | ImpactBurst.MOVING}) {
         assertTrue(FeedbackOrder.priority(flags, 1, 48 * 48) > FeedbackOrder.priority(dust, Float.MAX_VALUE, 0));
      }
   }

   @Test
   void aSecondWallDisplacesTheWeakerDuplicateAtTheNearestCorner() {
      var list = new ArrayList<Source>();
      var corner = new Source(0, false);
      var adjacent = new Source(1, false);
      var farWall = new Source(-8, false);
      for (var point : new Source[]{corner, adjacent, new Source(5, false), new Source(9, false), farWall}) {
         var rejected = FeedbackOrder.insert(list, point, list.size(), 4, Source::terrainBreak,
            s -> !s.terrainBreak(), (a,b) -> (a.x() - b.x()) * (a.x() - b.x()));
         if (point == farWall) assertSame(adjacent, rejected);
         else assertNull(rejected);
      }
      assertEquals(4, list.size());
      assertSame(corner, list.getFirst());
      assertSame(farWall, list.getLast());
      assertFalse(list.contains(adjacent));
   }

   @Test
   void dominantSoilKeepsWallSourcesAndEveryDiscardedHitIsReportedExactlyOnce() {
      for (boolean groundFirst : new boolean[]{false, true}) {
         var anchors = new ArrayList<Source>();
         var discarded = new java.util.HashSet<Source>();
         // 136 house cells and 64 soil cells, with ground always ranked higher.
         for (int pass = 0; pass < 2; pass++) {
            boolean ground = (pass == 0) == groundFirst;
            for (int i = 0; i < (ground ? 64 : 136); i++) {
               var extra = FeedbackOrder.insert(anchors, new Source(i, ground), ground ? 0 : anchors.size(),
                  12, Source::terrainBreak, s -> !s.terrainBreak(), (a,b) -> (a.x() - b.x()) * (a.x() - b.x()));
               if (extra != null) assertTrue(discarded.add(extra));
            }
         }
         assertEquals(12, anchors.size());
         assertEquals(6, anchors.stream().filter(Source::terrainBreak).count());
         assertEquals(188, discarded.size());
         assertTrue(anchors.stream().noneMatch(discarded::contains));
      }
   }

   @Test
   void fullIronPacketKeepsHighestPriorityGroundBreaksInEitherArrivalOrder() {
      for (boolean terrainFirst : new boolean[]{false, true}) {
         var list = new ArrayList<Source>();
         for (int pass = 0; pass < 2; pass++) {
            boolean ground = (pass == 0) == terrainFirst;
            for (int i = 0; i < 49; i++) {
               FeedbackOrder.insert(list, new Source(i, ground), ground ? list.size() : 0, 12, Source::terrainBreak, s -> !s.terrainBreak(), (a,b) -> 16);
               assertTrue(list.size() <= 12);
            }
         }
         assertEquals(12, list.size());
         assertEquals(4, list.stream().filter(Source::terrainBreak).count());
         for (int i = 0; i < 4; i++) assertEquals(i, list.get(i + 8).x());
      }
   }

   @Test
   void tinyLimitsRetainOrdinaryPriorityAndAllGroundUsesEverySlot() {
      var list = new ArrayList<Source>();
      FeedbackOrder.insert(list, new Source(0, false), 0, 1, Source::terrainBreak, s -> !s.terrainBreak(), (a,b) -> 16);
      FeedbackOrder.insert(list, new Source(1, true), 1, 1, Source::terrainBreak, s -> !s.terrainBreak(), (a,b) -> 16);
      assertEquals(1, list.size());
      assertFalse(list.getFirst().terrainBreak());
      list.clear();
      for (int i = 0; i < 49; i++) FeedbackOrder.insert(list, new Source(i, true), list.size(), 12, Source::terrainBreak, s -> !s.terrainBreak(), (a,b) -> 16);
      assertEquals(12, list.size());
      assertEquals(11, list.getLast().x());
   }
}
