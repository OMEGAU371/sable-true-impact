package io.github.omegau371.trueimpact.gametest;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.neoforge.gametest.SableTestHelper;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import io.github.omegau371.trueimpact.TrueImpactMod;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.damage.SublevelDamageAccumulator;
import io.github.omegau371.trueimpact.sable.DamageBodies;
import io.github.omegau371.trueimpact.sable.FractureRepair;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3d;

@GameTestHolder("true_impact")
@PrefixGameTestTemplate(false)
public final class FailurePriorityGameTest {
    @GameTest(batch = "ti_failure_priority", templateNamespace = "sable", template = "physicstest.gravity")
    public static void separatesTimberOnceAndConsumesOnlyTheCriticalHit(GameTestHelper helper) {
        var level = helper.getLevel();
        var dimension = level.dimension().location().toString();
        var container = SubLevelContainer.getContainer(level);
        var existing = List.copyOf(container.getAllSubLevels());
        var oak = Blocks.OAK_PLANKS.defaultBlockState();
        var glass = Blocks.GLASS.defaultBlockState();
        var parent = SableTestHelper.spawnSubLevel(container,
            SableTestHelper.absolutePosition(helper, new Vector3d(2.5, 6.5, 2.5)), blocks -> {
                blocks.setBlock(BlockPos.ZERO, Blocks.STONE.defaultBlockState(), 2);
                blocks.setBlock(BlockPos.ZERO.east(), glass, 2);
                for (int y = 1; y <= 3; y++) blocks.setBlock(BlockPos.ZERO.above(y), oak, 2);
            });
        var plot = parent.getPlot();
        var base = plot.getCenterBlock();
        int id = parent.getRuntimeId();
        boolean priority = ImpactRuntimeConfig.PREFER_FRACTURE;
        int halfLife = ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS;

        class Trial {
            ServerSubLevel beam, joint;

            void split() {
                boolean scheduled = false;
                try {
                    var failed = new LinkedHashMap<BlockPos, BlockState>();
                    failed.put(base.above(2), oak);
                    failed.put(base.above(3), oak);
                    failed.put(base.east(), glass);
                    failed.put(base, oak); // stale snapshot, now stone
                    ImpactRuntimeConfig.PREFER_FRACTURE = false;
                    helper.assertTrue(FractureRepair.separate(level, parent, failed, null) == 0,
                        "Shatter mode created an intact child");
                    ImpactRuntimeConfig.PREFER_FRACTURE = true;
                    ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS = 0;
                    hit(3, 4);
                    var top = DamageBodies.worldCenter(parent, base.above(3));
                    var before = new Pose3d(parent.logicalPose());
                    helper.assertTrue(FractureRepair.separate(level, parent, failed, null) == 2,
                        "Only the connected planks should separate");
                    beam = child(null);
                    checkSplitFrame(beam, before);
                    helper.assertTrue(top.distanceToSqr(DamageBodies.worldCenter(beam, DamageBodies.plotPos(beam, 0, 1, 0))) < 1e-10,
                        "Beam shifted during separation");
                    helper.assertTrue(FractureRepair.separate(level, parent, failed, null) == 0,
                        "Replayed snapshot separated the same planks twice");

                    var snap = hit(1, 10);
                    var beforeJoint = new Pose3d(parent.logicalPose());
                    helper.assertTrue(TrueImpactMod.finishCellDamage(level, parent, plot, plot.getEmbeddedLevelAccessor(),
                        oak, 10, snap, null), "Critical joint failed to release");
                    joint = child(beam);
                    checkSplitFrame(joint, beforeJoint);
                    helper.assertTrue(FractureRepair.separateCell(level, joint, DamageBodies.plotPos(joint, 0, 0, 0), oak, null) == null,
                        "Single remaining cell replaced itself with a new body");
                    helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(base).inflate(4),
                        item -> item.getItem().is(Blocks.OAK_PLANKS.asItem())).isEmpty(), "Moved planks also dropped as items");
                    helper.runAfterDelay(2, this::verify);
                    scheduled = true;
                } finally {
                    ImpactRuntimeConfig.PREFER_FRACTURE = priority;
                    if (!scheduled) cleanup();
                }
            }

            void checkSplitFrame(ServerSubLevel part, Pose3d before) {
                // Reconstruct the first client position from the parent's pre-split snapshot.
                // This data is transient and is cleared at the next tracking update.
                var frame = part.getSplitFromPose();
                helper.assertTrue(parent.getUniqueId().equals(part.getSplitFromSubLevel()) && frame != null,
                    "Split history lost the parent");
                var world = before.transformPosition(new Vector3d(frame.position()));
                helper.assertTrue(world.distanceSquared(part.logicalPose().position()) < 1e-10,
                    "Split history misplaced a child on the client");
                helper.assertTrue(frame.rotationPoint().distanceSquared(part.logicalPose().rotationPoint()) < 1e-10,
                    "Split history used the wrong rotation pivot");
            }

            ServerSubLevel child(ServerSubLevel skip) {
                var children = container.getAllSubLevels().stream()
                    .filter(b -> b != parent && b != skip && !existing.contains(b) && !b.isRemoved()).toList();
                helper.assertTrue(children.size() == 1, "Expected exactly one new body per separation");
                return children.getFirst();
            }

            SublevelDamageAccumulator.Snapshot hit(int y, double joules) {
                return SublevelDamageAccumulator.accumulate(dimension, id, 0, y, 0, MaterialClass.WOOD,
                    joules, 10, level.getGameTime(), "minecraft:oak_planks");
            }

            SublevelDamageAccumulator.Snapshot damage(ServerSubLevel body, int y) {
                return SublevelDamageAccumulator.getSnapshot(dimension, body.getRuntimeId(), 0, y, 0, MaterialClass.WOOD);
            }

            void verify() {
                try {
                    helper.assertTrue(level.getBlockState(base).is(Blocks.STONE) && level.getBlockState(base.east()) == glass,
                        "Stale or brittle candidate was moved");
                    for (int y = 1; y <= 3; y++) {
                        helper.assertTrue(level.getBlockState(base.above(y)).isAir() && damage(parent, y) == null,
                            "Original plot kept a moved cell or its damage");
                    }
                    helper.assertTrue(DamageBodies.state(beam, DamageBodies.plotPos(beam, 0, 0, 0)) == oak
                            && DamageBodies.state(beam, DamageBodies.plotPos(beam, 0, 1, 0)) == oak
                            && DamageBodies.state(joint, DamageBodies.plotPos(joint, 0, 0, 0)) == oak,
                        "Missing timber after Sable connectivity update");
                    var retained = damage(beam, 1);
                    helper.assertTrue(retained != null && retained.accumulatedJ() == 4 && retained.hitCount() == 1,
                        "Prior hit should move exactly once with the beam");
                    helper.assertTrue(damage(joint, 0) == null, "Spent critical hit followed the detached joint");
                } finally {
                    cleanup();
                }
                helper.succeed();
            }

            void cleanup() {
                ImpactRuntimeConfig.SUBLEVEL_DAMAGE_HALF_LIFE_TICKS = halfLife;
                for (var body : List.copyOf(container.getAllSubLevels())) {
                    if (!existing.contains(body) && !body.isRemoved()) container.removeSubLevel(body, SubLevelRemovalReason.REMOVED);
                }
            }
        }
        helper.runAfterDelay(2, new Trial()::split);
    }
}
