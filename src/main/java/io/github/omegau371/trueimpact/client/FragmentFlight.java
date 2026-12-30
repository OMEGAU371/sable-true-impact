package io.github.omegau371.trueimpact.client;

/** Tick times for non-dust fragments. The airborne timeout and burial are separate terminal paths. */
final class FragmentFlight {
   static final int TIMEOUT = 30 * 20;
   static final int SHRINK = 24;
   private static final int LIFT_SHRINK = 80;
   static final int REST = 12;
   static final int SINK = 18;
   static final int MAX_AGE = TIMEOUT + SHRINK;

   private FragmentFlight() {}

   /** The first half of a local launch is immediate. Pay out the other half over four ticks. */
   static double release(int age) {
      return age >= 1 && age <= 4 ? (5 - age) * 0.1 : 0;
   }

   /** Flat pieces lose speed faster broadside. Bound the extra drag even on very fast moving structures. */
   static double drag(DebrisKind kind, double speedSquared, float roll) {
      if (kind == null) return 0.98;
      return switch (kind) {
         case WOOD_BLADE, BLADE_EDGE, BRASS_TIP, FRAME_JOINT, COPPER_CURL, COPPER_CHIP, CORRUGATION, CARD_FLAP -> {
            double exposure = 0.08 + 0.26 * Math.abs(Math.sin(roll));
            yield kind.drag * (1 - Math.min(0.24, Math.sqrt(speedSquared) * exposure));
         }
         default -> kind.drag;
      };
   }

   static int airborneLife(DebrisKind kind) {
      return kind != null && kind.weight == 0 ? TIMEOUT + LIFT_SHRINK : MAX_AGE;
   }

   static float scale(float age, int lifetime) {
      return scale(age, lifetime, TIMEOUT);
   }

   static float scale(float age, int lifetime, int timeout) {
      return 1 - smooth((age - timeout) / (lifetime - timeout));
   }

   // Dissipate energy at each compression. Never kick a resting bead back into flight.
   static double gelBounce(int previous) {
      return switch (previous) {
         case 0 -> 0.86;
         case 1 -> 0.73;
         case 2 -> 0.59;
         default -> 0;
      };
   }

   static float melt(float ticks) {
      return smooth((ticks - 2) / 14);
   }

   /** Displacement from the landing point. Cover even the diagonal of a rotated sprite. */
   static double depth(int elapsed, float radius) {
      return 1.5 * radius * smooth(elapsed / (float)SINK);
   }

   private static float smooth(float progress) {
      float x = Math.clamp(progress, 0, 1);
      return x * x * (3 - 2 * x);
   }
}
