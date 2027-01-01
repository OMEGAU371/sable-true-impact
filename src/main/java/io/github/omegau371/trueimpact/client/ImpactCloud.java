package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.network.ImpactBurst;
import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.List;
import net.minecraft.world.level.block.Blocks;

/** Scale the area and duration of dust using nearby breaks in this bounded packet. */
final class ImpactCloud {
   private ImpactCloud() {}

   // A wide impact divides work over the ground. A per-cell threshold alone misses
   // even a whole house landing at speed. Count only confirmed fast breaks within eight blocks.
   static boolean collapse(ImpactBurst hit, List<ImpactBurst> events) {
      if (events.size() < 3 || !fastBreak(hit)) return false;
      int neighbours = 0;
      double work = 0;
      for (var other : events) {
         if (!fastBreak(other)) continue;
         double dx = hit.x() - other.x(), dy = hit.y() - other.y(), dz = hit.z() - other.z();
         if (dx * dx + dy * dy + dz * dz > 64) continue;
         neighbours++;
         work += Math.min(1800, other.energy());
      }
      return neighbours >= 3 && work >= (hit.movingBreak() ? 600 : 2000);
   }

   /** Pressure on a patch squeezes loose earth out towards its nearest free edge.
    * Work in the actual tangent plane, without moving the particle's spawn position. */
   static FragmentMotion outward(ImpactBurst hit, List<ImpactBurst> events, FragmentMotion normal) {
      double x = 0, y = 0, z = 0;
      int points = 0;
      for (var other : events) {
         if (!other.terrainBreak() || !fastBreak(other) || other.state() != hit.state()) continue;
         double dx = hit.x() - other.x(), dy = hit.y() - other.y(), dz = hit.z() - other.z();
         if (dx * dx + dy * dy + dz * dz > 100) continue;
         double dot = normal.x()*dx + normal.y()*dy + normal.z()*dz;
         if (Math.abs(dot) > 1) continue;
         x += dx - dot*normal.x();
         y += dy - dot*normal.y();
         z += dz - dot*normal.z();
         points++;
      }
      double length = Math.sqrt(x*x + y*y + z*z);
      if (points < 3 || length < 1.0e-6) return FragmentMotion.STILL;
      return new FragmentMotion(x / length, y / length, z / length);
   }

   private static boolean fastBreak(ImpactBurst b) {
      int required = ImpactBurst.BREAK | ImpactBurst.FAST_IMPACT;
      return (b.flags() & required) == required && Float.isFinite(b.energy()) && b.energy() > 0;
   }

   static double scale(ImpactBurst hit, List<ImpactBurst> events, boolean redstone) {
      if ((hit.flags() & ImpactBurst.BREAK) == 0) return 0;
      double energy = 0;
      int neighbours = 0;
      for (var other : events) {
         if ((other.flags() & ImpactBurst.BREAK) == 0 || !Float.isFinite(other.energy()) || other.energy() <= 0) continue;
         if (other.state().is(Blocks.FIRE) || other.state().is(Blocks.SOUL_FIRE)) continue;
         if (redstone && !other.state().is(Blocks.REDSTONE_WIRE) && !other.state().is(Blocks.REDSTONE_BLOCK)) continue;
         double dx = hit.x() - other.x(), dy = hit.y() - other.y(), dz = hit.z() - other.z();
         if (!(dx * dx + dy * dy + dz * dz <= 36)) continue;
         neighbours++;
         energy += Math.min(1800, other.energy());
      }
      return redstone ? RedstonePowder.area(neighbours, energy) : scale(neighbours, energy, hit.energy());
   }

   static double scale(int neighbours, double energy, float peak) {
      // Isolated high-energy hits can kick up dust too. Do not count faraway impacts or scrapes.
      double area = Math.min((neighbours - 1) / 6.0, energy / 5800.0);
      return Math.clamp(Math.max(area, (peak - 2000) / 6000.0), 0, 1);
   }
}
