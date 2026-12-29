package io.github.omegau371.trueimpact.gametest;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.neoforge.gametest.SableTestHelper;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import io.github.omegau371.trueimpact.TrueImpactConfig;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.diagnostic.ImpactPerformance;
import io.github.omegau371.trueimpact.damage.BlockDamageAccumulator;
import io.github.omegau371.trueimpact.damage.CompactionRule;
import io.github.omegau371.trueimpact.damage.CrackOverlayTracker;
import io.github.omegau371.trueimpact.damage.DeferredDamageEvent;
import io.github.omegau371.trueimpact.damage.DeferredDamageQueue;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageQueue;
import io.github.omegau371.trueimpact.damage.GameplayMode;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.MaterialResponsePlanner;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.damage.SublevelDamageAccumulator;
import io.github.omegau371.trueimpact.damage.VictimInfo;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3d;

@GameTestHolder("true_impact")
@PrefixGameTestTemplate(false)
public final class GameplayModeGameTest {
    private static final BlockPos BODY_GLASS = new BlockPos(0, 1, 0);
    private static final String GLASS = "minecraft:glass";
    private static final String GRASS = "minecraft:grass_block";

    @GameTest(batch = "ti_gameplay", templateNamespace = "sable", template = "physicstest.gravity")
    public static void modeCommandsGateDeferredImpacts(GameTestHelper helper) {
        var level = helper.getLevel();
        var levelKey = level.dimension().location().toString();
        var glass = helper.absolutePos(new BlockPos(0, 1, 0));
        var grass = helper.absolutePos(new BlockPos(2, 1, 2));
        var originalMode = ImpactRuntimeConfig.GAMEPLAY_MODE;
        var originalRules = ImpactRuntimeConfig.COMPACTION_RULES;
        var container = SubLevelContainer.getContainer(level);
        var body = SableTestHelper.spawnSubLevel(container,
            SableTestHelper.absolutePosition(helper, new Vector3d(1.5, 6.5, 1.5)), accessor -> {
                accessor.setBlock(BlockPos.ZERO, Blocks.BEDROCK.defaultBlockState(), 2);
                accessor.setBlock(BODY_GLASS, Blocks.GLASS.defaultBlockState(), 2);
            });

        // Keep each mode active across a real ServerTickEvent.Post before checking its effects.
        class Trial {
            void step(GameplayMode previous, GameplayMode next) {
                boolean scheduled = false;
                try {
                    if (previous == null) {
                        level.setBlock(glass, Blocks.GLASS.defaultBlockState(), 2);
                        level.setBlock(grass, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                        // A deterministic low-energy compaction hit must never break the grass.
                        ImpactRuntimeConfig.COMPACTION_RULES = List.of(new CompactionRule(GRASS, "minecraft:dirt", 0.5, 1));
                    } else {
                        checkResult(previous);
                    }
                    if (next != null) {
                        command(helper, "mode " + next.id());
                        helper.assertTrue(ImpactRuntimeConfig.GAMEPLAY_MODE == next, "Mode command failed for " + next);
                        enqueueWorld(glass, GLASS, MaterialClass.BRITTLE, 1000);
                        enqueueWorld(grass, GRASS, MaterialClass.SOFT_SOIL, 1);
                        if (next != GameplayMode.CUSTOM) {
                            helper.assertTrue(DeferredSublevelDamageQueue.enqueue(new DeferredSublevelDamageEvent(
                                level.getGameTime(), levelKey, body.getRuntimeId(), 0, 1, 0, 300, 0, 1, 0,
                                Double.NaN, Double.NaN, Double.NaN, 0, 1, 0, body.getMassTracker().getMass(),
                                -1, Double.NaN, Double.NaN, Double.NaN)), "Could not enqueue sublevel hit");
                        }
                        GameplayMode following = switch (next) {
                            case PRACTICE -> GameplayMode.COMBAT;
                            case COMBAT -> GameplayMode.CUSTOM;
                            default -> null;
                        };
                        helper.runAfterDelay(2, () -> step(next, following));
                        scheduled = true;
                        return;
                    }
                    command(helper, "perf");
                    var perf = ImpactPerformance.snapshot();
                    helper.assertTrue(perf.samples() > 0 && perf.samples() <= 200
                            && perf.world() >= 6 && perf.sublevel() >= 2,
                        "Performance window did not count protected contacts before filtering");
                    TrueImpactMod.LOGGER.info("[TI-MODE-TEST] perf={}", perf);
                    command(helper, "mode survival");
                    helper.assertTrue(ImpactRuntimeConfig.GAMEPLAY_MODE == GameplayMode.SURVIVAL
                            && ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS >= 3.5
                            && !ImpactRuntimeConfig.ENABLE_IMPACT_SHEAR,
                        "Survival driving protection or shear override was lost");
                    command(helper, "mode realistic");
                    helper.assertTrue(ImpactRuntimeConfig.GAMEPLAY_MODE == GameplayMode.REALISTIC
                            && ImpactRuntimeConfig.ENABLE_IMPACT_SHEAR, "Realistic shear disabled");
                    double base = TrueImpactConfig.effectiveMultiplier();
                    command(helper, "mode destruction");
                    helper.assertTrue(ImpactRuntimeConfig.GAMEPLAY_MODE == GameplayMode.DESTRUCTION
                            && ImpactRuntimeConfig.ENABLE_IMPACT_SHEAR
                            && Math.abs(TrueImpactConfig.effectiveMultiplier() - base * 2.5) < 1e-6,
                        "Destruction multiplier did not apply exactly once");
                    command(helper, "mode reset");
                    command(helper, "mode");
                    helper.assertTrue(ImpactRuntimeConfig.GAMEPLAY_MODE == TrueImpactConfig.GAMEPLAY_MODE.get().mode(),
                        "Mode reset did not restore the server setting");
                    var server = level.getServer();
                    var ordinary = server.createCommandSourceStack().withPermission(1);
                    var root = server.getCommands().getDispatcher().getRoot().getChild("trueimpact");
                    helper.assertTrue(!root.getChild("mode").canUse(ordinary) && !root.getChild("perf").canUse(ordinary),
                        "Non-operators have access to server controls");
                } finally {
                    if (!scheduled) {
                        ImpactRuntimeConfig.COMPACTION_RULES = originalRules;
                        TrueImpactMod.setGameplayMode(originalMode);
                        clearWorld(glass, GLASS);
                        clearWorld(grass, GRASS);
                        SublevelDamageAccumulator.clearForRuntimeId(levelKey, body.getRuntimeId());
                        if (!body.isRemoved()) container.removeSubLevel(body, SubLevelRemovalReason.REMOVED);
                    }
                }
                helper.succeed();
            }

            void enqueueWorld(BlockPos pos, String id, MaterialClass material, double energy) {
                helper.assertTrue(DeferredDamageQueue.enqueue(new DeferredDamageEvent(level.getGameTime(), levelKey,
                    id, pos.getX(), pos.getY(), pos.getZ(), material, energy, 10,
                    VictimInfo.Source.CALLBACK_BLOCK_POS, VictimInfo.Confidence.EXACT)), "Could not enqueue " + id);
            }

            void checkResult(GameplayMode mode) {
                helper.assertTrue(DeferredDamageQueue.stats().pending() == 0 && DeferredSublevelDamageQueue.pendingCount() == 0,
                    mode + " left damage events pending before mode switch");
                helper.assertTrue(!body.isRemoved(), mode + " removed the bedrock body");
                var physical = body.getPlot().getEmbeddedLevelAccessor().getBlockState(BODY_GLASS);
                if (mode == GameplayMode.PRACTICE) {
                    helper.assertTrue(physical.is(Blocks.GLASS), "Practice damaged physical glass");
                    helper.assertTrue(SublevelDamageAccumulator.getSnapshot(levelKey, body.getRuntimeId(), 0, 1, 0,
                        MaterialClass.BRITTLE) == null, "Practice stored physical glass damage");
                } else {
                    helper.assertTrue(physical.isAir(), "Combat did not break physical glass");
                }
                if (mode == GameplayMode.CUSTOM) {
                    helper.assertTrue(level.getBlockState(glass).isAir(), "Custom did not break world glass");
                    helper.assertTrue(level.getBlockState(grass).is(Blocks.DIRT), "Custom did not compact grass");
                } else {
                    helper.assertTrue(level.getBlockState(glass).is(Blocks.GLASS), mode + " broke world glass");
                    helper.assertTrue(level.getBlockState(grass).is(Blocks.GRASS_BLOCK), mode + " compacted grass");
                    assertNoDamage(glass, GLASS);
                    assertNoDamage(grass, GRASS);
                }
            }

            void assertNoDamage(BlockPos pos, String id) {
                helper.assertTrue(BlockDamageAccumulator.getSnapshot(levelKey, pos.getX(), pos.getY(), pos.getZ(), id) == null,
                    "Protected block retained damage at " + pos);
            }

            void clearWorld(BlockPos pos, String id) {
                var key = new BlockDamageAccumulator.AccKey(levelKey, pos.getX(), pos.getY(), pos.getZ(), id);
                BlockDamageAccumulator.removeEntry(key);
                MaterialResponsePlanner.forget(key);
                int breaker = CrackOverlayTracker.removeEntry(key);
                if (breaker != Integer.MIN_VALUE) level.destroyBlockProgress(breaker, pos, -1);
            }
        }

        new Trial().step(null, GameplayMode.PRACTICE);
    }

    private static void command(GameTestHelper helper, String args) {
        var server = helper.getLevel().getServer();
        boolean[] success = {false};
        var source = server.createCommandSourceStack().withPermission(2).withSuppressedOutput()
            .withCallback((ok, result) -> success[0] = ok && result == 1);
        server.getCommands().performPrefixedCommand(source, "trueimpact " + args);
        helper.assertTrue(success[0], "Command failed or returned no result: /trueimpact " + args);
    }
}
