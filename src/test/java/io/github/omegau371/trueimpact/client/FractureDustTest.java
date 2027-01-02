package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FractureDustTest {
   @Test void glassRetainsShardsAtLowWorkEvenWhenAWholePaneBreaksAtSpeed() {
      var light = FractureDust.glass(false, 45, 0);
      assertEquals(DustProfile.Size.SMALL, light.size());
      var budget = new FractureDust.Budget();
      assertEquals(0, light.amount(DustProfile.FINES, budget, true, false, 2, 0, 2, 0, false, 12));
      for (var plan : new FractureDust[]{FractureDust.glass(true, 45, 0),
            FractureDust.glass(false, 45, 0.2), FractureDust.glass(false, 360, 0)}) {
         assertEquals(DustProfile.Size.MEDIUM, plan.size());
         for (int n = 1; n <= 72; n++) {
            int puffs = plan.amount(DustProfile.FINES, budget, true, false, n, 0, n, 0, false, 1);
            if (n == 1) assertEquals(0, puffs);
            else assertTrue(puffs >= 1 && puffs <= 2 && puffs < n);
            var intact = ImpactPowder.split(n, puffs, 0, 0, 12);
            assertEquals(n, intact.chips() + intact.dust());
            assertTrue(intact.chips() >= 1);
            assertEquals(0, ImpactPowder.split(n, puffs, 0, 1, 12).chips());
         }
      }
   }

   @Test void overloadedGlassWallsShareFinesEvenWithOneSlotPerCell() {
      var plan = FractureDust.glass(true, 45, 0);
      for (int slots = 1; slots <= 2; slots++) {
         var budget = new FractureDust.Budget();
         int puffs = 0;
         for (int i = 0; i < 48; i++) {
            int count = plan.amount(DustProfile.FINES, budget, true, false, slots, 0, slots, 0, false, 48);
            assertTrue(count >= 0 && count <= 1);
            puffs += count;
         }
         assertEquals(Math.round(48 * slots * 0.12), puffs);
      }
   }

   @Test void sawdustStaysSmallAndLeavesRoomForSplinters() {
      var wood = DustProfile.WOOD;
      var weak = FractureDust.plan(wood, Family.BOARD, "oak_planks", MaterialClass.WOOD, 2, 3, 90, 0);
      var normal = FractureDust.plan(wood, Family.LOG, "birch_log", MaterialClass.WOOD, 2, 2, 360, 0);
      var strong = FractureDust.plan(wood, Family.BAMBOO, "bamboo_block", MaterialClass.WOOD, 2, 2, 9000, 1);
      assertEquals(DustProfile.Size.SMALL, weak.size());
      assertEquals(DustProfile.Size.MEDIUM, normal.size());
      assertEquals(normal.size(), strong.size());
      assertFalse(wood.supports(DustProfile.Size.LARGE));
      var budget = new FractureDust.Budget();
      assertEquals(0, normal.amount(wood, budget, false, false, 11, 0, 8, 0, false, 1));
      assertEquals(0, normal.amount(wood, budget, true, false, 2, 0, 2, 0, false, 1));
      assertEquals(1, normal.amount(wood, budget, true, false, 4, 0, 4, 0, false, 1));
      int shared = 0;
      for (int i = 0; i < 12; i++) shared += normal.amount(wood, budget, true, false, 4, 0, 4, 0, false, 12);
      assertEquals(5, shared);
      assertEquals(0, normal.amount(wood, budget, true, false, 2, 0, 2, 0, false, 24));
      assertEquals(1, weak.amount(wood, budget, true, false, 10, 69, 7, 0, false, 1));
      assertEquals(2, normal.amount(wood, budget, true, false, 11, 72, 8, 0, false, 1));
      assertEquals(3, strong.amount(wood, budget, true, false, 48, 144, 12, 1, false, 1));
      // Each packet starts a new budget. Check both the first allocation and its group total.
      var collapse = new FractureDust.Budget();
      int total = strong.amount(wood, collapse, true, false, 19, 0, 4, 1, true, 36);
      assertEquals(2, total);
      for (int i = 1; i < 36; i++) total += strong.amount(wood, collapse, true, false, 19, 0, 4, 1, true, 36);
      assertEquals(65, total);
   }

   @Test void ordinaryLooseBreaksLeaveMostSlotsForFragments() {
      assertEquals(0, FractureDust.gentleAmount(false, 30, 12));
      assertEquals(0, FractureDust.gentleAmount(true, 2, 2));
      assertEquals(1, FractureDust.gentleAmount(true, 4, 4));
      assertEquals(1, FractureDust.gentleAmount(true, 24, 1));
      assertEquals(4, FractureDust.gentleAmount(true, 11, 8));
      assertEquals(6, FractureDust.gentleAmount(true, 30, 12));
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
      assertEquals(24, shale.size().pixels);
      assertEquals(32, stone.size().pixels);
      assertEquals(32, sand.size().pixels);
      assertEquals(24, new FractureDust.Layers().next(DustProfile.ROCK, stone.size(), 1, 2, 0).pixels);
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
      assertEquals(6, new FractureDust.Budget().take(24, strong.fraction()));
   }

   @Test void extraChipsFeedAFewMorePuffsButDoNotChangeTheSizeTier() {
      var rock = sample("stone", 1.5F, 360, 0);
      var budget = new FractureDust.Budget();
      assertEquals(4, rock.amount(DustProfile.ROCK, budget, true, false, 11, 72, 8, 0, false, 1));
      assertEquals(DustProfile.Size.LARGE, rock.size());
      var loose = new FractureDust(DustProfile.Size.LARGE, 1);
      for (var p : new DustProfile[]{DustProfile.SAND, DustProfile.DIRT, DustProfile.SNOW, DustProfile.GRAVEL, DustProfile.POWDER}) {
         assertEquals(0, loose.amount(p, budget, false, true, 11, 0, 8, 0, false, 1));
         assertEquals(6, loose.amount(p, budget, true, true, 11, 72, 8, 0, false, 1));
         assertEquals(6, loose.amount(p, budget, true, true, 24, 144, 12, 0, false, 1));
      }
      assertEquals(4, loose.amount(DustProfile.DIRT, budget, true, false, 19, 0, 4, .65, true, 36));
      for (int n = 2; n < 32; n++) {
         assertTrue(loose.amount(DustProfile.POWDER, budget, true, false, n, 0, n, 1, true, 7) < n);
      }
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
