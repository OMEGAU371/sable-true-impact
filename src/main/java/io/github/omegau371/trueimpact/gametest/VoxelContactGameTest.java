package io.github.omegau371.trueimpact.gametest;

import dev.ryanhcode.sable.api.physics.callback.BlockSubLevelCollisionCallback.CollisionResult;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.sable.SableVictimCapture;
import io.github.omegau371.trueimpact.sable.TrueImpactBlockCallbackRegistry;
import io.github.omegau371.trueimpact.sable.VoxelContactCallback;
import java.util.Arrays;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3d;

@GameTestHolder("true_impact")
@PrefixGameTestTemplate(false)
public final class VoxelContactGameTest {
    @GameTest(batch = "ti_voxel", templateNamespace = "sable", template = "physicstest.gravity")
    public static void preserveTerrainAndProviderResponses(GameTestHelper helper) {
        boolean saved = ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED;
        double threshold = ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS;
        try {
            ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED = true;
            ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS = 2;
            TrueImpactBlockCallbackRegistry.clear();
            SableVictimCapture.clearForTick();
            var stone = Blocks.STONE.defaultBlockState();
            var terrain = new VoxelContactCallback(null, stone, helper);
            for (double speed : new double[]{0, 2, 7, 9, 0}) {
                var response = terrain.onCollision(8, 1, 3, 0, 0, 0, 8.5, 2, 3.5, speed, false);
                helper.assertTrue(Arrays.equals(response, new double[4]), "passive contact changed motion");
            }
            var samples = TrueImpactBlockCallbackRegistry.snapshotAndClear();
            helper.assertTrue(samples.size() == 1 && samples.getFirst().speed() == 9,
                "cached shape lost the peak speed");
            helper.assertTrue(SableVictimCapture.captureCount() == 5, "missing fallback identity");
            ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED = false;
            terrain.onCollision(8, 1, 3, 0, 0, 0, 8.5, 2, 3.5, 1.5, false);
            helper.assertTrue(TrueImpactBlockCallbackRegistry.snapshotAndClear().size() == 1,
                "legacy mode change ignored by cached block");
            ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED = true;
            int[] calls = {0};
            var conveyor = new VoxelContactCallback((pos, other, point, speed) -> {
                calls[0]++;
                helper.assertTrue(other != null && other.getX() == -5 && point.y == 2, "contact coordinates changed");
                return new CollisionResult(new Vector3d(1.5, 0, -.25), speed > 2);
            }, stone, helper);
            for (double speed : new double[]{0, 9}) {
                var response = conveyor.onCollision(8, 1, 3, -5, 8, 2, 8.5, 2, 3.5, speed, true);
                helper.assertTrue(Arrays.equals(response, new double[]{1.5, 0, -.25, speed > 2 ? 1 : 0}),
                    "provider's response was changed");
            }
            helper.assertTrue(calls[0] == 2 && !TrueImpactBlockCallbackRegistry.hasContacts(),
                "veto or slow contact recorded as damage");
        } finally {
            TrueImpactBlockCallbackRegistry.clear();
            SableVictimCapture.clearForTick();
            ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED = saved;
            ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS = threshold;
        }
        helper.succeed();
    }
}
