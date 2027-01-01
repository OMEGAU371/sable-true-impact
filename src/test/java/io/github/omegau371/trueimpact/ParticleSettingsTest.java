package io.github.omegau371.trueimpact;

import static org.junit.jupiter.api.Assertions.*;
import io.github.omegau371.trueimpact.ParticleSettings.Density;
import io.github.omegau371.trueimpact.ParticleSettings.Style;
import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ParticleSettingsTest {
   private static ParticleSettings settings(double spread, double force) {
      return new ParticleSettings(Density.DEFAULT, .5, spread, force, true, true, true, Map.of(), Map.of());
   }

   @Test void blockRulesWinAndTyposDoNotEraseValidEntries() {
      var blocks = ParticleSettings.rules(List.of(" Minecraft:Stone = glass ", "minecraft:stone=wood",
         "minecraft:stone=unknown", "stone=gem", "minecraft:stone_slab=auto", "bad:name:id=stone",
         "example:a/paint=generic", "   ", "=off"), true);
      var mods = ParticleSettings.rules(List.of("minecraft = off","example:id=stone","example=adaptive"), false);
      var s = new ParticleSettings(Density.DEFAULT, 1, 1, 1, true, true, true, blocks, mods);
      assertEquals(3, blocks.size());
      assertEquals(2, mods.size());
      assertEquals(Style.WOOD, s.style("minecraft", "stone"));
      assertEquals(Style.AUTO, s.style("minecraft", "stone_slab"));
      assertEquals(Style.OFF, s.style("minecraft", "dirt"));
      assertEquals(Style.ADAPTIVE, s.style("example", "stone"));
      assertEquals(Style.GENERIC, s.style("example", "a/paint"));
      assertEquals(Style.AUTO, s.style("other","stone"));
   }

   @Test void localImpulseHasSeparateSpreadAndForce() {
      var source = new FragmentMotion(.25, .5, -.25);
      var v = new FragmentMotion(.5, .75, .75);
      var n = new FragmentMotion(0, 0, 1);
      assertSame(v, ParticleSettings.DEFAULT.launch(source, v, n));
      assertSame(source, settings(2,0).launch(source, v, n));
      assertEquals(new FragmentMotion(.25,.5,1.75), settings(0,2).launch(source,v,n));
      assertEquals(new FragmentMotion(.75,1,.75), settings(2,1).launch(source,v,n));
   }

   @Test void solidRestDefaultsToFiveSecondsAndRespectsTheLifetimeMultiplier() {
      assertEquals(100, ParticleSettings.DEFAULT.groundRestTicks());
      assertEquals(50, settings(1,1).groundRestTicks());
      var immediate = new ParticleSettings(Density.DEFAULT, 1, 1, 1, true, true, true,
         Map.of(), Map.of(), 16384, 768, 0);
      assertEquals(0, immediate.groundRestTicks());
   }

   @Test void defaultAndDurationEndpoints() {
      assertEquals(16_384, ParticleSettings.DEFAULT.limit());
      assertEquals(768, ParticleSettings.DEFAULT.burstLimit());
      assertTrue(ParticleSettings.DEFAULT.mining());
      assertTrue(ParticleSettings.DEFAULT.physics());
      assertTrue(ParticleSettings.DEFAULT.adaptive());
      assertEquals(300, settings(1,1).ticks(600));
      assertEquals(1, settings(1,1).ticks(1));
      assertEquals(600, ParticleSettings.DEFAULT.ticks(600));
   }
}
