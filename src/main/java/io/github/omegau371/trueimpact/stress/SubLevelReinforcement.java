package io.github.omegau371.trueimpact.stress;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.github.omegau371.trueimpact.glue.GlueContact;
import io.github.omegau371.trueimpact.sable.DamageBodies;
import io.github.omegau371.trueimpact.storage.GlueStore;
import net.minecraft.core.BlockPos;

/** Short-lived view of the server-thread seam store. No scan or allocation on a bare body. */
public final class SubLevelReinforcement implements JointReinforcement {
   private final ServerSubLevel body;
   private final BlockPos center;
   private final boolean hasCreative;

   private SubLevelReinforcement(ServerSubLevel body) {
      this.body = body;
      center = body.getPlot().getCenterBlock();
      hasCreative = GlueStore.anyCreative(body);
   }

   public static JointReinforcement of(ServerSubLevel body) {
      return GlueStore.any(body) ? new SubLevelReinforcement(body) : null;
   }

   @Override public int kind(int x, int y, int z, int axis) {
      return GlueStore.getLocal(body, x, y, z, axis);
   }

   @Override public boolean protectedAt(int x, int y, int z) {
      return hasCreative && JointReinforcement.super.protectedAt(x,y,z)
         && GlueStore.protectedAt(body.getLevel(), center.offset(x,y,z));
   }

   @Override public double area(int x, int y, int z, int axis) {
      BlockPos a = center.offset(x,y,z);
      BlockPos b = axis == 0 ? a.east() : axis == 1 ? a.above() : a.south();
      var level = body.getLevel();
      var first = DamageBodies.state(body, a);
      var second = DamageBodies.state(body, b);
      if (first == null || second == null) return 0;
      var low = GlueContact.shape(first.getCollisionShape(level, a));
      var high = GlueContact.shape(second.getCollisionShape(level, b));
      var joint = JointShape.between(low, high, axis);
      return joint == null ? 0 : joint.area();
   }
}
