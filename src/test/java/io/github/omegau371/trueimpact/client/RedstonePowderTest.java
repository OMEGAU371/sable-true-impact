package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RedstonePowderTest {
   @Test
   void singleLinesHaveLittleDustEvenUnderHeavyImpacts() {
      var wire = plan("redstone_wire");
      var block = plan("redstone_block");
      assertEquals(1, RedstonePowder.amount(RedstonePowder.wireLimit(140), wire.fraction()));
      assertEquals(2, RedstonePowder.amount(RedstonePowder.wireLimit(2000), wire.fraction()));
      assertEquals(2, RedstonePowder.amount(RedstonePowder.wireLimit(50000), wire.fraction()));
      assertEquals(2, RedstonePowder.amount(24, block.fraction()));
      for (int total = 0; total <= 72; total++) {
         int powder = RedstonePowder.amount(total, wire.fraction());
         assertTrue(powder >= 0 && powder <= Math.max(0, total - 1));
      }
   }

   @Test
   void largerCloudsRequireBothLooseMaterialAndImpactEnergy() {
      assertEquals(DustProfile.Size.MEDIUM, size(1, 50000));
      assertEquals(DustProfile.Size.MEDIUM, size(2, 50000));
      assertEquals(DustProfile.Size.MEDIUM, size(8, 1000));
      assertEquals(DustProfile.Size.LARGE, size(3, 2700));
      assertEquals(DustProfile.Size.LARGE, size(6, 3500));
      assertEquals(DustProfile.Size.WIDE, size(5, 5400));
   }

   private static DustProfile.Size size(int count, double energy) {
      return DustProfile.REDSTONE.size(energy, RedstonePowder.area(count, energy));
   }

   @Test
   void smallBurstsLeaveBudgetForOtherBreaksInTheSameFrame() {
      var budget = new ImpactParticleBudget();
      assertEquals(5, budget.takeImpact(1, 1, 48, 60, 4, 1, true, false, true, 1, 5));
      assertEquals(16, budget.takeImpact(1, 1, 48, 60, 4, 1, true, false, true, 1));
      assertEquals(21, budget.peak());
      assertEquals(0, budget.takeImpact(2, 1, 0, 60, 4, 1, true, false, true, 1, 5));
   }

   private static FractureDust plan(String path) {
      return FractureDust.plan(DustProfile.REDSTONE, DebrisKind.Family.REDSTONE_DEVICE, path,
         MaterialClass.GENERIC, 0, 0, 10000, 1);
   }

   @Test
   void chargeNeverExceedsSourceAndFadesBeforeTheLastFrame() {
      for (int power = 0; power <= 15; power++) {
         assertEquals(power, RedstonePowder.charge(power, 0));
         if (power > 0) assertTrue(RedstonePowder.charge(power, 1) < power);
         for (int i = 0; i < 24; i++) {
            int initial = RedstonePowder.charge(power, i);
            int last = power;
            for (int age = 0; age <= 15; age++) {
               int current = RedstonePowder.remaining(initial, age);
               assertTrue(current <= last && current >= 0);
               if (age <= 3) assertEquals(initial, current);
               last = current;
            }
            assertEquals(0, last);
         }
      }
   }

   @Test
   void grayscaleMasksCannotAddOrangeOrPinkHighlights() throws Exception {
      for (String name : new String[]{"red_live", "red_mote", "red_wire", "red_warm", "red_grain"}) {
         check("impact/debris/" + name);
      }
   }

   @Test
   void cloudsHaveContinuousShadedInteriorsAndLoseChargeBeforeDissolving() throws Exception {
      for (var size : DustProfile.Size.values()) {
         if (!DustProfile.REDSTONE.supports(size)) continue;
         int lifetime = DustProfile.REDSTONE.lifetime(size, 0);
         for (int level = 0; level <= 15; level++) {
            int last = level;
            for (int tick = 0; tick < lifetime; tick++) {
               int value = RedstonePowder.cloudCharge(level, tick, lifetime);
               assertTrue(value >= 0 && value <= last);
               if (tick <= lifetime / 3) assertEquals(level, value);
               last = value;
            }
            assertEquals(0, last);
         }
         var texture = DustProfile.REDSTONE.texture(size, 4);
         try (var in = getClass().getResourceAsStream("/assets/true_impact/textures/particle/" + texture + ".png")) {
            var image = ImageIO.read(in);
            var tones = new java.util.HashSet<Integer>();
            int interior = 0;
            for (int y = 1; y < size.pixels - 1; y++) for (int x = 1; x < size.pixels - 1; x++) {
               int pixel = image.getRGB(x, y);
               if (pixel >>> 24 == 0) continue;
               tones.add(pixel >> 16 & 255);
               if ((image.getRGB(x - 1, y) & image.getRGB(x + 1, y)
                  & image.getRGB(x, y - 1) & image.getRGB(x, y + 1)) >>> 24 != 0) interior++;
            }
            assertTrue(interior > size.pixels / 2 && tones.size() >= 3);
         }
      }
   }

   private static void check(String name) throws Exception {
      try (var in = RedstonePowderTest.class.getResourceAsStream("/assets/true_impact/textures/particle/" + name + ".png")) {
         var image = ImageIO.read(in);
         for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            int pixel = image.getRGB(x, y);
            if (pixel >>> 24 == 0) continue;
            assertEquals(pixel & 255, pixel >> 8 & 255, name);
            assertEquals(pixel & 255, pixel >> 16 & 255, name);
         }
      }
   }
}
