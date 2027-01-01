package io.github.omegau371.trueimpact.network;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** World coordinates in blocks, pre-impact point velocity in blocks/second, outward unit normal. */
public record ImpactBurst(BlockState state, double x, double y, double z, float vx, float vy, float vz,
                          float nx, float ny, float nz, float energy, int flags, MachineEffect machine, FragmentPose pose) {
    public ImpactBurst(BlockState state, double x, double y, double z, float vx, float vy, float vz,
                       float nx, float ny, float nz, float energy, int flags, MachineEffect machine) {
        this(state, x, y, z, vx, vy, vz, nx, ny, nz, energy, flags, machine, FragmentPose.IDENTITY);
    }

    public ImpactBurst withPose(FragmentPose geometry) {
        return new ImpactBurst(state, x, y, z, vx, vy, vz, nx, ny, nz, energy, flags, machine, geometry);
    }

    public ImpactBurst(BlockState state, double x, double y, double z, float vx, float vy, float vz,
                       float nx, float ny, float nz, float energy, int flags) {
        this(state, x, y, z, vx, vy, vz, nx, ny, nz, energy, flags, MachineEffect.NONE);
    }

    ImpactBurst withMachine(MachineEffect effect) {
        return new ImpactBurst(state, x, y, z, vx, vy, vz, nx, ny, nz, energy, flags, effect, pose);
    }

    public static final int BREAK = 1, MOVING = 2, SHEAR = 4, SCRAPE = 8, ROPE = 16, FAST_IMPACT = 32, DUST_ONLY = 64;

    /** Shared by the server's optional contact feedback and the client dust selector. */
    public static boolean drySolid(BlockState state) {
        if (!state.getFluidState().isEmpty() || state.is(BlockTags.LEAVES) || state.is(BlockTags.ICE)
                || state.is(Blocks.WET_SPONGE) || state.is(Blocks.MUD) || state.is(Blocks.MUDDY_MANGROVE_ROOTS)
                || state.is(Blocks.SLIME_BLOCK) || state.is(Blocks.HONEY_BLOCK) || state.is(Blocks.WATER_CAULDRON)
                || state.is(Blocks.LAVA_CAULDRON) || state.is(Blocks.POWDER_SNOW_CAULDRON)
                || state.is(Blocks.MELON) || state.is(Blocks.BUBBLE_COLUMN) || state.is(Blocks.FROSTED_ICE)) return false;
        if (state.hasProperty(BlockStateProperties.MOISTURE) && state.getValue(BlockStateProperties.MOISTURE) > 0) return false;
        return state.blocksMotion();
    }

    public boolean terrainBreak() {
        return (flags & (BREAK | MOVING)) == BREAK;
    }

    public boolean movingBreak() {
        return (flags & (BREAK | MOVING)) == (BREAK | MOVING);
    }

    public boolean valid() {
        return state != null && !state.isAir() && Math.abs(x) <= 30_000_000 && Math.abs(z) <= 30_000_000
            && Math.abs(y) <= 30_000_000 && Float.isFinite(vx) && Float.isFinite(vy) && Float.isFinite(vz)
            && Float.isFinite(nx) && Float.isFinite(ny) && Float.isFinite(nz)
            && Float.isFinite(energy) && energy > 0 && machine != null && machine.valid() && pose != null && pose.valid();
    }
}
