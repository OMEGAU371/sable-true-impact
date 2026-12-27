package io.github.omegau371.trueimpact.damage;

public record DeferredSublevelDamageEvent(
   long serverTick,
   String levelKey,
   int sublevelRuntimeId,
   double cpX,
   double cpY,
   double cpZ,
   double kImpact,
   double impactDirX,
   double impactDirY,
   double impactDirZ,
   double visX,
   double visY,
   double visZ,
   double gridDirX,
   double gridDirY,
   double gridDirZ,
   double massKpg,
   int otherRuntimeId,
   double otherCpX,
   double otherCpY,
   double otherCpZ
) {
}
