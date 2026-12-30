package io.github.omegau371.trueimpact.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;

/** Look up a face only after vanilla has clipped that axis. A chip is narrower than one block. */
record FragmentContact(FragmentSurface surface, BlockPos anchor) {
   private static final double EPS = 1.0e-5;
   private static final FragmentContact[] SURFACES = new FragmentContact[FragmentSurface.values().length];

   static {
      for (var surface : FragmentSurface.values()) SURFACES[surface.ordinal()] = new FragmentContact(surface, null);
   }

   static FragmentContact at(BlockGetter world, AABB box, Axis axis, double velocity) {
      double probe = Math.copySign(EPS, velocity);
      double x = coordinate(box.minX, box.maxX, axis == Axis.X, probe);
      double y = coordinate(box.minY, box.maxY, axis == Axis.Y, probe);
      double z = coordinate(box.minZ, box.maxZ, axis == Axis.Z, probe);
      BlockPos centre = BlockPos.containing(x, y, z);
      FragmentContact hit = test(world, box, centre, axis, probe);
      if (hit != null) return hit;
      // Only an edge of the particle may be supported. Check the other cells of the
      // contact footprint, not the centre of a nearby but unrelated ice or honey block.
      int x0 = axis == Axis.X ? centre.getX() : Mth.floor(box.minX + EPS);
      int x1 = axis == Axis.X ? x0 : Mth.floor(box.maxX - EPS);
      int y0 = axis == Axis.Y ? centre.getY() : Mth.floor(box.minY + EPS);
      int y1 = axis == Axis.Y ? y0 : Mth.floor(box.maxY - EPS);
      int z0 = axis == Axis.Z ? centre.getZ() : Mth.floor(box.minZ + EPS);
      int z1 = axis == Axis.Z ? z0 : Mth.floor(box.maxZ - EPS);
      for (int i = x0; i <= x1; i++) {
         for (int j = y0; j <= y1; j++) {
            for (int k = z0; k <= z1; k++) {
               if (i == centre.getX() && j == centre.getY() && k == centre.getZ()) continue;
               hit = test(world, box, new BlockPos(i, j, k), axis, probe);
               if (hit != null) return hit;
            }
         }
      }
      // Overhanging shapes and the world border still get the ordinary collision response.
      return SURFACES[FragmentSurface.STONE.ordinal()];
   }

   private static double coordinate(double min, double max, boolean normal, double probe) {
      if (!normal) return (min + max) * 0.5;
      return (probe > 0 ? max : min) + probe;
   }

   private static FragmentContact test(BlockGetter world, AABB box, BlockPos pos, Axis axis, double probe) {
      BlockState state = world.getBlockState(pos);
      if (state.isAir()) return null;
      var shape = state.getCollisionShape(world, pos);
      if (shape != Shapes.block()) {
         // Honey has inset sides and top. Also reject empty parts of stairs, slabs and panes.
         AABB local = box.move(-pos.getX(), -pos.getY(), -pos.getZ());
         if (shape.isEmpty() || Math.abs(shape.collide(axis, local, probe)) > 1.0e-7) return null;
      }
      if (state.is(Blocks.HONEY_BLOCK)) return new FragmentContact(FragmentSurface.HONEY, pos);
      return SURFACES[material(state).ordinal()];
   }

   private static FragmentSurface material(BlockState state) {
      if (state.is(Blocks.SLIME_BLOCK)) return FragmentSurface.SLIME;
      if (state.is(Blocks.BLUE_ICE)) return FragmentSurface.BLUE_ICE;
      if (state.is(BlockTags.ICE) || state.is(Blocks.FROSTED_ICE)) return FragmentSurface.ICE;
      if (state.is(BlockTags.WOOL) || state.is(BlockTags.WOOL_CARPETS) || state.is(BlockTags.SAND)
         || state.is(BlockTags.DIRT) || state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK)
         || state.is(Blocks.HAY_BLOCK) || state.is(Blocks.MOSS_BLOCK)) return FragmentSurface.SOFT;
      if (state.is(BlockTags.PLANKS) || state.is(BlockTags.LOGS)) return FragmentSurface.WOOD;
      if (state.is(Blocks.IRON_BLOCK) || state.is(Blocks.GOLD_BLOCK) || state.is(Blocks.NETHERITE_BLOCK)
         || state.is(Blocks.COPPER_BLOCK) || state.is(BlockTags.ANVIL)) return FragmentSurface.METAL;
      return FragmentSurface.STONE;
   }
}
