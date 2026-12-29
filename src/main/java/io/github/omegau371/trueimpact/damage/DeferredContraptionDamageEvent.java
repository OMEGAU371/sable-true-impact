package io.github.omegau371.trueimpact.damage;

/** A point just inside the struck face, or the striker centre for legacy detection. */
public record DeferredContraptionDamageEvent(
   String levelKey, double worldX, double worldY, double worldZ,
   double kImpact, int sublevelRuntimeId, boolean requireContact
) {
   public DeferredContraptionDamageEvent withEnergy(double energy) {
      return new DeferredContraptionDamageEvent(levelKey, worldX, worldY, worldZ, energy, sublevelRuntimeId, requireContact);
   }
}
