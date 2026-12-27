package io.github.omegau371.trueimpact.damage;

public record MaterialProperties(
   double toughness,
   double ductility,
   double brittleness,
   double elasticity,
   double friction,
   double densityKgM3,
   double yieldThresholdJ,
   double compactionThresholdJ
) {
}
