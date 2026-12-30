package io.github.omegau371.trueimpact.network;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ImpactFeedbackTest {
   private record Source(int x, boolean terrainBreak) {}

   @Test
   void fullIronPacketKeepsHighestPriorityGroundBreaksInEitherArrivalOrder() {
      for (boolean terrainFirst : new boolean[]{false, true}) {
         var list = new ArrayList<Source>();
         for (int pass = 0; pass < 2; pass++) {
            boolean ground = (pass == 0) == terrainFirst;
            for (int i = 0; i < 49; i++) {
               FeedbackOrder.insert(list, new Source(i, ground), ground ? list.size() : 0, 12, Source::terrainBreak);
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
      FeedbackOrder.insert(list, new Source(0, false), 0, 1, Source::terrainBreak);
      FeedbackOrder.insert(list, new Source(1, true), 1, 1, Source::terrainBreak);
      assertEquals(1, list.size());
      assertFalse(list.getFirst().terrainBreak());
      list.clear();
      for (int i = 0; i < 49; i++) FeedbackOrder.insert(list, new Source(i, true), list.size(), 12, Source::terrainBreak);
      assertEquals(12, list.size());
      assertEquals(11, list.getLast().x());
   }
}
