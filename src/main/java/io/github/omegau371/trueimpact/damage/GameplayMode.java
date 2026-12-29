package io.github.omegau371.trueimpact.damage;

import java.util.Locale;

/** Gameplay policy layered on top of the existing material and strength settings. */
public enum GameplayMode {
   CUSTOM(1.0),
   PRACTICE(1.0),
   SURVIVAL(0.6),
   COMBAT(1.0),
   REALISTIC(1.0),
   DESTRUCTION(2.5);

   private final double damageScale;

   GameplayMode(double damageScale) {
      this.damageScale = damageScale;
   }

   public double damageScale() {
      return damageScale;
   }

   public boolean allowsWorldDamage() {
      return this != PRACTICE && this != COMBAT;
   }

   public boolean allowsStructureDamage() {
      return this != PRACTICE;
   }

   public boolean shearEnabled(boolean configured) {
      return switch (this) {
         case CUSTOM, COMBAT -> configured;
         case REALISTIC, DESTRUCTION -> true;
         case PRACTICE, SURVIVAL -> false;
      };
   }

   public double minimumNormalSpeed(double configured) {
      return this == SURVIVAL ? Math.max(3.5, configured) : configured;
   }

   public String id() {
      return name().toLowerCase(Locale.ROOT);
   }
}
