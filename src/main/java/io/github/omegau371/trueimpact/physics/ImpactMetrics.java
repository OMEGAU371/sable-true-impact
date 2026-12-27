package io.github.omegau371.trueimpact.physics;

public record ImpactMetrics(
   long serverTick,
   long bodyPairKey,
   ContactType contactType,
   double totalImpulseJ,
   double effectiveMassKpg,
   double massAKpg,
   double massBKpg,
   double impactEnergyJ,
   double candidateStressEstimate,
   double materialThresholdJ,
   boolean exceedsThreshold,
   double normalImpulseJ,
   double contactPressureProxy,
   boolean hasStartVelA,
   boolean hasStartVelB,
   boolean hasPostVelA,
   boolean hasPostVelB,
   double relativeSpeedBeforeMagnitude,
   double relativeSpeedAfterMagnitude,
   double deltaRelativeSpeedMagnitude,
   double kineticBeforeJ,
   double kineticAfterJ,
   double kineticDeltaMagnitudeJ,
   int contactCount,
   double rawSumForce,
   double substepDtUsed,
   double kineticImpactEnergyJ,
   double velocityDerivedImpulseJ
) {
}
