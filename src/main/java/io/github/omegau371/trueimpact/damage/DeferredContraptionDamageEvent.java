package io.github.omegau371.trueimpact.damage;

public record DeferredContraptionDamageEvent(
   String levelKey,
   double cpLocalX,
   double cpLocalY,
   double cpLocalZ,
   double bodyWorldX,
   double bodyWorldY,
   double bodyWorldZ,
   double kImpact,
   int sublevelRuntimeId
) {
}
