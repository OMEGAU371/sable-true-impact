package io.github.omegau371.trueimpact.physics;

/** Geometry and relative load of a horizontal unit cell against an axis-aligned terrain cell. */
public final class FacePressure {
   private FacePressure() {}

   // Each half-plane adds at most one vertex to a convex polygon. A clipped square has at
   // most eight vertices. Reuse two interleaved x,z buffers across contacts on one thread.
   private static final ThreadLocal<Clip> CLIP = ThreadLocal.withInitial(Clip::new);

   /**
    * Projected overlap in square blocks. The offsets are moving centre minus terrain centre.
    * The moving cell's local +X maps to (cos, sin) in world XZ. Supply small relative offsets
    * in double precision so the world border and distant plot coordinates never enter clipping.
    */
   public static double area(double dx, double dz, double cos, double sin) {
      double lengthSq = cos * cos + sin * sin;
      if (!(lengthSq > 1e-16) || !Double.isFinite(lengthSq)
            || !Double.isFinite(dx) || !Double.isFinite(dz)) return 0;
      double scale = 1 / Math.sqrt(lengthSq);
      cos *= scale;
      sin *= scale;
      double x = Math.abs(dx), z = Math.abs(dz);
      if (Math.min(Math.abs(cos), Math.abs(sin)) < 1e-14) {
         return x < 1 && z < 1 ? (1 - x) * (1 - z) : 0;
      }
      double extent = 0.5 * (1 + Math.abs(cos) + Math.abs(sin));
      if (x >= extent || z >= extent) return 0;

      Clip clip = CLIP.get();
      double[] a = clip.a, b = clip.b;
      double u = 0.5 * (cos - sin), v = 0.5 * (cos + sin);
      a[0] = dx - u; a[1] = dz - v;
      a[2] = dx + v; a[3] = dz - u;
      a[4] = dx + u; a[5] = dz + v;
      a[6] = dx - v; a[7] = dz + u;
      int n = clip(a, 4, b, 0, -1);
      n = clip(b, n, a, 0, 1);
      n = clip(a, n, b, 1, -1);
      n = clip(b, n, a, 1, 1);

      // A triangle fan about a surviving vertex retains precision for thin slivers.
      double twice = 0;
      for (int i = 2; i + 2 < 2 * n; i += 2) {
         twice += (a[i] - a[0]) * (a[i+3] - a[1]) - (a[i+1] - a[1]) * (a[i+2] - a[0]);
      }
      return Math.min(1, 0.5 * Math.abs(twice));
   }

   private static final class Clip {
      final double[] a = new double[16], b = new double[16];
   }

   /** Keep sign * coordinate <= 0.5, adding an intersection only for strict crossings. */
   private static int clip(double[] from, int size, double[] to, int axis, int sign) {
      if (size < 3) return 0;
      int end = 2 * size, write = 0;
      for (int i = 0, j = end - 2; i < end; j = i, i += 2) {
         double prev = sign * from[j + axis] - 0.5;
         double curr = sign * from[i + axis] - 0.5;
         if ((prev < 0 && curr > 0) || (prev > 0 && curr < 0)) {
            double t = prev / (prev - curr);
            to[write++] = from[j] + t * (from[i] - from[j]);
            to[write++] = from[j+1] + t * (from[i+1] - from[j+1]);
         }
         if (curr <= 0) {
            to[write++] = from[i];
            to[write++] = from[i+1];
         }
      }
      return write / 2;
   }

   /**
    * Gameplay load profile for broad flat impacts. Use offsets from the projected centre of
    * mass and the squared radius of the contact patch. The two-block-squared floor keeps
    * neighbouring supports involved for small patches. Normalize area times this weight once
    * across the actual supports before spending the impact budget.
    */
   public static double weight(double dx, double dz, double radiusSquared) {
      if (!(radiusSquared >= 0) || !Double.isFinite(radiusSquared)
            || !Double.isFinite(dx) || !Double.isFinite(dz)) return 0;
      return 1 / (1 + 2 * (dx * dx + dz * dz) / Math.max(2, radiusSquared));
   }
}
