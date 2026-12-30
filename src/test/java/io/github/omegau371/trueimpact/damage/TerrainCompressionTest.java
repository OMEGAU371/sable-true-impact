package io.github.omegau371.trueimpact.damage;

import io.github.omegau371.trueimpact.physics.Penetration;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass.*;
import static org.junit.jupiter.api.Assertions.*;

class TerrainCompressionTest {
   @Test
   void ironAndStoneShareBlastResistanceButDifferInCompression() {
      double stone = BlockHardnessProfile.compressionThresholdJ(1.5F, 6, "minecraft:stone");
      double iron = BlockHardnessProfile.compressionThresholdJ(5, 6, "minecraft:iron_block");
      assertEquals(stone * Math.sqrt(5.0 / 1.5), iron, 1e-8);
      assertEquals(stone, BlockHardnessProfile.breakThresholdJ(5, 6, "minecraft:iron_block"));
      assertEquals(stone, BlockHardnessProfile.compressionThresholdJ(5, 6, "example:iron_block"));
      assertEquals(Double.MAX_VALUE, BlockHardnessProfile.compressionThresholdJ(-1, 6, "minecraft:iron_block"));
   }

   @Test
   void yieldingGroundLimitsWorkAndHardGroundCanStillDamageMetal() {
      double stone = BlockHardnessProfile.compressionThresholdJ(1.5F, 6, "minecraft:stone");
      double share = StrikerTerrainProtection.computeShare(MaterialThresholdProfile.MaterialClass.METAL,
         MaterialThresholdProfile.MaterialClass.STONE, 1.5, 2);
      assertEquals(500 * share, StrikerTerrainProtection.compressionWork(500, share, stone));
      assertEquals(stone * 4 * share, StrikerTerrainProtection.compressionWork(9000, share, stone));
      assertEquals(9000, StrikerTerrainProtection.compressionWork(9000, 1, stone));
      assertEquals(9000 * share, StrikerTerrainProtection.compressionWork(9000, share, Double.MAX_VALUE));
   }

   @Test
   void tiltedIronCornerAndWallImpactCannotReceiveMoreThanGlassTransmits() {
      double glass = BlockHardnessProfile.breakThresholdJ(0.3F, 0.3F, "minecraft:glass");
      double iron = BlockHardnessProfile.compressionThresholdJ(5, 6, "minecraft:iron_block");
      double share = StrikerTerrainProtection.computeShare(METAL, BRITTLE);
      // Recorded 8 degree corner and horizontal wall hits, with their respective footprint weights.
      for (double raw : new double[]{75440.71 / 2.25, 37006.36 / 3, 18254.38 / 3}) {
         double reaction = StrikerTerrainProtection.cellWork(raw, METAL, BRITTLE, glass);
         assertEquals(4 * glass * share, reaction, 1e-8);
         assertTrue(reaction < iron * ImpactRuntimeConfig.SUBLEVEL_ELASTIC_FLOOR);
      }
      assertEquals(100 * share, StrikerTerrainProtection.cellWork(100, METAL, BRITTLE, glass), 1e-8);
      assertEquals(100, StrikerTerrainProtection.cellWork(100, BRITTLE, BRITTLE, glass));
      assertEquals(9000, StrikerTerrainProtection.cellWork(9000, METAL, HIGH_STRENGTH, glass));
   }

   @Test
   void edgeOfAJustOpenedHoleOnlyUsesTheCurrentBodiesMeasuredContact() {
      var body = new DeferredSublevelDamageEvent(138, "minecraft:overworld", 0,
         -.777, -.5, -.499, 10301.21, 0, -1, 0, 224, 50, -224, 0, -1, 0, 144,
         -1, Double.NaN, Double.NaN, Double.NaN);
      DeferredDamageQueue.clear();
      try {
         // The central cell (224,49,-224) was removed on the previous tick. Neither a hard
         // backing nor a contact on the same edge belonging to a different body can replace it.
         assertTrue(DeferredDamageQueue.enqueue(ground(138, body.levelKey(), 224, 48, -224), 0));
         assertTrue(DeferredDamageQueue.enqueue(ground(138, body.levelKey(), 224, 49, -225), 1));
         assertTrue(DeferredDamageQueue.enqueue(ground(137, body.levelKey(), 223, 49, -224), 0));
         assertTrue(DeferredDamageQueue.enqueue(ground(138, "minecraft:the_nether", 223, 49, -224), 0));
         assertTrue(DeferredDamageQueue.enqueue(ground(138, body.levelKey(), 222, 49, -224), 0));
         assertNull(DeferredDamageQueue.contactAtSeam(body));
         var glass = new DeferredDamageEvent(138, body.levelKey(), "minecraft:glass",
            223, 49, -224, BRITTLE, 4318.07, 49.92, VictimInfo.Source.CALLBACK_BLOCK_POS, VictimInfo.Confidence.APPROX);
         assertTrue(DeferredDamageQueue.enqueue(glass, 0));
         assertSame(glass, DeferredDamageQueue.contactAtSeam(body));
         assertEquals(6, DeferredDamageQueue.drainAll().size());
      } finally {
         DeferredDamageQueue.clear();
      }
   }

   private static DeferredDamageEvent ground(long tick, String level, int x, int y, int z) {
      return new DeferredDamageEvent(tick, level, "minecraft:bedrock", x, y, z, HIGH_STRENGTH, 9000, Double.MAX_VALUE,
         VictimInfo.Source.CALLBACK_BLOCK_POS, VictimInfo.Confidence.APPROX);
   }

   @Test
   void aYieldingPaneDoesNotPayForDestroyingTheOuterRingOrCapThePenetrationBudget() {
      double iron = BlockHardnessProfile.breakThresholdJ(5, 6, "minecraft:iron_block");
      double glass = BlockHardnessProfile.breakThresholdJ(0.3F, 0.3F, "minecraft:glass");
      assertFalse(StrikerTerrainProtection.canCrushOuterCell(METAL, BRITTLE, iron, glass));
      assertTrue(StrikerTerrainProtection.canCrushOuterCell(METAL, METAL, iron, iron));
      assertTrue(StrikerTerrainProtection.canCrushOuterCell(METAL, HIGH_STRENGTH, iron, Double.MAX_VALUE));
      assertTrue(StrikerTerrainProtection.canCrushOuterCell(METAL, BRITTLE, iron, 20 * glass));
      assertTrue(StrikerTerrainProtection.canCrushOuterCell(WOOD, BRITTLE, iron, glass));
      double share = StrikerTerrainProtection.computeShare(METAL, BRITTLE);
      var path = new Penetration.Path(1, 0, 0, 24);
      assertTrue(share < .25);
      assertEquals(34560, path.energy(120, 34560), 1e-8);
      assertEquals(32560, Penetration.residual(path.energy(120, 34560), 34560, 1000, 2, true), 1e-8);
   }
}
