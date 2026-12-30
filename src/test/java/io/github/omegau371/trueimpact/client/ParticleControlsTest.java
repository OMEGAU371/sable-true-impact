package io.github.omegau371.trueimpact.client;

import static org.junit.jupiter.api.Assertions.*;
import io.github.omegau371.trueimpact.ParticleSettings.Density;
import io.github.omegau371.trueimpact.ParticleSettings.Style;
import org.junit.jupiter.api.Test;

class ParticleControlsTest {
   @Test void presetsRemainInsideSharedBudgetsAndSmallSourcesStaySmall() {
      int prev = -1;
      for (var preset : Density.values()) {
         var budget = new ImpactParticleBudget();
         int count = budget.takeImpact(1,1,48,120,4,1,true,false,true,1,48,FragmentVolume.FULL,preset);
         assertTrue(count > prev);
         if (preset == Density.OFF) assertEquals(0, count);
         if (preset == Density.DEFAULT) assertEquals(24, count);
         prev = count;
         int candle = budget.takeImpact(1,1,48,120,4,1,true,false,true,1,2,FragmentVolume.voxels(24),preset);
         assertTrue(candle <= 2);
         for (int n=0; n<24; n++) budget.takeImpact(1,1,48,120,4,1,true,false,true,1,48,FragmentVolume.FULL,preset);
         assertTrue(budget.peak() <= 72);
         assertEquals(0, budget.takeImpact(2,2,0,120,4,1,true,false,true,1,48,FragmentVolume.FULL,preset));
      }
   }

   @Test void miningUsesProgressAndSuppressesDuplicates() {
      var flow = new MiningProgress();
      assertEquals(0, flow.sample(1,0,true,0));
      assertEquals(0, flow.sample(1,0,true,Float.NaN));
      int slow = flow.sample(1,1,true,.04f);
      assertTrue(slow > 0);
      assertEquals(0, flow.sample(1,1,false,.04f));
      for (int i=2; i<6; i++) assertEquals(0, flow.sample(1,i,false,.04f));
      assertEquals(slow,flow.sample(1,6,false,.04f));
      assertTrue(flow.sample(1,7,false,.5f) > slow);
      assertEquals(slow,flow.sample(2,8,false,.04f));
      assertEquals(slow,flow.sample(2,15,false,.04f));
      assertEquals(400,flow.sample(2,16,true,1));
   }

   @Test void optionalVisualRulesDoNotReadRecipesWhenDisabled() {
      assertTrue(ParticleStyle.external("example"));
      assertFalse(ParticleStyle.external("create"));
      var unknown = DebrisKind.Family.DEFAULT;
      assertEquals(unknown, ParticleStyle.select(Style.AUTO, unknown, false, null));
      assertEquals(unknown, ParticleStyle.select(Style.GENERIC, DebrisKind.Family.METAL,true,null));
      assertEquals(DebrisKind.Family.ROCK, ParticleStyle.select(Style.STONE, unknown,true,null));
      assertEquals(DebrisKind.Family.GLASS, ParticleStyle.select(Style.AUTO, DebrisKind.Family.GLASS,true,null));
   }

   @Test void timeoutCanShrinkOrExtendWithoutReversingTheFade() {
      for (int limit : new int[]{60, 600, 2400}) {
         assertEquals(1, FragmentFlight.scale(limit-2, limit+8,limit));
         assertEquals(.5, FragmentFlight.scale(limit+4, limit+8,limit), 1e-5);
         assertEquals(0, FragmentFlight.scale(limit+9, limit+8,limit));
      }
   }
}
