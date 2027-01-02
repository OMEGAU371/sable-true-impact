package io.github.omegau371.trueimpact.client;

/** Response of the struck face. All speeds are in blocks per tick. */
enum FragmentSurface {
   STONE(1, 0, 0.80),
   WOOD(0.83, 0.05, 0.83),
   METAL(1.08, 0, 0.65),
   SOFT(0.36, 0.25, 0.95),
   ICE(0.85, 0.024, 0.055),
   BLUE_ICE(0.85, 0.008, 0.027),
   SLIME(1, 0.27, 0.40),
   HONEY(0, 1, 0);

   private final double restitutionScale;
   private final double surfaceLoss;
   private final double frictionScale;

   FragmentSurface(double restitutionScale, double surfaceLoss, double frictionScale) {
      this.restitutionScale = restitutionScale;
      this.surfaceLoss = surfaceLoss;
      this.frictionScale = frictionScale;
   }

   boolean adheres() {
      return this == HONEY;
   }

   double retention(double sourceFriction) {
      return Math.clamp(1 - surfaceLoss - frictionScale * sourceFriction, 0, 1);
   }

   double rebound(double incoming, double sourceBounce, double gravity) {
      // Slime returns part of the incident energy even to soft chips. A resting chip
      // accelerated for one tick must never have enough speed to start a new bounce.
      double fraction = this == SLIME ? 0.78 + 0.16 * sourceBounce : restitutionScale * sourceBounce;
      double speed = incoming * Math.clamp(fraction, 0, 0.92);
      return speed < Math.max(0.015, gravity * 1.25) ? 0 : speed;
   }

   boolean glides(double vx, double vz) {
      return (this == ICE || this == BLUE_ICE) && vx * vx + vz * vz >= 0.01 * 0.01;
   }

   /** Short dry skid after friction. Ice uses its own glide threshold and honey sticks immediately. */
   boolean skids(double vx, double vz) {
      return !adheres() && this != ICE && this != BLUE_ICE && vx * vx + vz * vz >= 0.025 * 0.025;
   }
}
