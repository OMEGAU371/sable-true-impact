package io.github.omegau371.trueimpact.sable;

import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CallbackHotPathTest {
   @BeforeEach @AfterEach
   void reset() {
      TrueImpactBlockCallbackRegistry.clear();
   }

   @Test void sparsePlotIndexMatchesStrictBoundsInEveryQuadrant() {
      var rng = new Random(508);
      int[][] centers = new int[97][2];
      for (int[] center : centers) {
         center[0] = 20_481_032 + 2048 * rng.nextInt(-12, 13);
         center[1] = -20_481_032 + 2048 * rng.nextInt(-12, 13);
         TrueImpactBlockCallbackRegistry.addPlotCenter(center[0], center[1]);
      }
      for (int[] center : centers) {
         for (int dx : new int[]{-1025, -1024, -1023, 0, 1023, 1024, 1025}) {
            for (int dz : new int[]{-1025, -1024, -1023, 0, 1023, 1024, 1025}) {
               int x = center[0] + dx;
               int z = center[1] + dz;
               boolean expected = false;
               for (int[] other : centers) {
                  if (Math.abs(other[0] - x) < 1024 && Math.abs(other[1] - z) < 1024) {
                     expected = true;
                     break;
                  }
               }
               assertEquals(expected, TrueImpactBlockCallbackRegistry.isPlotSide(x, z));
            }
         }
      }
   }

   @Test void irregularPlotOriginsAndWorldChangesPreserveOwnership() {
      TrueImpactBlockCallbackRegistry.beginStep("a", 1);
      TrueImpactBlockCallbackRegistry.addPlotCenter(0, 0, 1000);
      TrueImpactBlockCallbackRegistry.addPlotCenter(1200, -400, 1001);
      assertTrue(TrueImpactBlockCallbackRegistry.isPlotSide(2150, -400));
      assertFalse(TrueImpactBlockCallbackRegistry.isPlotSide(2224, -400));
      TrueImpactBlockCallbackRegistry.recordWorldContact(7000, 1, 7000, "minecraft:stone", 9, true,
         900, 1, 0, 7000, 1, 7000, 2);
      assertEquals(1000, TrueImpactBlockCallbackRegistry.candidates("a", 1).iterator().next().id);
      TrueImpactBlockCallbackRegistry.beginStep("b", 1);
      TrueImpactBlockCallbackRegistry.addPlotCenter(-8000, 4000);
      TrueImpactBlockCallbackRegistry.addPlotCenter(8384, 4000);
      assertFalse(TrueImpactBlockCallbackRegistry.isPlotSide(0, 0));
      assertFalse(TrueImpactBlockCallbackRegistry.hasCandidates("a", 1));
   }

   @Test void weakestSampleFollowsUpgradesAndPreservesTheOriginalTieOrder() {
      var contacts = new TerrainRecovery(3);
      for (int i = 0; i < 4; i++) offer(contacts, i, 5, true);
      for (int repeat = 0; repeat < 100; repeat++) offer(contacts, 0, 5, false);
      offer(contacts, 4, 5, true);
      offer(contacts, 0, 8, false);
      offer(contacts, 5, 7, true);
      offer(contacts, 6, 6, true);
      assertEquals(7, contacts.footprint());
      assertEquals(4, contacts.size());
      assertEquals(0, contacts.sample(0).x());
      assertEquals(8, contacts.sample(0).speed());
      assertEquals(5, contacts.sample(1).x());
      assertEquals(6, contacts.sample(2).x());
      assertEquals(3, contacts.sample(3).x());
   }

   private void offer(TerrainRecovery contacts, int x, double speed, boolean first) {
      contacts.offer(10000 + x, 0, 0, x, 1, 0, x + .5, 2, .5, speed, first);
   }
}
