package io.github.omegau371.trueimpact.physics;

import org.joml.Vector3d;

/**
 * Rasterises a moving voxel into the plane of the struck terrain. Local and world axes
 * need not agree. Relative coordinates keep the tests accurate on distant plots.
 */
public final class ProjectedFace {
   private static final double EPS = 1e-6;
   private final Vector3d origin, right, up, forward;
   private final int u, v;
   private final double ax, ay, bx, by, cx, cy, halfU, halfV;

   public ProjectedFace(Vector3d origin, Vector3d right, Vector3d up, Vector3d forward, int normalAxis) {
      this.origin = origin;
      this.right = right;
      this.up = up;
      this.forward = forward;
      u = (normalAxis + 1) % 3;
      v = (normalAxis + 2) % 3;
      ax = right.get(u);
      ay = right.get(v);
      bx = up.get(u);
      by = up.get(v);
      cx = forward.get(u);
      cy = forward.get(v);
      halfU = .5 * (Math.abs(ax) + Math.abs(bx) + Math.abs(cx));
      halfV = .5 * (Math.abs(ay) + Math.abs(by) + Math.abs(cy));
   }

   public boolean valid() {
      return origin.isFinite() && right.isFinite() && up.isFinite() && forward.isFinite()
         && halfU > .01 && halfU <= 2 && halfV > .01 && halfV <= 2;
   }

   @FunctionalInterface
   public interface Visitor {
      void visit(int u, int v);
   }

   /** Sweep by the local tangent velocity for at most one tick and at most one block.
    * The projected cube plus its travel segment is a convex polygon. The separating axes
    * are the grid axes and the normals to the four projected edges. Edge-only touches do
    * not enlarge the hole. */
   public void project(int x, int y, int z, RigidMotion motion, double seconds, Visitor visitor) {
      Vector3d center = new Vector3d(origin).fma(x + .5, right).fma(y + .5, up).fma(z + .5, forward);
      var speed = motion.at(center.x, center.y, center.z);
      double du = (u == 0 ? speed.x() : u == 1 ? speed.y() : speed.z()) * seconds;
      double dv = (v == 0 ? speed.x() : v == 1 ? speed.y() : speed.z()) * seconds;
      double scale = Math.max(1, Math.hypot(du, dv));
      du /= scale;
      dv /= scale;
      double midU = center.get(u) + .5 * du, midV = center.get(v) + .5 * dv;
      double reachU = halfU + .5 * Math.abs(du), reachV = halfV + .5 * Math.abs(dv);
      int hiU = (int)Math.ceil(midU + reachU - EPS), hiV = (int)Math.ceil(midV + reachV - EPS);
      for (int i = (int)Math.floor(midU - reachU + EPS); i < hiU; i++) {
         for (int j = (int)Math.floor(midV - reachV + EPS); j < hiV; j++) {
            double a = i + .5 - midU, b = j + .5 - midV;
            if (!separated(ax, ay, a, b, du, dv) && !separated(bx, by, a, b, du, dv)
                  && !separated(cx, cy, a, b, du, dv) && !separated(du, dv, a, b, du, dv)) visitor.visit(i, j);
         }
      }
   }

   private boolean separated(double x, double y, double a, double b, double du, double dv) {
      double unit = Math.abs(x) + Math.abs(y);
      if (unit < EPS) return false;
      double width = unit + Math.abs(x * ay - y * ax) + Math.abs(x * by - y * bx)
         + Math.abs(x * cy - y * cx) + Math.abs(x * dv - y * du);
      return 2 * Math.abs(x * b - y * a) >= width - EPS * unit;
   }
}
