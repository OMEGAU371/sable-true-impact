package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.damage.GameplayMode;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3d;

@GameTestHolder("true_impact")
@PrefixGameTestTemplate(false)
public final class FragileContactGameTest {
    private static boolean passes(ServerLevel level, BlockPos pos, double speed) {
        var point = new Vector3d(pos.getX(), pos.getY() + .5, pos.getZ() + .5);
        return FragileContacts.capture(level, pos, point, speed).removeCollision();
    }

    @GameTest(batch = "ti_fragile", templateNamespace = "sable", template = "physicstest.gravity")
    public static void deferFragileContactsOnceAndRespectReplacements(GameTestHelper helper) {
        var level = helper.getLevel();
        var pumpkin = helper.absolutePos(new BlockPos(1, 3, 1));
        var melon = helper.absolutePos(new BlockPos(3, 3, 1));
        var leaves = helper.absolutePos(new BlockPos(1, 3, 3));
        var ice = helper.absolutePos(new BlockPos(3, 3, 3));
        var persistent = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        var oldMode = ImpactRuntimeConfig.GAMEPLAY_MODE;
        boolean breaking = ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING;
        boolean effects = ImpactRuntimeConfig.APPLY_BLOCK_EFFECTS;
        try {
            ImpactRuntimeConfig.GAMEPLAY_MODE = GameplayMode.CUSTOM;
            ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING = true;
            ImpactRuntimeConfig.APPLY_BLOCK_EFFECTS = true;
            level.setBlock(pumpkin, Blocks.PUMPKIN.defaultBlockState(), 2);
            level.setBlock(melon, Blocks.MELON.defaultBlockState(), 2);
            level.setBlock(leaves, persistent, 2);
            level.setBlock(ice, Blocks.ICE.defaultBlockState(), 2);
            helper.assertTrue(!passes(level, pumpkin, 1), "Slow contact lost collision");
            helper.assertTrue(!passes(level, ice, 30), "Ice bypassed the impact solver");
            helper.assertTrue(!passes(level, leaves, 30), "Persistent leaves lost collision");
            helper.assertTrue(passes(level, pumpkin, 16) && passes(level, pumpkin, 24), "Repeated contact blocked");
            helper.assertTrue(passes(level, melon, 16), "Melon was not reserved");
            helper.assertTrue(level.getBlockState(pumpkin).is(Blocks.PUMPKIN)
                && level.getBlockState(melon).is(Blocks.MELON), "Block removed during the physics step");

            level.setBlock(melon, Blocks.STONE.defaultBlockState(), 2);
            SableFeedback.finishFragile();
            helper.assertTrue(level.isEmptyBlock(pumpkin), "Pending pumpkin survived the flush");
            helper.assertTrue(level.getBlockState(melon).is(Blocks.STONE), "Old contact removed a replacement");
            helper.assertTrue(level.getBlockState(leaves) == persistent, "Persistent leaves were removed");
            helper.assertTrue(level.getBlockState(ice).is(Blocks.ICE), "Ice melted or broke without TI damage");

            level.setBlock(pumpkin, Blocks.PUMPKIN.defaultBlockState(), 2);
            SableFeedback.finishFragile();
            helper.assertTrue(level.getBlockState(pumpkin).is(Blocks.PUMPKIN), "Duplicate removal was replayed");
        } finally {
            FragileContacts.clear();
            ImpactRuntimeConfig.GAMEPLAY_MODE = oldMode;
            ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING = breaking;
            ImpactRuntimeConfig.APPLY_BLOCK_EFFECTS = effects;
        }
        helper.succeed();
    }
}
