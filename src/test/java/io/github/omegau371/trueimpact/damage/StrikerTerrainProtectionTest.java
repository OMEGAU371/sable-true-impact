package io.github.omegau371.trueimpact.damage;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.stress.StressPropagator;
import io.github.omegau371.trueimpact.stress.StressPropagator.FractureCandidate;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.5.17:铁块高速撞石头,铁块反而碎 → structure-vs-terrain 撞击物保护。
 *
 * 关键:iron_block 与 stone 的 vanilla breakThresholdJ 相同(blastResist 都是 6,
 * 489.8J),无法区分材质,必须用 TI 材质等级阈值(METAL 120 / STONE 50 /
 * HIGH_STRENGTH 300 / SOFT_SOIL 5)判定"撞击物显著硬于地形"才衰减。
 */
class StrikerTerrainProtectionTest {

    private static final double TOLERANCE = ImpactRuntimeConfig.STRIKER_YIELD_TOLERANCE;
    private static final double SPLIT = ImpactRuntimeConfig.STRUCTURE_VS_TERRAIN_SPLIT_COEFFICIENT;

    @Test
    void iron_vs_stone_attenuates() {
        // METAL 120 vs STONE 50:120 > 50×1.5 → share = 2×50/170 ≈ 0.588
        double share = StrikerTerrainProtection.computeShare(MaterialClass.METAL, MaterialClass.STONE, TOLERANCE, SPLIT);
        assertEquals(2.0 * 50.0 / 170.0, share, 1e-9);
        assertTrue(share < 1.0, "铁撞石必须衰减");
    }

    @Test
    void iron_vs_obsidian_no_attenuation() {
        // 120 > 300×1.5? 否 → 铁块撞黑曜石吃全量(撞硬墙自己碎,符合物理)
        assertEquals(1.0, StrikerTerrainProtection.computeShare(MaterialClass.METAL, MaterialClass.HIGH_STRENGTH, TOLERANCE, SPLIT), 1e-9);
    }

    @Test
    void wood_vs_stone_no_attenuation() {
        // 20 > 50×1.5? 否 → 木头撞石头照常碎(现状保持)
        assertEquals(1.0, StrikerTerrainProtection.computeShare(MaterialClass.WOOD, MaterialClass.STONE, TOLERANCE, SPLIT), 1e-9);
    }

    @Test
    void stone_vs_dirt_strongly_attenuates() {
        // STONE 50 vs SOFT_SOIL 5:share = 2×5/55 ≈ 0.18,石头结构砸泥土几乎无损
        double share = StrikerTerrainProtection.computeShare(MaterialClass.STONE, MaterialClass.SOFT_SOIL, TOLERANCE, SPLIT);
        assertEquals(2.0 * 5.0 / 55.0, share, 1e-9);
    }

    @Test
    void iron_vs_generic_attenuates_moderately() {
        // METAL 120 vs GENERIC 40:share = 2×40/160 = 0.5
        double share = StrikerTerrainProtection.computeShare(MaterialClass.METAL, MaterialClass.GENERIC, TOLERANCE, SPLIT);
        assertEquals(2.0 * 40.0 / 160.0, share, 1e-9);
    }

    @Test
    void same_material_no_attenuation() {
        // METAL vs METAL:120 > 180? 否 → 铁撞铁对等受损
        assertEquals(1.0, StrikerTerrainProtection.computeShare(MaterialClass.METAL, MaterialClass.METAL, TOLERANCE, SPLIT), 1e-9);
    }

    @Test
    void all_class_pairs_return_bounded_share() {
        for (MaterialClass s : MaterialClass.values()) {
            for (MaterialClass v : MaterialClass.values()) {
                double share = StrikerTerrainProtection.computeShare(s, v, TOLERANCE, SPLIT);
                assertTrue(Double.isFinite(share) && share > 0.0 && share <= 1.0,
                        s + " vs " + v + " → share=" + share + " 必须在 (0,1]");
            }
        }
    }

    // A 480 J seed divides across the four edges. No edge can spend the whole seed.
    @Test
    void plateSharesCrashEnergyWhileSingleIronNeckCanStillFail() {
        Map<String, MaterialClass> plate = new HashMap<>();
        for (int x = 0; x <= 2; x++) {
            for (int z = 0; z <= 2; z++) {
                plate.put(x + ",1," + z, MaterialClass.METAL);
            }
        }
        List<FractureCandidate> crash = StressPropagator.propagate(
                1, 1, 1, 1000.0, (lx, ly, lz) -> plate.get(lx + "," + ly + "," + lz), 5);
        assertTrue(crash.isEmpty(), "90 J per edge is below the iron threshold");
        var neck = StressPropagator.propagate(0,0,0,1000,
            (x,y,z) -> x >= 1 && x <= 2 && y == 0 && z == 0 ? MaterialClass.METAL : null,5);
        assertTrue(neck.contains(new FractureCandidate(1,0,0)), "A single neck carries all the work");
    }
}
