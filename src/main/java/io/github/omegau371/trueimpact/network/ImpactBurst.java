package io.github.omegau371.trueimpact.network;

import net.minecraft.world.level.block.state.BlockState;

/** World coordinates in blocks, pre-impact point velocity in blocks/second, outward unit normal. */
public record ImpactBurst(BlockState state, double x, double y, double z, float vx, float vy, float vz,
                          float nx, float ny, float nz, float energy, int flags) {
    public static final int BREAK = 1, MOVING = 2, SHEAR = 4, SCRAPE = 8, ROPE = 16;

    public boolean terrainBreak() {
        return (flags & (BREAK | MOVING)) == BREAK;
    }

    public boolean valid() {
        return state != null && !state.isAir() && Math.abs(x) <= 30_000_000 && Math.abs(z) <= 30_000_000
            && Math.abs(y) <= 30_000_000 && Float.isFinite(vx) && Float.isFinite(vy) && Float.isFinite(vz)
            && Float.isFinite(nx) && Float.isFinite(ny) && Float.isFinite(nz)
            && Float.isFinite(energy) && energy > 0;
    }
}
