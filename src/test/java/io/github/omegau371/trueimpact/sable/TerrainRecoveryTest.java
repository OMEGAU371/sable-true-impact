package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.damage.DeferredContraptionDamageQueue;
import io.github.omegau371.trueimpact.damage.DeferredDamageQueue;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageQueue;
import io.github.omegau371.trueimpact.damage.DeferredWorldContactQueue;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.observation.BodySnapshot;
import io.github.omegau371.trueimpact.observation.BodyType;
import io.github.omegau371.trueimpact.observation.SnapshotPhase;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TerrainRecoveryTest {
   private static final String LEVEL = "minecraft:overworld";
   private static final int PLOT = 20481032, WORLD = -28999000;
   private final boolean enabled = ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED;
   private final double minimum = ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS;
   private final Map<Integer, BodySnapshot> bodies = new HashMap<>();
   private final Map<Integer, double[]> starts = new HashMap<>();

   private static void clear() {
      SableImpactCapture.setDragged(Set.of());
      TrueImpactBlockCallbackRegistry.clear();
      DeferredDamageQueue.clear();
      DeferredSublevelDamageQueue.clear();
      DeferredWorldContactQueue.clear();
      DeferredContraptionDamageQueue.clear();
      SableVictimCapture.clearForTick();
      ShearContacts.clear();
   }

   @BeforeEach void setup() {
      clear();
      ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED = true;
      ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS = 2;
      TrueImpactBlockCallbackRegistry.beginStep(LEVEL, 42);
      addBody(0, 0);
      addBody(1, 0);
   }

   @AfterEach void teardown() {
      clear();
      ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED = enabled;
      ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS = minimum;
   }

   private static int plot(int id) { return PLOT + id * 2048; }
   private static int world(int id) { return WORLD + id * 43; }

   private void addBody(int id, double afterY) {
      if (!bodies.containsKey(id)) TrueImpactBlockCallbackRegistry.addPlotCenter(plot(id), PLOT, id);
      bodies.put(id, new BodySnapshot(42, 3, SnapshotPhase.POST_STEP, BodyType.ACTIVE_SUBLEVEL, id, 100,
         true, plot(id) + 0.5, 130.5, PLOT + 0.5, world(id) + 0.5, 52.5, 10.5,
         0, 0, 0, 1, 0, 0, 0, plot(id), 128, PLOT, true, 0, afterY, 0, 0, 0, 0));
      starts.put(id, new double[]{0, -3, 0, 0, 0, 0});
   }

   private void floor(int id, int offset, double speed) {
      int x = world(id) + offset;
      TrueImpactBlockCallbackRegistry.recordWorldContact(x, 49, 10, "minecraft:stone", speed, true,
         plot(id) + offset, 128, PLOT, x + 0.5, 50, 10.5, 2);
   }

   private void batch(int count, long tick, String level) {
      double[] data = new double[count * 15];
      double[] point = {-1, 0, 40000, 0, 1, 0, 0, -1, 0, WORLD + 0.5, 50, 10.5, 0, -2.5, 0};
      for (int i = 0; i < count; i++) System.arraycopy(point, 0, data, i * 15, 15);
      SableImpactCapture.process(data, tick, 4, bodies, starts, level);
   }

   @Test void oneCornerManifoldSelectsActualFloorPartnersAcrossTheEntirePatch() {
      double[] point = {-1, 0, 40000, 0, 1, 0, 0, -1, 0, WORLD-3.5, 50, 6.5, -4, -2.5, -4};
      SableImpactCapture.process(point, 42, 4, bodies, starts, LEVEL, (body, y) -> {
         assertEquals(49, y);
         var patch = new FlatPatch();
         for (int u=-4; u<=4; u++) for (int v=-4; v<=4; v++) {
            patch.add(PLOT+u, 128, PLOT+v, WORLD+u, y, 10+v, y+1);
            TrueImpactBlockCallbackRegistry.record(WORLD+u, y, 10+v, "minecraft:stone", 0);
         }
         return patch;
      });
      var ground = DeferredDamageQueue.drainAll();
      var plate = DeferredSublevelDamageQueue.drainAll();
      assertEquals(64, ground.size());
      assertEquals(1, plate.size());
      assertEquals(64, plate.getFirst().surface().size());
      assertEquals(WORLD, ground.getFirst().posX());
      assertEquals(10, ground.getFirst().posZ());
      assertEquals(0, plate.getFirst().cpX(), 1e-8);
      assertEquals(0, plate.getFirst().cpZ(), 1e-8);
      for (var cell : ground) {
         assertNotNull(cell.face());
         assertEquals(PLOT + cell.posX() - WORLD, cell.face().x());
         assertEquals(PLOT + cell.posZ() - 10, cell.face().z());
         assertEquals(cell.face(), cell.withThreshold(1).withKImpact(2).withDirection(0, -1, 0).face());
      }
   }

   @Test void simultaneousHullsKeepOneHitEachEvenAtTheWorldBorder() {
      for (int id = 0; id < 45; id++) {
         addBody(id, 0);
         for (int repeat = 0; repeat < 100; repeat++) floor(id, 0, 3);
      }
      batch(100, 42, LEVEL);
      var hits = DeferredSublevelDamageQueue.drainAll();
      assertEquals(45, hits.size());
      assertEquals(45, DeferredDamageQueue.drainAll().size());
      for (var event : hits) {
         assertEquals(450, event.kImpact(), 1e-6);
         assertEquals(-1, event.impactDirY());
         assertEquals(world(event.sublevelRuntimeId()) + 0.5, event.visX());
         assertEquals(0, event.cpX(), 1e-6);
         assertEquals(0, Math.round(event.cpY()));
      }
   }

   @Test void restingFirstBodyCannotHideAStaggeredLanding() {
      starts.put(0, new double[6]);
      long before = SableImpactCapture.stats().totalRawContactsSeen();
      floor(1, 0, 2.5);
      batch(100, 42, LEVEL);
      var hits = DeferredSublevelDamageQueue.drainAll();
      assertEquals(1, hits.size());
      assertEquals(1, hits.getFirst().sublevelRuntimeId());
      assertEquals(312.5, hits.getFirst().kImpact(), 1e-6);
      assertEquals(before + 100, SableImpactCapture.stats().totalRawContactsSeen());
   }

   @Test void aFullBatchWithNoMatchingContactIsInsufficient() {
      starts.put(0, new double[6]);
      batch(100, 42, LEVEL);
      floor(1, 0, 3);
      batch(99, 42, LEVEL);
      floor(1, 0, 3);
      batch(100, 42, "minecraft:the_nether");
      floor(1, 0, 3);
      batch(100, 43, LEVEL);
      assertTrue(DeferredSublevelDamageQueue.drainAll().isEmpty());
      assertTrue(DeferredDamageQueue.drainAll().isEmpty());
   }

   @Test void brakingSeparationSteadyPressureAndStaffProtectionNeverRecover() {
      starts.put(0, new double[6]);
      for (double[] v : new double[][]{{80, 0, 0}, {0, 12, 0}, {0, -2, 0}, {0, Double.NaN, 0}}) {
         starts.put(1, v);
         floor(1, 0, 80);
         batch(100, 42, LEVEL);
      }
      addBody(1, -2.99);
      floor(1, 0, 3);
      batch(100, 42, LEVEL);
      addBody(1, 0);
      floor(1, 0, 3);
      SableImpactCapture.setDragged(Set.of(1));
      batch(100, 42, LEVEL);
      assertTrue(DeferredSublevelDamageQueue.drainAll().isEmpty());
      assertTrue(DeferredDamageQueue.drainAll().isEmpty());
   }

   @Test void nativeRowsTakePrecedenceEvenWhenRejectedAndPositionMustFitThePlotBlock() {
      starts.put(0, new double[6]);
      // The native body is stationary at the centreline but spinning at the end.
      starts.put(0, new double[]{0, 0, 0, 0, 0, -2});
      floor(0, 4, 8);
      int x = world(1);
      TrueImpactBlockCallbackRegistry.recordWorldContact(x, 49, 10, "minecraft:stone", 3, true,
         plot(1) + 2, 128, PLOT, x + 0.5, 50, 10.5, 2);
      batch(100, 42, LEVEL);
      assertTrue(DeferredSublevelDamageQueue.drainAll().isEmpty());
      assertTrue(DeferredDamageQueue.drainAll().isEmpty());
   }

   @Test void repeatedAndTruncatedSamplesDoNotAmplifyTheEnergyOfABroadHull() {
      starts.put(0, new double[6]);
      for (int x = -8; x <= 8; x++) for (int j = 0; j < 10; j++) floor(1, x, 3);
      batch(100, 42, LEVEL);
      var ground = DeferredDamageQueue.drainAll();
      assertEquals(4, ground.size());
      for (var hit : ground) assertEquals(450.0 / 17, hit.kImpact(), 1e-6);
      assertEquals(1, DeferredSublevelDamageQueue.drainAll().size());
   }

   @Test void aCornerRequiresExactlyOneApproachingFaceMatchingTheMeasuredSpeed() {
      starts.put(0, new double[6]);
      int x = world(1);
      for (int i = 0; i < 2; i++) {
         TrueImpactBlockCallbackRegistry.recordWorldContact(x, 49, 10, "minecraft:stone", 3, true,
            plot(1) + 1, 128, PLOT, x + 1.0, 50, 10.5, 2);
         batch(100, 42, LEVEL);
         var hits = DeferredSublevelDamageQueue.drainAll();
         if (i == 0) {
            assertEquals(1, hits.size());
            assertEquals(-1, hits.getFirst().impactDirY());
         } else assertTrue(hits.isEmpty());
         starts.put(1, new double[]{-3, -3, 0});
      }
   }
}
