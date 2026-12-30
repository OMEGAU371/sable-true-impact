package io.github.omegau371.trueimpact;

import io.github.omegau371.trueimpact.damage.BlockHardnessProfile;
import io.github.omegau371.trueimpact.damage.DisguisedMaterialResolver;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Server-side material sampling shared by structure, terrain and optional Create impacts. */
final class ImpactMaterials {
   // Keep the order of ConfinementFactor.FACE_NORMALS. Direction.values() has a different order.
   private static final Direction[] FACES = {
      Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
   };

   private ImpactMaterials() {}

   static double breakEnergy(ServerLevel level, BlockPos pos, BlockState state) {
      String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
      return BlockHardnessProfile.breakThresholdJ(state.getDestroySpeed(level, pos),
         state.getBlock().getExplosionResistance(), id);
   }

   static double[] neighborCracks(ServerLevel level, BlockPos center, int radius) {
      double[] cracks = new double[FACES.length];
      BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
      for (int i = 0; i < FACES.length; i++) {
         cursor.set(center);
         for (int d = 0; d < radius; d++) {
            cursor.move(FACES[i]);
            if (!level.hasChunkAt(cursor)) break;
            var state = level.getBlockState(cursor);
            if (state.isAir()) break;
            state = DisguisedMaterialResolver.resolve(level, cursor, state);
            float hardness = state.getDestroySpeed(level, cursor);
            float blast = state.getBlock().getExplosionResistance();
            String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            cracks[i] += BlockHardnessProfile.crackThresholdJ(hardness, blast, id);
         }
      }
      return cracks;
   }
}
