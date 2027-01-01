package io.github.omegau371.trueimpact.client;

import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/** Five ticks between the last billboard frame and a stable, double-sided world pose. */
final class FragmentLanding {
   static final int TICKS = 5;
   private final Quaternionf start;
   private final Quaternionf tipped;
   private final float carry;
   final SurfacePose rest;
   private final Vector3f support;
   private final boolean link;
   // Reuse these only during the transition. No frame scratch is retained at rest.
   final Quaternionf frame = new Quaternionf();
   private final Vector3f axis = new Vector3f();

   static boolean applies(DebrisKind kind) {
      // The null kind is a solid cutout from the block sprite.
      return kind != DebrisKind.SPARK && kind != DebrisKind.SOUL && WallFilm.of(kind) == null;
   }

   FragmentLanding(Quaternionfc camera, float roll, float spin, int nx, int ny, int nz,
                   int third, float incline, boolean link) {
      this.link = link;
      support = new Vector3f(nx, ny, nz);
      start = new Quaternionf(camera).rotateZ(roll);
      Vector3f normal = start.transformPositiveZ(axis);
      // Choose the nearer side. Rotating the normal onto the face transports the heading
      // without drawing another random azimuth or turning an upside-down chip right side up.
      if (normal.dot(support) < 0) support.negate();
      carry = Math.clamp(spin * TICKS / 3, -0.40F, 0.40F);
      var end = new Quaternionf().rotationTo(normal, support).mul(start).rotateZ(carry);
      if (third != 0) {
         // Tip about the nearest edge. Never cap the lean by the observer's viewing angle.
         float tilt = SurfacePose.incline(incline);
         start.transformInverse(support, axis);
         if (Math.abs(axis.y) >= Math.abs(axis.x)) end.rotateX(Math.copySign(tilt, axis.y));
         else end.rotateY(-Math.copySign(tilt, axis.x));
      }
      support.set(nx, ny, nz);
      rest = SurfacePose.of(end, third == 0 ? 0 : height(end));
      tipped = new Quaternionf(end).rotateZ(-carry);
   }

   /** Swing eases in and out while signed spin decays to zero. */
   void advance(float ticks) {
      float t = Math.clamp(ticks / TICKS, 0, 1);
      frame.set(start).slerp(tipped, t * t * (3 - 2 * t));
      frame.rotateZ(carry * (1 - (1 - t) * (1 - t) * (1 - t)));
   }

   float height(Quaternionf q) {
      q.transformInverse(support, axis);
      return extent(axis.x, axis.y, link);
   }

   // World Y projected on the two billboard axes. Use the same lower edge while bouncing,
   // sliding and settling, without moving the collision box or querying the world at draw time.
   static float floorHeight(Quaternionfc q, boolean link) {
      float x = 2 * (q.x() * q.y() + q.w() * q.z());
      float y = 1 - 2 * (q.x() * q.x() + q.z() * q.z());
      return extent(x, y, link);
   }

   private static float extent(float x, float y, boolean link) {
      if (!link) return Math.abs(x) + Math.abs(y);
      // The open link occupies columns 1..3 and rows 1..4 in a 6x6 mask.
      return Math.abs(x) * (x > 0 ? 2F / 3 : 1F / 3) + Math.abs(y) * (2F / 3);
   }

   boolean fromBehind(float x, float y, float z) {
      return frame.transformPositiveZ(axis).dot(x, y, z) > 0;
   }
}
