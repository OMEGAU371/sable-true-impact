package io.github.omegau371.trueimpact.gametest;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.neoforge.gametest.SableTestHelper;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.damage.SublevelDamageAccumulator;
import io.github.omegau371.trueimpact.stress.SubLevelFractureHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3d;

@GameTestHolder("true_impact")
@PrefixGameTestTemplate(false)
public final class SecondaryFractureGameTest {
    private static final BlockPos GLASS = new BlockPos(1, 0, 0);
    private static final BlockPos OBSIDIAN = new BlockPos(-1, 0, 0);

    @GameTest(batch = "ti_secondary", templateNamespace = "sable", template = "physicstest.gravity")
    public static void secondaryFractureRespectsMaterialAndClearsDamage(GameTestHelper helper) {
        var level = helper.getLevel();
        var container = SubLevelContainer.getContainer(level);
        var panel = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("create:copycat_panel"));
        var body = SableTestHelper.spawnSubLevel(container,
            SableTestHelper.absolutePosition(helper, new Vector3d(1.5, 6.5, 1.5)), accessor -> {
                for (int x = -1; x <= 1; x++) {
                    accessor.setBlock(new BlockPos(x, -1, 0), Blocks.BEDROCK.defaultBlockState(), 2);
                }
                accessor.setBlock(GLASS, panel.orElse(Blocks.GLASS).defaultBlockState(), 2);
                accessor.setBlock(OBSIDIAN, panel.orElse(Blocks.OBSIDIAN).defaultBlockState(), 2);
            });

        var plot = body.getPlot();
        var acc = plot.getEmbeddedLevelAccessor();
        var center = plot.getCenterBlock();
        int id = body.getRuntimeId();
        boolean breaking = ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING;
        boolean fracture = ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE;
        try {
            if (panel.isPresent()) {
                setCover(acc.getBlockEntity(GLASS), Blocks.GLASS.defaultBlockState());
                setCover(acc.getBlockEntity(OBSIDIAN), Blocks.OBSIDIAN.defaultBlockState());
            }
            // Simulate old cracks from a previous cover plus the current glass.
            for (var material : new MaterialClass[]{MaterialClass.WOOD, MaterialClass.BRITTLE}) {
                SublevelDamageAccumulator.accumulate(id, 1, 0, 0, material, 5.0, 10.0);
            }
            ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE = true;
            ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING = false;
            SubLevelFractureHelper.execute(body, acc, level, center, 0, 0, 0, 40, 0.5, 0.5, 0.5);
            helper.assertTrue(!acc.getBlockState(GLASS).isAir(), "Breaking disabled but glass removed");

            ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING = true;
            SubLevelFractureHelper.execute(body, acc, level, center, 0, 0, 0, 40, 0.5, 0.5, 0.5);
            helper.assertTrue(acc.getBlockState(GLASS).isAir(), "Glass should fracture at 40 J");
            helper.assertTrue(acc.getBlockState(OBSIDIAN).is(panel.orElse(Blocks.OBSIDIAN)),
                "Obsidian host should retain its original block");
            for (var material : new MaterialClass[]{MaterialClass.WOOD, MaterialClass.BRITTLE}) {
                helper.assertTrue(SublevelDamageAccumulator.getSnapshot(id, 1, 0, 0, material) == null,
                    "Left stale cracks after removing glass for " + material);
            }
            // Force a normally fragile, unbreakable host into the eligible set.
            acc.setBlock(new BlockPos(0, 1, 0), Blocks.BARRIER.defaultBlockState(), 2);
            SubLevelFractureHelper.execute(body, acc, level, center, 0, 0, 0, 1000, 0.5, 0.5, 0.5);
            helper.assertTrue(acc.getBlockState(new BlockPos(0, 1, 0)).is(Blocks.BARRIER),
                "Secondary damage removed an unbreakable block");
        } finally {
            ImpactRuntimeConfig.ENABLE_BLOCK_BREAKING = breaking;
            ImpactRuntimeConfig.ENABLE_STRESS_FRACTURE = fracture;
            SublevelDamageAccumulator.clearForRuntimeId(id);
            if (!body.isRemoved()) container.removeSubLevel(body, SubLevelRemovalReason.REMOVED);
        }
        helper.succeed();
    }

    private static void setCover(Object entity, BlockState material) {
        if (entity == null) throw new AssertionError("Copycat panel did not create its block entity");
        try {
            entity.getClass().getMethod("setMaterial", BlockState.class).invoke(entity, material);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Could not set Create copycat material", failure);
        }
    }
}
