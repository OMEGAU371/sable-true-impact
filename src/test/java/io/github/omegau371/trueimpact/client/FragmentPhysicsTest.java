package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FragmentPhysicsTest {
   private static final FragmentPhysics STONE = FragmentPhysics.of(Family.ROCK, MaterialClass.STONE, 6F);
   private static final FragmentPhysics IRON = FragmentPhysics.of(Family.METAL, MaterialClass.METAL, 6F);

   @Test
   void denserMaterialsLoseLessSpeedForTheSameFragmentShape() {
      var paper = FragmentPhysics.of(Family.CARDBOARD, MaterialClass.GENERIC, 1.5F);
      var wood = FragmentPhysics.of(Family.BOARD, MaterialClass.WOOD, 3F);
      var gold = FragmentPhysics.of(Family.GOLD, MaterialClass.METAL, 6F);
      // A plain block chip keeps the shape constant across all five materials.
      assertTrue(paper.airLoss(null) > wood.airLoss(null));
      assertTrue(wood.airLoss(null) > STONE.airLoss(null));
      assertTrue(STONE.airLoss(null) > IRON.airLoss(null));
      assertTrue(IRON.airLoss(null) > gold.airLoss(null));
      assertTrue(gold.airLoss(null) > 0);
   }

   @Test
   void liftChipsSparksAndStickyDropsKeepTheirOwnDragRegardlessOfTheSource() {
      for (var kind : new DebrisKind[]{DebrisKind.LIFT_CHIP, DebrisKind.SPARK, DebrisKind.SOUL,
         DebrisKind.GEL_BIT, DebrisKind.HONEY_DROP, DebrisKind.WATER_DROP, DebrisKind.LAVA_BEAD}) {
         assertEquals(1, IRON.airLoss(kind), kind.name());
         assertEquals(1, FragmentPhysics.LIQUID.airLoss(kind), kind.name());
      }
   }

   @Test
   void ironReboundsMoreThanStoneAndRougherContactsRetainLessTangentialSpeed() {
      assertTrue(IRON.bounce(null) > STONE.bounce(null));
      var smooth = STONE.withSable(2, 1, 0.1, 0.3);
      var rough = STONE.withSable(2, 1, 0.9, 0.3);
      assertTrue(rough.tangential() < smooth.tangential());
      assertTrue(rough.tangential() >= 0 && smooth.tangential() <= 1);
      assertTrue(STONE.withSable(2, 1, 0.1, 0.7).bounce(null) > smooth.bounce(null));
   }

   @Test
   void sableMassAndVolumeScaleTogetherWithoutChangingAirLoss() {
      var full = STONE.withSable(2, 1, 0.5, 0.2);
      var quarter = STONE.withSable(0.5, 0.25, 0.5, 0.2);
      var light = STONE.withSable(0.5, 1, 0.5, 0.2);
      assertEquals(full.density(), quarter.density(), 1e-10);
      assertEquals(full.airLoss(DebrisKind.FLINT), quarter.airLoss(DebrisKind.FLINT), 1e-10);
      assertTrue(light.airLoss(DebrisKind.FLINT) > full.airLoss(DebrisKind.FLINT));
   }

   @Test
   void invalidResistanceAndSablePropertiesCannotPoisonMotion() {
      for (double invalid : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
         assertUsable(FragmentPhysics.of(Family.DEFAULT, MaterialClass.GENERIC, (float)invalid));
         assertUsable(STONE.withSable(invalid, 1, 0.5, 0.2));
         assertUsable(STONE.withSable(2, invalid, 0.5, 0.2));
         assertUsable(STONE.withSable(2, 1, invalid, 0.2));
         assertUsable(STONE.withSable(2, 1, 0.5, invalid));
      }
      assertUsable(STONE.withSable(2, 0, 0.5, 0.2));
   }

   private static void assertUsable(FragmentPhysics profile) {
      assertTrue(Double.isFinite(profile.density()) && profile.density() > 0);
      assertTrue(Double.isFinite(profile.elasticity()) && Double.isFinite(profile.friction()));
      assertTrue(Double.isFinite(profile.airLoss(null)) && profile.airLoss(null) > 0);
      assertTrue(profile.bounce(null) >= 0 && profile.bounce(null) <= 1);
      assertTrue(profile.tangential() >= 0 && profile.tangential() <= 1);
   }

   @Test
   void gelLosesEnergyOnEachOfThreeBouncesThenStops() {
      double previous = 1;
      for (int count = 0; count < 3; count++) {
         double bounce = FragmentFlight.gelBounce(count);
         assertTrue(bounce > 0 && bounce < previous);
         previous = bounce;
      }
      assertEquals(0, FragmentFlight.gelBounce(3));
      assertEquals(0, FragmentFlight.gelBounce(100));
   }

   @Test
   void meltingStartsAfterTwoTicksAndEasesIntoItsFinalShapeAtSixteen() {
      assertEquals(0, FragmentFlight.melt(-1));
      assertEquals(0, FragmentFlight.melt(2));
      assertEquals(1, FragmentFlight.melt(16));
      assertEquals(1, FragmentFlight.melt(100));
      for (float t = 2; t < 16; t += 0.25F) {
         double step = FragmentFlight.melt(t + 0.25F) - FragmentFlight.melt(t);
         assertTrue(step > 0 && step < 0.05, "tick " + t);
      }
      double middle = FragmentFlight.melt(9.25F) - FragmentFlight.melt(9);
      assertTrue(FragmentFlight.melt(2.25F) < middle);
      assertTrue(1 - FragmentFlight.melt(15.75F) < middle);
   }
}
