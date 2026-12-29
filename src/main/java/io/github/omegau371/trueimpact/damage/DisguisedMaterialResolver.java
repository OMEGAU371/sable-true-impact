package io.github.omegau371.trueimpact.damage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Server-side sampling only. Never substitute the block used for drops or removal. */
public final class DisguisedMaterialResolver {
    private DisguisedMaterialResolver() {}

    static boolean supports(String namespace, String path) {
        return switch (namespace) {
            case "copycats", "framedblocks" -> true;
            case "create" -> path.startsWith("copycat_");
            default -> false;
        };
    }

    public static BlockState resolve(BlockGetter level, BlockPos pos, BlockState original) {
        if (!original.hasBlockEntity()) return original;
        try {
            var id = BuiltInRegistries.BLOCK.getKey(original.getBlock());
            if (!supports(id.getNamespace(), id.getPath())) return original;
            if (level instanceof Level world && (world.isClientSide() || !world.hasChunkAt(pos))) return original;
            if (!(original.getDestroySpeed(level, pos) >= 0)) return original;

            var entity = level.getBlockEntity(pos);
            if (entity == null || entity.isRemoved() || !entity.getBlockState().is(original.getBlock())) return original;
            if (!(CoverMaterialReader.read(entity) instanceof BlockState cover)) return original;
            if (cover.isAir() || cover.hasBlockEntity() || cover.liquid()) return original;
            var coverId = BuiltInRegistries.BLOCK.getKey(cover.getBlock());
            if (coverId.getPath().equals("copycat_base") || supports(coverId.getNamespace(), coverId.getPath())) return original;
            return cover.getDestroySpeed(level, pos) >= 0 ? cover : original;
        } catch (RuntimeException | LinkageError unavailable) {
            return original;
        }
    }
}
