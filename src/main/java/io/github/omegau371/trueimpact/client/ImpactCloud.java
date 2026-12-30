package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.network.ImpactBurst;
import java.util.List;
import net.minecraft.world.level.block.Blocks;

/** Scale the area and duration of dust using nearby breaks in this bounded (12-source) packet. */
final class ImpactCloud {
   private ImpactCloud() {}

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
