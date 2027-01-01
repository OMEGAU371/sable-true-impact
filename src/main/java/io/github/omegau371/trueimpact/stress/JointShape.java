package io.github.omegau371.trueimpact.stress;

import java.util.ArrayList;
import java.util.List;

/**
 * Local collision boxes for one cell. Only rectangles on the shared unit face
 * carry load. VoxelShape.forAllBoxes supplies disjoint interiors, so intersections
 * of the two partitions are disjoint too, even for stairs and window frames.
 */
public final class JointShape {
   private static final double EPS = 1.0e-8;
   private static final Box CUBE = new Box(0, 0, 0, 1, 1, 1);
   public static final JointShape FULL = new JointShape(List.of(CUBE), 1);

   private final List<Box> boxes;
   private final double occupiedFraction;

   private JointShape(List<Box> boxes, double occupiedFraction) {
      this.boxes = boxes;
      this.occupiedFraction = occupiedFraction;
   }

   /** Volume factor already used by the static scan for the cell's material strength. */
   public double occupiedFraction() {
      return occupiedFraction;
   }

   @Override public boolean equals(Object other) {
      return this == other || other instanceof JointShape s && boxes.equals(s.boxes);
   }

   @Override public int hashCode() {
      return boxes.hashCode();
   }

   public static final class Builder {
      private final List<Box> boxes = new ArrayList<>();
      private double volume;

      public void add(double x0, double y0, double z0, double x1, double y1, double z1) {
         double dx = x1-x0, dy = y1-y0, dz = z1-z0;
         if (!(dx > 0 && dy > 0 && dz > 0)) return;
         double size = dx*dy*dz;
         if (!Double.isFinite(size)) return;
         volume += size;
         boxes.add(new Box(x0, y0, z0, x1, y1, z1));
      }

      public JointShape build() {
         if (boxes.size() == 1 && CUBE.equals(boxes.getFirst())) return FULL;
         return new JointShape(List.copyOf(boxes), Math.clamp(volume, 0.05, 1.0));
      }
   }

   private record Box(double x0, double y0, double z0, double x1, double y1, double z1) {
      double min(int axis) { return axis == 0 ? x0 : axis == 1 ? y0 : z0; }
      double max(int axis) { return axis == 0 ? x1 : axis == 1 ? y1 : z1; }
   }

   // In-plane coordinates relative to the centre of the cell. Inertias are
   // central second moments, including the contributions of separated patches.
   record Face(double area, double u, double v, double inertiaU, double inertiaV,
               double minU, double maxU, double minV, double maxV) {
      static final Face FULL = new Face(1, 0, 0, 1.0/12, 1.0/12, -.5, .5, -.5, .5);
   }

   /** Selection and the solver must agree even when the two bounding boxes overlap only at an edge. */
   public static boolean touches(JointShape low, JointShape high, int axis) {
      return between(low, high, axis) != null;
   }

   /** The caller supplies the two neighbours in increasing axis order. */
   static Face between(JointShape low, JointShape high, int axis) {
      if (low == FULL && high == FULL) return Face.FULL;
      int u = (axis+1)%3, v = (axis+2)%3;
      double area = 0, x = 0, y = 0, ix = 0, iy = 0;
      double minU = .5, maxU = -.5, minV = .5, maxV = -.5;
      for (var a : low.boxes) {
         if (a.max(axis) < 1-EPS || a.min(axis) >= 1) continue;
         for (var b : high.boxes) {
            if (b.min(axis) > EPS || b.max(axis) <= 0) continue;
            double u0 = Math.max(0, Math.max(a.min(u), b.min(u))) - .5;
            double u1 = Math.min(1, Math.min(a.max(u), b.max(u))) - .5;
            double v0 = Math.max(0, Math.max(a.min(v), b.min(v))) - .5;
            double v1 = Math.min(1, Math.min(a.max(v), b.max(v))) - .5;
            double w = u1-u0, h = v1-v0;
            if (w <= EPS || h <= EPS) continue;
            double piece = w*h, total = area+piece;
            double dx = (u0+u1)*.5-x, dy = (v0+v1)*.5-y;
            // Merge centroid and inertia without subtracting large raw moments.
            ix += piece*(w*w/12 + dx*dx*area/total);
            iy += piece*(h*h/12 + dy*dy*area/total);
            x += dx*piece/total;
            y += dy*piece/total;
            area = total;
            minU = Math.min(minU, u0);
            maxU = Math.max(maxU, u1);
            minV = Math.min(minV, v0);
            maxV = Math.max(maxV, v1);
         }
      }
      if (!(area > 0)) return null;
      return new Face(area, x, y, ix, iy, minU, maxU, minV, maxV);
   }
}
