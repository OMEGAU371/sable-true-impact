package io.github.omegau371.trueimpact.client;

import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.client.DebrisKind.*;
import static io.github.omegau371.trueimpact.client.FragmentFlight.*;
import static org.junit.jupiter.api.Assertions.*;

class FragmentDynamicsTest {
   @Test
   void slimeIsTranslucentWithoutChangingGlueOrWater() {
      for (var kind : new DebrisKind[]{GEL_BIT, GEL_CUBE}) {
         assertEquals(0.68F, WallFilm.of(kind).coverage(kind));
      }
      assertEquals(1F, WallFilm.of(SIM_GLUE).coverage(SIM_GLUE));
      assertEquals(0.65F, WallFilm.of(WATER_DROP).coverage(WATER_DROP));
      assertEquals(0.66F, WallFilm.of(HONEY_DROP).coverage(HONEY_DROP));
   }

   @Test
   void aFullBurstOfWetDropsHasDistinctSubpixelDepths() {
      var heights = new java.util.HashSet<Float>();
      for (int i = 0; i < 72; i++) {
         float y = GroundDrop.plane();
         assertTrue(y >= 0.003F && y < 0.0125F);
         assertTrue(heights.add(y));
      }
   }

   @Test
   void onlyDropsAndGelCanLeaveFilmsOnWalls() {
      assertNull(WallFilm.of(null));
      for (var kind : DebrisKind.values()) {
         WallFilm expected = switch (kind) {
            case WATER_DROP -> WallFilm.WATER;
            case CAKE_CREAM, CAKE_BEAD -> WallFilm.CREAM;
            case CHOCOLATE_DROP -> WallFilm.CHOCOLATE;
            case GEL_CUBE, GEL_BIT, SIM_GLUE -> WallFilm.GEL;
            case HONEY_DROP, HONEY_BEAD -> WallFilm.HONEY;
            case LAVA_DROP, LAVA_BEAD -> WallFilm.LAVA;
            default -> null;
         };
         assertSame(expected, WallFilm.of(kind), kind.name());
      }
   }

   @Test
   void filmsHoldThenAccelerateOnlyDownwardToTheirOwnTerminalSpeed() {
      assertRunoff(WallFilm.WATER, 1, 14, 0.065);
      assertRunoff(WallFilm.GEL, 5, 22, 0.032);
      assertRunoff(WallFilm.HONEY, 7, 36, 0.019);
      assertRunoff(WallFilm.CREAM, 10, 35, 0.012);
      assertRunoff(WallFilm.CHOCOLATE, 5, 29, 0.024);
      assertRunoff(WallFilm.LAVA, 9, 43, 0.014);
   }

   private static void assertRunoff(WallFilm film, int hold, int run, double terminal) {
      assertEquals(hold + run, film.duration());
      assertEquals(0, film.speed(hold, 1));
      assertEquals(0, film.speed(hold + 2, 0));
      assertEquals(0, film.speed(hold + 2, -0.04));
      double first = film.speed(hold + 1, 0.001);
      assertTrue(first > 0 && first < terminal);
      assertEquals(2 * first, film.speed(hold + 2, 0.001), 1e-12);
      assertEquals(2 * first, film.speed(hold + 1, 0.002), 1e-12);
      assertEquals(terminal, film.speed(film.duration(), 0.04));
      assertEquals(terminal, film.speed(hold + 1, 10));
   }

   @Test
   void streaksFadeContinuouslyDuringTheirLastTenTicks() {
      for (var film : WallFilm.values()) {
         int end = film.duration();
         assertEquals(0.8F, film.opacity(0));
         assertEquals(film.opacity(0), film.opacity(end - 10));
         assertEquals(0.4F, film.opacity(end - 5));
         for (float t = end - 10; t < end; t += 0.5F) {
            assertTrue(film.opacity(t) > film.opacity(t + 0.5F), film.name());
         }
         assertEquals(0F, film.opacity(end));
         assertEquals(0F, film.opacity(end + 1));
      }
   }

   @Test
   void liftCrystalsAlwaysIgnoreGravityWithoutFluttering() {
      for (var kind : new DebrisKind[]{LEVITITE_TIP, PEARL_TIP, LIFT_CHIP}) {
         assertEquals(0, kind.weight, kind.name());
         assertFalse(kind.floats(), kind.name());
         assertTrue(kind.drag > 0 && kind.drag < 1);
      }
   }

   @Test
   void suspendedLiftChipsShrinkOverFourSecondsWithoutChangingOtherLifetimes() {
      assertEquals(MAX_AGE, airborneLife(null));
      for (var kind : DebrisKind.values()) {
         int life = airborneLife(kind);
         if (kind != LEVITITE_TIP && kind != PEARL_TIP && kind != LIFT_CHIP && kind != BLEND_MOTE) {
            assertEquals(MAX_AGE, life);
            continue;
         }
         assertEquals(680, life);
         assertEquals(1F, scale(600, life));
         assertEquals(0.5F, scale(640, life));
         assertEquals(0F, scale(680, life));
         for (int i = 600; i < life; i++) assertTrue(scale(i, life) > scale(i + 1, life));
      }
   }

   @Test
   void cooledWallChipsStaySolidAfterReleaseAndFadeOnlyWhileAttached() {
      assertTrue(LavaCooling.SOLID < WallFilm.LAVA.duration());
      assertEquals(0, LavaCooling.light(LavaCooling.SOLID));
      assertNull(WallFilm.of(LAVA_CRUST));
      assertTrue(LAVA_CRUST.weight > 0 && LAVA_CRUST.bounce > 0);
      assertEquals(1F, LavaCooling.opacity(20));
      assertEquals(0.5F, LavaCooling.opacity(35));
      assertEquals(0F, LavaCooling.opacity(50));
      for (int i = 20; i < 50; i++) assertTrue(LavaCooling.opacity(i) > LavaCooling.opacity(i + 1));
   }

   @Test
   void lavaLosesItsGlowBeforeTheCrustFinishesCooling() {
      assertEquals(15, LavaCooling.light(0));
      assertEquals(0xffffff, LavaCooling.tint(8));
      assertEquals(0xf6bb98, LavaCooling.tint(20));
      assertEquals(0xa46962, LavaCooling.tint(32));
      for (int age = 1; age <= 48; age++) {
         assertTrue(LavaCooling.light(age) <= LavaCooling.light(age - 1));
         int rgb = LavaCooling.tint(age);
         if (age <= 8) assertEquals(LavaCooling.tint(0), rgb);
         else assertTrue(luma(rgb) < luma(LavaCooling.tint(age - 1)), "age " + age);
      }
      assertTrue(LavaCooling.light(44) > 0);
      assertEquals(0, LavaCooling.light(45));
      assertEquals(0x3b3846, LavaCooling.tint(48));
      assertEquals(0, LavaCooling.light(TIMEOUT));
      assertEquals(LavaCooling.tint(48), LavaCooling.tint(TIMEOUT));
   }

   @Test
   void whiteTexelFilmsStayOrangeBeforeCoolingToBasalt() {
      assertEquals(0xe66410, LavaCooling.filmColor(0));
      assertEquals(LavaCooling.filmColor(0), LavaCooling.filmColor(8));
      assertEquals(0xca4e06, LavaCooling.filmColor(20));
      assertEquals(0x723232, LavaCooling.filmColor(32));
      assertEquals(0x32333d, LavaCooling.filmColor(LavaCooling.SOLID));
      assertEquals(LavaCooling.filmColor(LavaCooling.SOLID), LavaCooling.filmColor(TIMEOUT));
      for (int age = 9; age <= LavaCooling.SOLID; age++) {
         assertTrue(luma(LavaCooling.filmColor(age)) < luma(LavaCooling.filmColor(age - 1)));
      }
   }

   // The crust turns blue-grey, so the blue channel rises even as the drop darkens.
   private static int luma(int rgb) {
      return 299 * (rgb >> 16 & 255) + 587 * (rgb >> 8 & 255) + 114 * (rgb & 255);
   }

   @Test
   void tumblingPlatesLoseMoreSpeedBroadsideWithoutGainingEnergyOrReversing() {
      float broadside = (float)(Math.PI / 2);
      for (var kind : new DebrisKind[]{WOOD_BLADE, BLADE_EDGE, BRASS_TIP, FRAME_JOINT,
         COPPER_CURL, COPPER_CHIP, CORRUGATION, CARD_FLAP}) {
         assertEquals(kind.drag, drag(kind, 0, broadside));
         assertTrue(drag(kind, 0.25, broadside) < drag(kind, 0.25, 0));
         assertEquals(drag(kind, 0.25, broadside), drag(kind, 0.25, -broadside));
         assertEquals(0.76 * kind.drag, drag(kind, 1e6, 0), 1e-12);
         for (double speedSquared : new double[]{0.001, 0.25, 1, 16, 1e6}) {
            double factor = drag(kind, speedSquared, broadside);
            assertTrue(factor > 0 && factor <= kind.drag);
            assertTrue(speedSquared * factor * factor <= speedSquared);
         }
      }
   }

   @Test
   void heavyPiecesKeepTheirWeightAndIgnoreBroadsideDrag() {
      assertEquals(0.98, drag(null, 16, 1));
      for (var kind : new DebrisKind[]{BRICK, GOLD_NUGGET, BUSHING, CHAIN_LINK, PEBBLE}) {
         assertTrue(kind.weight >= 1);
         assertEquals(kind.drag, drag(kind, 1e6, 1));
      }
   }

   @Test
   void fourDecreasingPulsesReleaseExactlyTheReservedHalfOfTheLaunch() {
      assertEquals(0, release(0));
      double launched = 0.5;
      double[] fractions = {0.4, 0.3, 0.2, 0.1};
      for (int age = 1; age <= 4; age++) {
         assertEquals(fractions[age - 1], release(age), 1e-12);
         launched += 0.5 * release(age);
         assertTrue(launched <= 1 + 1e-12);
      }
      assertEquals(1, launched, 1e-12);
      assertEquals(0, release(5));
      assertEquals(0, release(TIMEOUT));
   }
}
