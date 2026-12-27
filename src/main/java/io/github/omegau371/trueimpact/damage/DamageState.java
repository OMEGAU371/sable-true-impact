package io.github.omegau371.trueimpact.damage;

public enum DamageState {
   INTACT,
   BRUISED,
   CRACKED,
   CRITICAL;

   public static DamageState of(double ratio) {
      if (!Double.isFinite(ratio) || ratio < 0.25) {
         return INTACT;
      } else if (ratio < 0.6) {
         return BRUISED;
      } else {
         return ratio < 1.0 ? CRACKED : CRITICAL;
      }
   }
}
