package io.github.omegau371.trueimpact.gametest;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.neoforge.gametest.SableTestHelper;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelSerializer;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.damage.SublevelDamageAccumulator;
import io.github.omegau371.trueimpact.sable.DamageBodies;
import io.github.omegau371.trueimpact.sable.FractureRepair;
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
public final class DamageBodiesGameTest {
    @GameTest(batch = "ti_damage_reload", templateNamespace = "sable", template = "physicstest.gravity")
    public static void immediateReloadRebindsDamageAndMergesANewHit(GameTestHelper helper) {
        var level = helper.getLevel();
        var dim = level.dimension().location().toString();
        var container = SubLevelContainer.getContainer(level);
        var halfLife = ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS;
        var original = SableTestHelper.spawnSingleBlockSubLevel(container,
                SableTestHelper.absolutePosition(helper, new Vector3d(2.5, 7.5, 2.5)), Blocks.GLASS.defaultBlockState());
        var uuid = DamageBodies.id(original);
        int oldId = original.getRuntimeId();

        class Trial {
            ServerSubLevel loaded;

            void reload() {
                boolean scheduled = false;
                try {
                    ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS = 0;
                    long tick = level.getGameTime();
                    SublevelDamageAccumulator.accumulate(dim, oldId, 0, 0, 0, MaterialClass.BRITTLE,
                            4, 10, tick, "minecraft:glass");
                    var data = SubLevelSerializer.toData(original, List.of());
                    container.removeSubLevel(original, SubLevelRemovalReason.UNLOADED);
                    helper.assertTrue(DamageBodies.get(level, oldId) == null && DamageBodies.byId(level, uuid) == null
                            && read(oldId) == null, "Unloaded body left a live runtime handle or impact");
                    loaded = SubLevelSerializer.fullyLoad(level, data);
                    helper.assertTrue(loaded != null && loaded.getRuntimeId() != oldId
                            && DamageBodies.byId(level, uuid) == loaded
                            && DamageBodies.get(level, loaded.getRuntimeId()) == loaded,
                            "Sable did not bind the saved UUID to a new runtime ID");
                    // Hit the new handle before the next tick can restore its previous damage.
                    SublevelDamageAccumulator.accumulate(dim, loaded.getRuntimeId(), 0, 0, 0, MaterialClass.BRITTLE,
                            3, 10, tick, "minecraft:glass");
                    helper.runAfterDelay(3, this::verify);
                    scheduled = true;
                } finally {
                    if (!scheduled) cleanup();
                }
            }

            SublevelDamageAccumulator.Snapshot read(int id) {
                return SublevelDamageAccumulator.getSnapshot(dim, id, 0, 0, 0, MaterialClass.BRITTLE);
            }

            void verify() {
                try {
                    var damage = read(loaded.getRuntimeId());
                    helper.assertTrue(read(oldId) == null && damage != null && damage.hitCount() == 2
                            && damage.accumulatedJ() == 7 && damage.breakThresholdJ() == 10,
                            "Immediate reload lost or duplicated a hit. Expected 7 J from two hits, got " + damage);
                } finally {
                    cleanup();
                }
                helper.succeed();
            }

            void cleanup() {
                ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS = halfLife;
                var body = DamageBodies.byId(level, uuid);
                if (body != null) container.removeSubLevel(body, SubLevelRemovalReason.REMOVED);
            }
        }
        helper.runAfterDelay(2, new Trial()::reload);
    }

    @GameTest(batch = "ti_damage_move", templateNamespace = "sable", template = "physicstest.gravity")
    public static void splitMovesOnlyTheDetachedDamage(GameTestHelper helper) {
        var level = helper.getLevel();
        var dim = level.dimension().location().toString();
        var container = SubLevelContainer.getContainer(level);
        var halfLife = ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS;
        var parent = SableTestHelper.spawnSubLevel(container,
            SableTestHelper.absolutePosition(helper, new Vector3d(2.5, 7.5, 2.5)), blocks -> {
                for (int y = 0; y < 3; y++) {
                    blocks.setBlock(new BlockPos(0, y, 0), Blocks.GLASS.defaultBlockState(), 2);
                }
            });

        class Trial {
            ServerSubLevel child;

            void split() {
                boolean scheduled = false;
                try {
                    helper.assertTrue(DamageBodies.get(level, parent.getRuntimeId()) == parent,
                        "Missing runtime ID at assembly");
                    BlockPos middle = DamageBodies.plotPos(parent, 0, 1, 0);
                    var before = DamageBodies.worldCenter(parent, middle);
                    helper.assertTrue(DamageBodies.containing(level, middle) == parent,
                        "Could not identify parent plot");
                    ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS = 0;
                    hit(parent, 0, 3);
                    hit(parent, 1, 5);
                    // Use the same assembler as Sable's connectivity split. The top
                    // cell becomes the anchor, so the middle cell moves to Y=-1.
                    var detached = List.of(middle.above(), middle);
                    child = SubLevelAssemblyHelper.assembleBlocks(level, detached.getFirst(), detached,
                        BoundingBox3i.from(detached));
                    var target = DamageBodies.plotPos(child, 0, -1, 0);
                    helper.assertTrue(!DamageBodies.id(child).equals(DamageBodies.id(parent))
                            && DamageBodies.byId(level, DamageBodies.id(child)) == child,
                        "Child UUID was not allocated independently");
                    helper.assertTrue(DamageBodies.localPos(child, target).equals(new BlockPos(0, -1, 0))
                            && DamageBodies.containing(level, target) == child
                            && DamageBodies.state(child, target).is(Blocks.GLASS)
                            && DamageBodies.state(parent, target) == null,
                        "Moved block resolved to the wrong plot");
                    helper.assertTrue(before.distanceToSqr(DamageBodies.worldCenter(child, target)) < 1e-10,
                        "Changing plots shifted the visible block");
                    // Include delayed block-change processing after Sable clears the old plot.
                    helper.runAfterDelay(2, this::verify);
                    scheduled = true;
                } finally {
                    if (!scheduled) cleanup();
                }
            }

            void hit(ServerSubLevel body, int y, double joules) {
                SublevelDamageAccumulator.accumulate(dim, body.getRuntimeId(), 0, y, 0, MaterialClass.BRITTLE,
                        joules, 10, level.getGameTime(), "minecraft:glass");
            }

            SublevelDamageAccumulator.Snapshot read(ServerSubLevel body, int y) {
                return SublevelDamageAccumulator.getSnapshot(dim, body.getRuntimeId(), 0, y, 0, MaterialClass.BRITTLE);
            }

            void verify() {
                try {
                    var retained = read(parent, 0);
                    var moved = read(child, -1);
                    helper.assertTrue(retained != null && retained.accumulatedJ() == 3 && retained.hitCount() == 1,
                        "Parent lost its own damage");
                    helper.assertTrue(read(parent, 1) == null && read(child, 0) == null,
                        "Split duplicated damage or assigned it to the anchor");
                    helper.assertTrue(moved != null && moved.accumulatedJ() == 5 && moved.hitCount() == 1,
                        "Child did not inherit exactly one hit at local Y=-1");
                    hit(child, -1, 3);
                    helper.assertTrue(read(child, -1).accumulatedJ() == 8 && read(child, -1).hitCount() == 2,
                        "First post-split hit double-counted or forgot the earlier impact");
                    container.removeSubLevel(child, SubLevelRemovalReason.REMOVED);
                    helper.assertTrue(DamageBodies.get(level, child.getRuntimeId()) == null
                            && DamageBodies.byId(level, DamageBodies.id(child)) == null && read(child, -1) == null,
                        "Destroyed body retained its ID or active damage");
                } finally {
                    cleanup();
                }
                helper.succeed();
            }

            void cleanup() {
                ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS = halfLife;
                if (child != null && !child.isRemoved()) container.removeSubLevel(child, SubLevelRemovalReason.REMOVED);
                if (!parent.isRemoved()) container.removeSubLevel(parent, SubLevelRemovalReason.REMOVED);
            }
        }
        helper.runAfterDelay(2, new Trial()::split);
    }

    @GameTest(batch = "ti_edge_repair", templateNamespace = "sable", template = "physicstest.gravity")
    public static void queuedRepairSeparatesEdgeContactAfterStaticBreak(GameTestHelper helper) {
        var level = helper.getLevel();
        var container = SubLevelContainer.getContainer(level);
        var existing = List.copyOf(container.getAllSubLevels());
        var pad = helper.absolutePos(new BlockPos(2, 1, 2));
        var saved = level.getBlockState(pad);
        // The heavy foot keeps the two offset planks balanced until the glass breaks.
        // Afterward (0,0,0) and (1,1,0) touch along an edge, which Sable still connects.
        var parent = SableTestHelper.spawnSubLevel(container,
            new Vector3d(pad.getX() + .25, pad.getY() + 1.505, pad.getZ() + .5), blocks -> {
                blocks.setBlock(BlockPos.ZERO, Blocks.NETHERITE_BLOCK.defaultBlockState(), 2);
                blocks.setBlock(BlockPos.ZERO.above(), Blocks.GLASS.defaultBlockState(), 2);
                blocks.setBlock(BlockPos.ZERO.east().above(), Blocks.OAK_PLANKS.defaultBlockState(), 2);
                blocks.setBlock(BlockPos.ZERO.east().above(2), Blocks.OAK_PLANKS.defaultBlockState(), 2);
            });
        var plot = parent.getPlot();
        var foot = plot.getCenterBlock();
        var bridge = foot.above();
        var top = foot.east().above(2);
        var key = new SublevelDamageAccumulator.AccKey(level.dimension().location().toString(),
            parent.getRuntimeId(), 0, 1, 0, MaterialClass.BRITTLE);

        class Trial {
            double topY;

            void breakBridge() {
                boolean scheduled = false;
                try {
                    var glass = level.getBlockState(bridge);
                    helper.assertTrue(glass.is(Blocks.GLASS) && level.getBlockState(foot).is(Blocks.NETHERITE_BLOCK)
                        && bothPlanksPresent(), "Missing or separated fixture before static damage");
                    topY = DamageBodies.worldCenter(parent, top).y;
                    var snap = SublevelDamageAccumulator.setStaticLoad(key, "minecraft:glass", 50, 1, level.getGameTime());
                    helper.assertTrue(TrueImpactMod.finishCellDamage(level, parent, plot, plot.getEmbeddedLevelAccessor(),
                        glass, snap.accumulatedJ(), snap, null), "Static damage did not remove the connector");
                    helper.runAfterDelay(5, this::beforeRepair);
                    scheduled = true;
                } finally {
                    if (!scheduled) cleanup();
                }
            }

            boolean bothPlanksPresent() {
                return !parent.isRemoved() && level.getBlockState(top).is(Blocks.OAK_PLANKS)
                    && level.getBlockState(top.below()).is(Blocks.OAK_PLANKS);
            }

            void beforeRepair() {
                boolean scheduled = false;
                try {
                    helper.assertTrue(level.getBlockState(bridge).isAir() && level.getBlockState(foot).is(Blocks.NETHERITE_BLOCK)
                        && bothPlanksPresent() && children().isEmpty()
                        && Math.abs(DamageBodies.worldCenter(parent, top).y - topY) < .1,
                        "Expected one stationary edge-connected plot before the eight-tick repair deadline");
                    helper.runAfterDelay(25, this::verify);
                    scheduled = true;
                } finally {
                    if (!scheduled) cleanup();
                }
            }

            List<ServerSubLevel> children() {
                return container.getAllSubLevels().stream()
                    .filter(b -> b != parent && !existing.contains(b) && !b.isRemoved())
                    .filter(b -> level.getBlockState(b.getPlot().getCenterBlock()).is(Blocks.NETHERITE_BLOCK))
                    .filter(b -> b.logicalPose().position().distanceSquared(pad.getX() + .25, pad.getY() + 1.5, pad.getZ() + .5) < .25)
                    .toList();
            }

            int countBlocks(ServerSubLevel body) {
                var box = body.getPlot().getBoundingBox();
                int count = 0;
                for (var pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
                    if (!level.getBlockState(pos).isAir()) count++;
                }
                return count;
            }

            void verify() {
                try {
                    var children = children();
                    helper.assertTrue(children.size() == 1 && bothPlanksPresent()
                        && level.getBlockState(bridge).isAir() && level.getBlockState(foot).isAir() && countBlocks(parent) == 2,
                        "Queued repair did not leave just the two planks in the parent plot");
                    helper.assertTrue(countBlocks(children.getFirst()) == 1,
                        "Expected exactly one conserved netherite foot in its own plot");
                    helper.assertTrue(DamageBodies.worldCenter(parent, top).y < topY - .25,
                        "The unsupported planks stayed suspended after repair");
                } finally {
                    cleanup();
                }
                helper.succeed();
            }

            void cleanup() {
                TrueImpactMod.PHASE3A_BROKEN_SUBLEVELS.remove(parent);
                SublevelDamageAccumulator.removeEntry(key);
                for (var child : children()) container.removeSubLevel(child, SubLevelRemovalReason.REMOVED);
                if (!parent.isRemoved()) container.removeSubLevel(parent, SubLevelRemovalReason.REMOVED);
                level.setBlock(pad, saved, 2);
            }
        }
        level.setBlock(pad, Blocks.BEDROCK.defaultBlockState(), 2);
        helper.runAfterDelay(20, new Trial()::breakBridge);
    }

    @GameTest(batch = "ti_air_gap", templateNamespace = "sable", template = "physicstest.gravity")
    public static void airGapSplitsOnceWithoutLosingBlocks(GameTestHelper helper) {
        var level = helper.getLevel();
        var container = SubLevelContainer.getContainer(level);
        var existing = List.copyOf(container.getAllSubLevels());
        var parent = SableTestHelper.spawnSubLevel(container,
            SableTestHelper.absolutePosition(helper, new Vector3d(2.5, 7.5, 2.5)), blocks -> {
                for (int y : new int[]{0,1,2,4,5}) {
                    blocks.setBlock(new BlockPos(0,y,0), Blocks.STONE.defaultBlockState(),2);
                }
            });
        try {
            helper.assertTrue(FractureRepair.repair(level,parent,8) == 1, "Two islands stayed welded");
            helper.assertTrue(FractureRepair.repair(level,parent,8) == 0, "Duplicate split");
            int bodies = 0, blocks = 0;
            for (var raw : container.getAllSubLevels()) {
                if (existing.contains(raw) || raw.isRemoved()) continue;
                bodies++;
                var box = raw.getPlot().getBoundingBox();
                for (BlockPos pos : BlockPos.betweenClosed(box.minX(),box.minY(),box.minZ(),box.maxX(),box.maxY(),box.maxZ())) {
                    if (level.getBlockState(pos).is(Blocks.STONE)) blocks++;
                }
            }
            helper.assertTrue(bodies == 2 && blocks == 5, "Expected two bodies and five conserved blocks");
        } finally {
            for (var raw : List.copyOf(container.getAllSubLevels())) {
                if (!existing.contains(raw) && !raw.isRemoved()) container.removeSubLevel(raw,SubLevelRemovalReason.REMOVED);
            }
        }
        helper.succeed();
    }
}
