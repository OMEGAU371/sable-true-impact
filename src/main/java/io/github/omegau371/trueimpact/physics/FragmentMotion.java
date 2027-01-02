package io.github.omegau371.trueimpact.physics;

import java.util.random.RandomGenerator;

/** World-space fragment motion. The sampler converts metres/second to blocks/tick once. */
public record FragmentMotion(double x, double y, double z) {
   public static final FragmentMotion STILL = new FragmentMotion(0, 0, 0);
   public static final FragmentMotion UP = new FragmentMotion(0, 1, 0);
   private static final double MAX_SPEED = 40.0; // m/s, bound the swept particle AABB
   private static final double REST_SPEED = 0.015; // blocks/tick

   public FragmentMotion scaled(double factor) {
      return new FragmentMotion(x * factor, y * factor, z * factor);
   }

   public double lengthSquared() {
      return x * x + y * y + z * z;
   }

   public FragmentMotion unitOrUp() {
      double square = lengthSquared();
      return square > 1.0e-12 && Double.isFinite(square) ? scaled(1.0 / Math.sqrt(square)) : UP;
   }

   /** Only a moving source contributes bulk motion. Terrain receives the local spray alone. */
   public static FragmentMotion inherit(boolean moving, double vx, double vy, double vz) {
      if (!moving) return STILL;
      var v = new FragmentMotion(vx, vy, vz);
      double square = v.lengthSquared();
      if (!Double.isFinite(square)) return STILL;
      double scale = square > MAX_SPEED * MAX_SPEED ? MAX_SPEED / Math.sqrt(square) : 1;
      return v.scaled(scale / 20.0);
   }

   /** Sample a disk tangent to the contact. A symmetric disk adds no mean lateral impulse. */
   public FragmentMotion spray(FragmentMotion normal, double strength, RandomGenerator random) {
      return new Spray(normal).sample(this, strength, random);
   }

   /** Offsets and velocities from the same contact share one tangent basis. */
   public static final class Spray {
      private final FragmentMotion normal, u, v;

      public Spray(FragmentMotion normal) {
         this.normal = normal;
         // Pick a well-conditioned tangent even at poles.
         u = (Math.abs(normal.x) < 0.8
            ? new FragmentMotion(0, normal.z, -normal.y)
            : new FragmentMotion(-normal.z, 0, normal.x)).unitOrUp();
         v = new FragmentMotion(normal.y * u.z - normal.z * u.y,
            normal.z * u.x - normal.x * u.z, normal.x * u.y - normal.y * u.x);
      }

      /** A fraction of the splinters ricochet off the loaded face. Convert part of
       * the incoming normal speed into sideways spray, preserving tangential motion.
       * This is visual only. The ordinary launch controls still scale the impulse. */
      public FragmentMotion scatter(FragmentMotion source, double strength, RandomGenerator random) {
         double closing = -(source.x * normal.x + source.y * normal.y + source.z * normal.z);
         if (closing < 0.35) return sample(source, strength, random);
         double speed = Math.min(1, closing);
         var tangent = new FragmentMotion(source.x + normal.x * closing, source.y + normal.y * closing,
            source.z + normal.z * closing);
         return sample(tangent, Math.max(strength, speed * 0.48), speed * 0.26, random);
      }

      public FragmentMotion sample(FragmentMotion source, double strength, RandomGenerator random) {
         return sample(source, strength, strength, random);
      }

      /** Fast fractures. Some fragments leave through the back of a struck wall,
       * others rebound from the impact face. Limit through-spray into a floor.
       * Local speeds are in blocks/tick, before the user's force and spread scales. */
      public FragmentMotion impact(FragmentMotion source, double strength, double power, RandomGenerator random) {
         double speed = Math.min(0.62, strength + 0.08 + 0.22 * Math.clamp(power, 0, 1));
         boolean through = random.nextDouble() < 0.55 * (1 - Math.abs(normal.y));
         return sample(source, speed, through ? -speed : speed * 0.86, random);
      }

      public FragmentMotion sample(FragmentMotion source, double spread, double lift, RandomGenerator random) {
         double angle = random.nextDouble() * 2 * Math.PI;
         double radius = spread * Math.sqrt(random.nextDouble());
         double a = Math.cos(angle) * radius;
         double b = Math.sin(angle) * radius;
         double out = lift * (0.35 + random.nextDouble() * 0.65);
         return new FragmentMotion(source.x + normal.x * out + u.x * a + v.x * b,
            source.y + normal.y * out + u.y * a + v.y * b, source.z + normal.z * out + u.z * a + v.z * b);
      }
   }

   /** Return the next velocity component after the world clipped a requested displacement. */
   public static double rebound(double requested, double actual, double restitution) {
      if (requested == actual) return requested * 0.98;
      double result = -requested * restitution;
      return Math.abs(result) < REST_SPEED ? 0 : result;
   }
}
