package io.github.omegau371.trueimpact.client;

import java.util.IdentityHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.Shapes;

import static io.github.omegau371.trueimpact.client.FragmentVolume.*;

/** Reads the old state's outline once per static shape. Never queries the replacement block. */
final class BlockVolume {
   private BlockVolume() {}

   private static final IdentityHashMap<BlockState, FragmentVolume> cache = new IdentityHashMap<>();

   static FragmentVolume of(BlockState state) {
      boolean fixed = !state.getBlock().hasDynamicShape() && !state.hasOffsetFunction();
      if (fixed) {
         var known = cache.get(state);
         if (known != null) return known;
      }
      var result = measure(state);
      if (fixed) {
         if (cache.size() >= 1024) cache.clear();
         cache.put(state, result);
      }
      return result;
   }

   private static FragmentVolume measure(BlockState state) {
      // The vanilla models occupy much less space than the selection boxes around the sticks and rails.
      if (state.getBlock() instanceof CandleBlock) return candles(state.getValue(BlockStateProperties.CANDLES));
      if (state.is(Blocks.TORCH) || state.is(Blocks.SOUL_TORCH) || state.is(Blocks.WALL_TORCH)
         || state.is(Blocks.SOUL_WALL_TORCH) || state.is(Blocks.REDSTONE_TORCH) || state.is(Blocks.REDSTONE_WALL_TORCH)) {
         return voxels(40);
      }
      if (state.is(Blocks.LANTERN) || state.is(Blocks.SOUL_LANTERN)) return voxels(284);
      if (state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)) return voxels(1056);
      if (state.getBlock() instanceof FenceBlock) {
         int rails = (state.getValue(BlockStateProperties.NORTH) ? 1 : 0) + (state.getValue(BlockStateProperties.SOUTH) ? 1 : 0)
            + (state.getValue(BlockStateProperties.WEST) ? 1 : 0) + (state.getValue(BlockStateProperties.EAST) ? 1 : 0);
         return voxels(256 + 72 * rails);
      }
      try {
         // Never sample the new block, or a block entity at an unrelated world position on a Sable plot.
         var shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
         if (shape.isEmpty()) shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
         if (shape == Shapes.block()) return FULL;
         if (shape.isEmpty()) return voxels(64);
         double[] volume = {0};
         shape.forAllBoxes((x0, y0, z0, x1, y1, z1) ->
            volume[0] += extent(x0, x1) * extent(y0, y1) * extent(z0, z1));
         return ofFraction(volume[0]);
      } catch (RuntimeException | LinkageError needsWorld) {
         // A third-party shape may need an actual block entity. Keep its existing effect.
         return FULL;
      }
   }

   private static double extent(double min, double max) {
      return Math.max(0, Math.min(1, max) - Math.max(0, min));
   }
}
