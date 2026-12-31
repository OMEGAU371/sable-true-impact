package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FractureDustTest {
   @Test void ordinaryLooseBreaksLeaveMostSlotsForFragments() {
      assertEquals(0, FractureDust.gentleAmount(false, 30, 12));
      assertEquals(0, FractureDust.gentleAmount(true, 2, 2));
      assertEquals(1, FractureDust.gentleAmount(true, 4, 4));
      assertEquals(1, FractureDust.gentleAmount(true, 24, 1));
      assertEquals(5, FractureDust.gentleAmount(true, 30, 12));
   }

   @Test void onlyFastEnergeticBreaksCanProduceLargeLooseClouds() {
      for (var p : new DustProfile[]{DustProfile.SAND, DustProfile.POWDER, DustProfile.SNOW, DustProfile.GRAVEL, DustProfile.DIRT}) {
         assertTrue(FractureDust.gentle(p, true, false, 8500));
         assertTrue(FractureDust.gentle(p, true, true, 1999));
         assertTrue(FractureDust.gentle(p, false, true, 8500));
         assertFalse(FractureDust.gentle(p, true, true, 2000));
      }
      assertFalse(FractureDust.gentle(DustProfile.ROCK, true, false, 800));
      assertFalse(FractureDust.gentle(DustProfile.REDSTONE, true, false, 800));
   }

   private static FractureDust sample(String id, float hardness, double energy, double area) {
      return FractureDust.plan(DustProfile.ROCK, Family.identify("minecraft", id), id,
         MaterialClass.STONE, hardness, 6, energy, area);
   }

   @Test
   void friabilityIsSensitiveToEachMaterialProperty() {
      double base = FractureDust.friability(0.7, 0.25, 0.05);
      assertTrue(FractureDust.friability(0.8, 0.25, 0.05) > base);
      assertTrue(FractureDust.friability(0.7, 0.60, 0.05) < base);
      assertTrue(FractureDust.friability(0.7, 0.25, 0.55) < base);
   }

   @Test
   void equalEnergySeparatesRockTypes() {
      var shale = sample("deepslate", 3, 2000, 0);
      var stone = sample("stone", 1.5F, 2000, 0);
      var brick = sample("bricks", 2, 2000, 0);
      var sand = sample("sandstone", 0.8F, 2000, 0);
      assertTrue(shale.fraction() < stone.fraction() && stone.fraction() < brick.fraction()
         && brick.fraction() < sand.fraction());
      assertEquals(16, shale.size().pixels);
      assertEquals(24, stone.size().pixels);
      assertEquals(32, sand.size().pixels);
      assertEquals(16, new FractureDust.Layers().next(DustProfile.ROCK, stone.size(), 1, 2, 0).pixels);
   }

   @Test
   void lightFracturesAndBroadCollapsesDoNotLookIdentical() {
      assertNull(sample("stone", 1.5F, 20, 0));
      var light = sample("stone", 1.5F, 240, 0);
      var strong = sample("stone", 1.5F, 2000, 0);
      var broad = sample("stone", 1.5F, 2000, 1);
      assertTrue(light.fraction() < strong.fraction() && strong.fraction() < broad.fraction());
      assertEquals(16, light.size().pixels);
      assertEquals(32, broad.size().pixels);
      assertEquals(4, new FractureDust.Budget().take(24, strong.fraction()));
   }

   @Test
   void keepChipsAndExcludeSolidOresWithoutHostRock() {
      assertNull(sample("ancient_debris", 30, 9000, 1));
      assertNull(sample("raw_copper_block", 5, 9000, 1));
      assertNotNull(sample("diamond_ore", 3, 2000, 0));
      for (int n = 1; n <= 72; n++) {
         var plan = sample("sandstone", 0.8F, 9000, 1);
         assertTrue(new FractureDust.Budget().take(n, plan.fraction()) <= n / 2);
      }
   }
}
