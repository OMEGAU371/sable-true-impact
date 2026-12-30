package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.HashSet;
import java.util.Random;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ImpactCloudTest {
   @Test
   void isolatedHitsNeedHigherEnergyThanMultipleNearbyBreaks() {
      assertEquals(0, ImpactCloud.scale(1, 920, 920));
      assertEquals(1, ImpactCloud.scale(1, 1800, 9000));
      assertTrue(ImpactCloud.scale(3, 2700, 900) > 0);
      assertEquals(1, ImpactCloud.scale(12, 10800, 900));
      assertTrue(ImpactCloud.scale(12, 240, 20) < 0.05);
   }

   @Test
   void aSingleSlotIsEnoughAndChipsSurviveLargerGrants() {
      for (var p : DustProfile.values()) {
         if (p == DustProfile.ROCK) continue;
         for (double size : new double[]{0, 0.5, 1}) {
            assertEquals(0, p.amount(0, size, 0));
            assertEquals(1, p.amount(1, size, 0));
            for (int granted = 2; granted <= 48; granted++) {
               int dust = p.amount(granted, size, 0);
               assertTrue(dust > 0 && dust < granted);
            }
         }
      }
   }

   @Test
   void stoneKeepsAtLeastSevenOfEightFullPacketSlotsForChips() {
      var rock = DustProfile.ROCK;
      assertEquals(0, rock.amount(1, 0, 0));
      assertEquals(1, rock.amount(6, 0, 0));
      assertEquals(1, rock.amount(12, 1, 0));
      for (int stride : new int[]{1, 2, 3, 4, 6, 8, 12}) {
         int dust = 0;
         for (int prior = 0; prior < 48; prior += stride) dust += rock.amount(stride, 1, prior);
         assertEquals(6, dust);
      }
      assertEquals(8, rock.size(15, 0).pixels);
      assertEquals(16, rock.size(9000, 1).pixels);
      assertEquals(48, DustProfile.GRAVEL.size(9000, 1).pixels);
      assertEquals(48, DustProfile.POWDER.size(9000, 1).pixels);
   }

   @Test
   void aFastLowFrontLeadsTheRisingCloudAndInheritsMotionOnce() {
      var basis = new FragmentMotion.Spray(FragmentMotion.UP);
      for (var p : DustProfile.values()) {
         var low = p.launch(basis, FragmentMotion.STILL, 0.2, 1, false, new Random(3));
         var high = p.launch(basis, FragmentMotion.STILL, 0.2, 1, true, new Random(3));
         var moving = p.launch(basis, FragmentMotion.inherit(true, 8, 0, 0), 0.2, 1, true, new Random(3));
         assertTrue(low.y() < high.y());
         assertTrue(Math.hypot(low.x(), low.z()) > Math.hypot(high.x(), high.z()));
         assertEquals(0.4, moving.x() - high.x(), 1e-9);
         assertEquals(high.y(), moving.y());
      }
   }

   @Test
   void groundDustStartsOnTheExitFaceEvenForDiagonalHits() {
      assertEquals(0.50, DustProfile.toSurface(-3.5, 49.5, 12.5, FragmentMotion.UP).y());
      var v = DustProfile.toSurface(0.5, 0.5, 0.5, new FragmentMotion(-2, 1, 0).unitOrUp());
      assertEquals(-0.50, v.x(), 1e-9);
      assertEquals(0.25, v.y(), 1e-9);
   }

   @Test
   void explicitSurfaceAndTangentJitterDoNotAddASecondLift() {
      assertEquals(FragmentMotion.STILL, DustProfile.toSurface(0.5, 50, -0.5, FragmentMotion.UP));
      var basis = new FragmentMotion.Spray(FragmentMotion.UP);
      for (int i = 0; i < 50; i++) {
         assertEquals(0, basis.sample(FragmentMotion.STILL, 0.14, 0, new Random(i)).y());
      }
   }

   @Test
   void strongerImpactsChooseDenserCanvases() {
      assertEquals(8, DustProfile.Size.choose(16, 0).pixels);
      assertEquals(16, DustProfile.Size.choose(400, 0).pixels);
      assertEquals(24, DustProfile.Size.choose(1900, 0).pixels);
      assertEquals(32, DustProfile.Size.choose(4700, 0.45).pixels);
      assertEquals(48, DustProfile.Size.choose(9000, 1).pixels);
   }

   @Test
   void evenTheBriefestLargeCloudOutlastsAllSmallerClouds() {
      int previous = 0;
      for (var size : DustProfile.Size.values()) {
         int longest = 0;
         for (var profile : DustProfile.values()) {
            if (!profile.supports(size)) continue;
            assertTrue(profile.lifetime(size, 0) > previous);
            longest = Math.max(longest, profile.lifetime(size, 2));
         }
         previous = longest;
      }
      assertEquals(62, previous);
   }

   @Test
   void shortestLifespanVisitsEveryFrameThenFades() {
      for (var p : DustProfile.values()) {
         int ticks = p.lifetime(DustProfile.Size.SMALL, 0);
         var frames = new HashSet<Integer>();
         for (int i = 0; i < ticks; i++) {
            frames.add(DustProfile.frame(i, ticks));
            float alpha = DustProfile.opacity((float)i / ticks);
            assertTrue(alpha > 0 && alpha <= 1);
         }
         assertEquals(DustProfile.FRAMES, frames.size());
         assertEquals(DustProfile.FRAMES - 1, DustProfile.frame(ticks, ticks));
      }
      assertEquals(0, DustProfile.opacity(1));
   }

   @Test
   void allContactTexturesAreNonemptyTransparentPixelArt() throws Exception {
      for (var profile : DustProfile.values()) {
         for (var size : DustProfile.Size.values()) if (profile.supports(size)) checkTextures(profile, size);
      }
   }

   private static void checkTextures(DustProfile profile, DustProfile.Size size) throws Exception {
      for (int i = 0; i < DustProfile.FRAMES; i++) {
         String name = "/assets/true_impact/textures/particle/" + profile.texture(size, i) + ".png";
         try (var in = ImpactCloudTest.class.getResourceAsStream(name)) {
            assertNotNull(in, name);
            var img = ImageIO.read(in);
            assertEquals(size.pixels, img.getWidth());
            assertEquals(size.pixels, img.getHeight());
            int ink = 0;
            for (int y = 0; y < size.pixels; y++) {
               for (int x = 0; x < size.pixels; x++) {
                  if (img.getRGB(x, y) >>> 24 != 0) ink++;
               }
            }
            assertTrue(ink > 0 && ink < size.pixels * size.pixels, name);
         }
      }
   }
}
