package io.github.omegau371.trueimpact.physics;

public record ImpactRecord(
   long serverTick,
   long bodyPairKey,
   int idA,
   int idB,
   double massAKpg,
   double massBKpg,
   double effectiveMassKpg,
   int contactCount,
   double totalImpulseJ,
   double impulseAlongNormalJ,
   double substepDt,
   ContactType contactType
) {
}
