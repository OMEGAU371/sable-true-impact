package io.github.omegau371.trueimpact.gametest;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.neoforge.gametest.SableTestHelper;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.damage.DamageState;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig.StaticStress;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.damage.SublevelDamageAccumulator;
import io.github.omegau371.trueimpact.glue.GlueRule;
import io.github.omegau371.trueimpact.sable.StaticStressSystem;
import io.github.omegau371.trueimpact.storage.GlueStore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3d;

@GameTestHolder("true_impact")
@PrefixGameTestTemplate(false)
public final class StaticStressGameTest {
    @GameTest(batch = "ti_static", templateNamespace = "sable", template = "physicstest.gravity", timeoutTicks = 280)
    public static void glassFootCracksOnlyAfterSustainedOverload(GameTestHelper helper) {
        var level = helper.getLevel();
        var container = SubLevelContainer.getContainer(level);
        var original = ImpactRuntimeConfig.STATIC_STRESS;
        var levelKey = level.dimension().location().toString();
        // Stay a full voxel away from the 5 x 13 x 5 GameTest barrier shell.
        var pad = helper.absolutePos(new BlockPos(2, 1, 2));
        var saved = level.getBlockState(pad);
        var body = SableTestHelper.spawnSubLevel(container,
            new Vector3d(pad.getX() + 0.5, pad.getY() + 1.505, pad.getZ() + 0.5), accessor -> {
                accessor.setBlock(BlockPos.ZERO, Blocks.GLASS.defaultBlockState(), 2);
                for (BlockPos p : BlockPos.betweenClosed(-1, 1, -1, 1, 8, 1)) {
                    accessor.setBlock(p.immutable(), Blocks.NETHERITE_BLOCK.defaultBlockState(), 2);
                }
            });
        int id = body.getRuntimeId();
        var blocks = body.getPlot().getEmbeddedLevelAccessor();

        class Trial {
            boolean cracked;
            int checks;

            void monitor() {
                boolean scheduled = false;
                try {
                    helper.assertTrue(!body.isRemoved() && blocks.getBlockState(BlockPos.ZERO).is(Blocks.GLASS),
                        "Monitoring broke the glass support");
                    var reading = StaticStressSystem.inspect(level, Vec3.ZERO, id);
                    TrueImpactMod.LOGGER.info("[TI-STATIC-TEST] monitor={}", reading);
                    helper.assertTrue(reading.supports() == 1 && reading.ratio() > 1,
                        "Expected a supported overloaded body, got " + reading);
                    var detailed = StaticStressSystem.inspectJoints(level, Vec3.ZERO, id);
                    helper.assertTrue(reading.sample() == null && detailed.sample() != null
                        && detailed.geometry() == reading.geometry()
                        && detailed.ratio() == reading.ratio() && detailed.peak().equals(reading.peak()),
                        "Sampling changed the governing load");
                    var sample = detailed.sample();
                    helper.assertTrue(sample.unsupportedCells() == 0 && sample.joints().stream().anyMatch(j ->
                        j.low().x() == 0 && j.low().y() == 0 && j.low().z() == 0 && j.axis() == 1
                        && j.area() == 1 && j.loadN() > 0 && j.ratio() > 0), "Missing loaded glass joint");
                    inspectCoatings(detailed);
                    // A missing support invalidates this reading, not the last known geometry.
                    var support = level.getBlockState(pad);
                    try {
                        level.setBlock(pad, Blocks.AIR.defaultBlockState(), 2);
                        var airborne = StaticStressSystem.inspectJoints(level, Vec3.ZERO, id);
                        helper.assertTrue(airborne.status().equals("unsupported") && airborne.sample() == null
                                && airborne.geometry() == detailed.geometry(),
                            "Losing the support changed the structure identity or reported a safe reading");
                    } finally {
                        level.setBlock(pad, support, 2);
                    }
                    boolean[] success = {false};
                    var source = level.getServer().createCommandSourceStack().withPermission(2).withSuppressedOutput()
                        .withCallback((ok, result) -> success[0] = ok && result == 1);
                    level.getServer().getCommands().performPrefixedCommand(source, "trueimpact stress " + id);
                    helper.assertTrue(success[0], "OP2 stress command failed");
                    success[0] = false;
                    level.getServer().getCommands().performPrefixedCommand(source, "trueimpact stress joints " + id + " 0 0 0");
                    helper.assertTrue(success[0], "Expected a single joint at the glass foot");
                    helper.assertTrue(snapshot() == null, "Monitoring or inspection stored a crack");
                    var low = level.getServer().createCommandSourceStack().withPermission(1);
                    var commands = level.getServer().getCommands().getDispatcher().getRoot().getChild("trueimpact");
                    helper.assertTrue(!commands.getChild("stress").canUse(low), "Stress inspection granted to non-operator");
                    ImpactRuntimeConfig.STATIC_STRESS = new StaticStress(true, true, 5, 64, 1.0, 0, false);
                    var limited = StaticStressSystem.inspectJoints(level, Vec3.ZERO, id);
                    helper.assertTrue(limited.status().equals("oversize") && limited.peak() == null && limited.sample() == null,
                        "Incomplete body must not be analysed when budget is smaller than the 81-cell bounds");
                    ImpactRuntimeConfig.STATIC_STRESS = new StaticStress(true, true, 5, 8192, 1.0, 40, false);
                    helper.runAfterDelay(1, this::observe);
                    scheduled = true;
                } finally {
                    if (!scheduled) cleanup();
                }
            }

            void inspectCoatings(StaticStressSystem.Reading bare) {
                var foot = body.getPlot().getCenterBlock();
                try {
                    GlueStore.set(level, foot, Direction.UP, 3, new GlueRule(true, 0, GlueRule.DIRECT));
                    helper.assertTrue(!GlueStore.inspectWeightProtection(level, foot),
                        "Impact-only coating was reported as weight protection");
                    GlueStore.set(level, foot, Direction.UP, 3);
                    var locked = StaticStressSystem.inspectJoints(level, Vec3.ZERO, id);
                    helper.assertTrue(GlueStore.inspectWeightProtection(level, foot)
                            && GlueStore.inspectWeightProtection(level, foot.above())
                            && locked.geometry() == bare.geometry() && locked.ratio() == bare.ratio()
                            && locked.peak().equals(bare.peak()),
                        "Weight protection hid the measured load or changed the comparison geometry");
                    GlueStore.set(level, foot, Direction.UP, 0);
                    // Deliberately seed a stale seam against air. Observation must not repair the save.
                    GlueStore.set(level, foot, Direction.EAST, 3);
                    helper.assertTrue(!GlueStore.inspectWeightProtection(level, foot)
                            && GlueStore.get(level, foot, Direction.EAST) == 3,
                        "Diagram inspection honoured or deleted a separated seam");
                } finally {
                    GlueStore.set(level, foot, Direction.UP, 0);
                    GlueStore.set(level, foot, Direction.EAST, 0);
                }
            }

            SublevelDamageAccumulator.Snapshot snapshot() {
                return SublevelDamageAccumulator.getSnapshot(levelKey, id, 0, 0, 0, MaterialClass.BRITTLE);
            }

            void observe() {
                boolean scheduled = false;
                try {
                    helper.assertTrue(!body.isRemoved(), "The entire load disappeared");
                    var snap = snapshot();
                    if (checks < 39) {
                        helper.assertTrue(snap == null && blocks.getBlockState(BlockPos.ZERO).is(Blocks.GLASS),
                            "Initial protection allowed damage during the 40-tick grace period");
                    }
                    if (blocks.getBlockState(BlockPos.ZERO).isAir()) {
                        helper.assertTrue(cracked, "Glass broke before a sustained-load crack was visible");
                        helper.assertTrue(blocks.getBlockState(BlockPos.ZERO.above()).is(Blocks.NETHERITE_BLOCK),
                            "Static fracture removed the load");
                        helper.assertTrue(snap == null, "Broken glass retained damage");
                        TrueImpactMod.LOGGER.info("[TI-STATIC-TEST] glass cracked then broke after {} checks", checks);
                    } else {
                        if (!cracked && snap != null && snap.damageState() == DamageState.CRACKED && snap.hitCount() == 0) {
                            int stage = SublevelDamageAccumulator.monotonicProgress(snap.key(), -1);
                            helper.assertTrue(stage >= 0, "Overloaded glass never displayed a crack");
                            TrueImpactMod.LOGGER.info("[TI-STATIC-TEST] static crack ratio={} stage={}", snap.ratio(), stage);
                            cracked = true;
                        }
                        helper.assertTrue(++checks < 190, "No static fracture after 190 ticks");
                        helper.runAfterDelay(1, this::observe);
                        scheduled = true;
                        return;
                    }
                } finally {
                    if (!scheduled) cleanup();
                }
                helper.succeed();
            }

            void cleanup() {
                ImpactRuntimeConfig.STATIC_STRESS = original;
                StaticStressSystem.clear();
                TrueImpactMod.PHASE3A_BROKEN_SUBLEVELS.remove(body);
                SublevelDamageAccumulator.clearForRuntimeId(levelKey, id);
                if (!body.isRemoved()) container.removeSubLevel(body, SubLevelRemovalReason.REMOVED);
                level.setBlock(pad, saved, 2);
            }
        }

        level.setBlock(pad, Blocks.BEDROCK.defaultBlockState(), 2);
        ImpactRuntimeConfig.STATIC_STRESS = new StaticStress(true, false, 5, 8192, 1.0, 0, false);
        helper.runAfterDelay(60, new Trial()::monitor);
    }
}
