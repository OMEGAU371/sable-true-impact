package io.github.omegau371.trueimpact.damage;

public record MaterialResponsePlan(
   MaterialResponseType responseType,
   MaterialThresholdProfile.MaterialClass materialClass,
   DamageState damageState,
   double rawImpactJ,
   double effectiveDamageJ,
   double thresholdJ,
   double ratio,
   boolean shouldDropDebris,
   boolean futureBreakEligible,
   String diagnosticNote
) {
}
