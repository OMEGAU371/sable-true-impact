package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.ParticleSettings;
import io.github.omegau371.trueimpact.client.DustProfile.Size;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ImpactPowderTest {
   @Test void dryBreaksKeepChangingAboveTheOldPowerCeiling() {
      double prev = -1;
      int chips = Integer.MAX_VALUE;
      int dust = 0;
      for (double energy : new double[]{360, 1800, 7200, 30000}) {
         double fraction = ImpactPowder.fraction(energy, 1.5F, 6, MaterialClass.STONE);
         var split = ImpactPowder.split(92, 4, 0, fraction, 1);
         assertTrue(fraction > prev);
         assertTrue(split.chips() < chips && split.dust() > dust);
         prev = fraction;
         chips = split.chips();
         dust = split.dust();
      }
      assertEquals(0, chips);
      assertEquals(24, dust);
      assertEquals(1, prev);
      assertEquals(Size.HEAVY, ImpactPowder.peak(Size.SMALL, prev));
   }

   @Test void hardMetalsDelayPowderAndInvalidInputsNeverPulverize() {
      var stone = ImpactPowder.fraction(7200, 1.5F, 6, MaterialClass.STONE);
      assertTrue(ImpactPowder.fraction(7200, 5, 6, MaterialClass.METAL) < stone);
      assertEquals(0, ImpactPowder.fraction(360, .3F, .3F, MaterialClass.BRITTLE));
      assertEquals(0, ImpactPowder.fraction(1000000, -1, 6, MaterialClass.HIGH_STRENGTH));
      for (double energy : new double[]{Double.NaN, 0, -1, Double.POSITIVE_INFINITY}) {
         assertEquals(0, ImpactPowder.fraction(energy, 1, 2, MaterialClass.WOOD));
      }
   }

   @Test void gritTakesOverBetweenIntactChipsAndPureDust() {
      var ordinary = ImpactPowder.split(92, 6, 2, 0, 1);
      var onset = ImpactPowder.split(92, 6, 2, 0.2, 1);
      var middle = ImpactPowder.split(92, 6, 2, 0.6, 1);
      var late = ImpactPowder.split(92, 6, 2, 0.9, 1);
      assertEquals(new ImpactPowder.Split(84, 0, 6, 2), ordinary);
      assertTrue(onset.grit() > 0 && onset.grit() < middle.grit());
      assertTrue(middle.grit() > 46 && middle.grit() > middle.chips());
      assertTrue(late.grit() > 0 && late.grit() < middle.grit());
      assertTrue(late.chips() < middle.chips() && late.dust() > middle.dust());
      assertEquals(new ImpactPowder.Split(0, 0, 24, 0), ImpactPowder.split(92, 6, 2, 1, 1));
      assertTrue(ImpactPowder.split(16, 2, 0, 0.6, 24).grit() > 0);
   }

   @Test void fasterJetsPointOutOfTheFaceAndPreserveTheWholeSourceVelocity() {
      var normal = new FragmentMotion(-2, 3, -5).unitOrUp();
      var face = new FragmentMotion.Spray(normal);
      var body = FragmentMotion.inherit(true, 8, -12, 3);
      var rotor = new RotorMotion(FragmentMotion.UP.scaled(2), normal);
      var source = rotor.inherit(body, new FragmentMotion(0, 0, 0.25));
      assertEquals(body.x() + 0.5, source.x(), 1e-10);
      for (int seed = 0; seed < 50; seed++) {
         var weak = ImpactPowder.launchGrit(FragmentMotion.STILL, face, normal, 0.15, ParticleSettings.DEFAULT, new Random(seed));
         var kick = ImpactPowder.launchGrit(FragmentMotion.STILL, face, normal, 0.8, ParticleSettings.DEFAULT, new Random(seed));
         assertTrue(kick.lengthSquared() > weak.lengthSquared());
         assertTrue(kick.x()*normal.x() + kick.y()*normal.y() + kick.z()*normal.z() > 0);
         var fast = ImpactPowder.launchGrit(source, face, normal, 0.8, ParticleSettings.DEFAULT, new Random(seed));
         assertEquals(source.x() + kick.x(), fast.x(), 1e-10);
         assertEquals(source.y() + kick.y(), fast.y(), 1e-10);
         assertEquals(source.z() + kick.z(), fast.z(), 1e-10);
      }
      assertTrue(ImpactPowder.gritDrag(1) < ImpactPowder.gritDrag(0.01));
      assertTrue(ImpactPowder.gritDrag(0.01) < FragmentFlight.drag(null, 0.01, 0));
   }

   @Test void controlsCanSilenceFocusOrBoundTheKickWithoutClippingInheritance() {
      var source = FragmentMotion.inherit(true, 40, 0, 0);
      var normal = FragmentMotion.UP;
      var face = new FragmentMotion.Spray(normal);
      for (int force : new int[]{0, 1, 3}) for (int spread : new int[]{0, 1, 3}) {
         var options = new ParticleSettings(ParticleSettings.Density.DEFAULT, 1, spread, force, true, true, true, Map.of(), Map.of());
         var velocity = ImpactPowder.launchGrit(source, face, normal, 0.99, options, new Random(91));
         if (force == 0) assertEquals(source, velocity);
         if (spread == 0) {
            assertEquals(source.x(), velocity.x(), 1e-10);
            assertEquals(source.z(), velocity.z(), 1e-10);
         }
         var delta = new FragmentMotion(velocity.x() - source.x(), velocity.y(), velocity.z());
         assertTrue(delta.lengthSquared() <= 2.25 + 1e-10);
      }
   }

   @Test void largeCloudsKeepSmallLayersAndRespectEveryGrant() {
      for (var peak : Size.values()) {
         assertEquals(peak, ImpactPowder.layer(peak, 0));
         for (int i = 1; i < 24; i++) assertTrue(ImpactPowder.layer(peak, i).pixels <= peak.pixels);
      }
      assertEquals(Size.SMALL, ImpactPowder.layer(Size.HEAVY, 10));
      for (int events : new int[]{1, 5, 36}) for (int n = 1; n < 186; n++) {
         int last = n;
         for (int step = 0; step <= 50; step++) {
            var s = ImpactPowder.split(n, n / 8, Math.min(n, 2), step / 50.0, events);
            assertTrue(s.chips() >= 0 && s.chips() <= last);
            assertTrue(s.grit() >= 0 && s.dust() + s.sparks() + s.chips() + s.grit() <= n);
            if (step == 50) {
               assertEquals(0, s.chips() + s.sparks() + s.grit());
               assertTrue(s.dust() > 0);
            }
            last = s.chips();
         }
      }
   }
}
