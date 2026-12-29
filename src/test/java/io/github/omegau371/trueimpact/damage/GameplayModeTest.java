package io.github.omegau371.trueimpact.damage;

import org.junit.jupiter.api.Test;
import static io.github.omegau371.trueimpact.damage.GameplayMode.*;
import static org.junit.jupiter.api.Assertions.*;

class GameplayModeTest {
   @Test void practiceAndCombatHaveDifferentTargets() {
      assertFalse(PRACTICE.allowsStructureDamage());
      assertTrue(COMBAT.allowsStructureDamage());
      for (GameplayMode mode : values()) {
         assertEquals(mode != PRACTICE && mode != COMBAT, mode.allowsWorldDamage());
      }
   }

   @Test void survivalKeepsHigherManualThresholds() {
      assertEquals(3.5, SURVIVAL.minimumNormalSpeed(2.0));
      assertEquals(6.0, SURVIVAL.minimumNormalSpeed(6.0));
      assertEquals(2.0, CUSTOM.minimumNormalSpeed(2.0));
      assertEquals(0.6, SURVIVAL.damageScale());
      assertEquals(2.5, DESTRUCTION.damageScale());
      assertEquals(1.0, CUSTOM.damageScale());
   }

   @Test void modeDoesNotOverwriteUserShearChoice() {
      for (boolean configured : new boolean[]{true, false}) {
         assertEquals(configured, CUSTOM.shearEnabled(configured));
         assertEquals(configured, COMBAT.shearEnabled(configured));
         assertFalse(PRACTICE.shearEnabled(configured));
         assertFalse(SURVIVAL.shearEnabled(configured));
         assertTrue(REALISTIC.shearEnabled(configured));
         assertTrue(DESTRUCTION.shearEnabled(configured));
      }
   }
}
