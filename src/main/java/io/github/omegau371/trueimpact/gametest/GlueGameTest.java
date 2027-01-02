package io.github.omegau371.trueimpact.gametest;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelSerializer;
import io.github.omegau371.trueimpact.glue.GlueContact;
import io.github.omegau371.trueimpact.glue.GlueRule;
import io.github.omegau371.trueimpact.network.ImpactBreak;
import io.github.omegau371.trueimpact.sable.DamageBodies;
import io.github.omegau371.trueimpact.storage.GlueStore;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("true_impact")
@PrefixGameTestTemplate(false)
public final class GlueGameTest {
    @GameTest(batch = "ti_glue_edges", templateNamespace = "sable", template = "physicstest.gravity")
    public static void onlyLiveContactsProtectBothEnds(GameTestHelper helper) {
        var level = helper.getLevel();
        var a = helper.absolutePos(new BlockPos(1, 3, 2));
        var b = a.east();
        var c = b.east();
        var slab = Blocks.OAK_SLAB.defaultBlockState();
        level.setBlock(a, slab, 2);
        level.setBlock(b, slab.setValue(SlabBlock.TYPE, SlabType.TOP), 2);
        level.setBlock(c, Blocks.STONE.defaultBlockState(), 2);
        helper.assertTrue(!GlueContact.touches(level, a, Direction.EAST), "Offset slabs shared a false joint");
        level.setBlock(b, slab, 2);
        helper.assertTrue(GlueContact.touches(level, b, Direction.WEST)
                && GlueContact.touches(level, b, Direction.EAST), "Missing half face");
        helper.assertTrue(GlueStore.set(level, a, Direction.EAST, 3)
                && GlueStore.set(level, c, Direction.WEST, 3), "Could not protect two adjacent joints");
        helper.assertTrue(GlueStore.get(level, b, Direction.WEST) == 3
                && !GlueStore.set(level, b, Direction.WEST, 3), "Duplicate reverse joint");
        helper.assertTrue(!ImpactBreak.destroy(level, b, slab, Vec3.atCenterOf(b), null, 0, -1, 0, 1e6, 0)
                && level.getBlockState(b) == slab, "Creative end was destroyed");
        GlueStore.set(level, a, Direction.EAST, 0);
        helper.assertTrue(!GlueStore.protectedAt(level, a) && GlueStore.protectedAt(level, b)
                && GlueStore.protectedAt(level, c), "Removing one joint changed the other");
        level.setBlock(c, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(c, Blocks.STONE.defaultBlockState(), 2);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(!GlueStore.protectedAt(level, b) && GlueStore.get(level, c, Direction.WEST) == 0,
                    "A replacement block inherited an old joint");
            helper.succeed();
        });
    }

    @GameTest(batch = "ti_glue_move", templateNamespace = "sable", template = "physicstest.gravity")
    public static void assemblySplitAndReloadPreserveInternalJointsOnly(GameTestHelper helper) {
        var level = helper.getLevel();
        var container = SubLevelContainer.getContainer(level);
        var base = helper.absolutePos(new BlockPos(2, 7, 2));
        var column = List.of(base, base.above(), base.above(2), base.above(3));
        var rule = new GlueRule(false, 2500, GlueRule.SHEAR | GlueRule.DETACH);
        for (var p : column) level.setBlock(p, Blocks.OAK_PLANKS.defaultBlockState(), 2);
        GlueStore.set(level, base, Direction.UP, 1);
        GlueStore.set(level, base.above(), Direction.UP, 2);
        GlueStore.set(level, base.above(3), Direction.DOWN, 3, rule);
        var parent = SubLevelAssemblyHelper.assembleBlocks(level, base, column, BoundingBox3i.from(column));
        helper.runAfterDelay(2, () -> {
            try {
                helper.assertTrue(GlueStore.getLocal(parent, 0, 0, 0, 1) == 1
                        && GlueStore.getLocal(parent, 0, 1, 0, 1) == 2
                        && GlueStore.get(level, base, Direction.UP) == 0, "Assembly lost or copied a seam");
                var middle = DamageBodies.plotPos(parent, 0, 1, 0);
                helper.assertTrue(GlueStore.rule(level, middle.above(), Direction.UP).equals(rule)
                        && GlueStore.rule(level, base.above(2), Direction.UP).equals(GlueRule.DEFAULT),
                        "The rule did not follow the assembled seam");
                var upper = List.of(middle.above(), middle, middle.above(2));
                var child = SubLevelAssemblyHelper.assembleBlocks(level, upper.getFirst(), upper, BoundingBox3i.from(upper));
                var uuid = DamageBodies.id(child);
                try {
                    helper.assertTrue(!GlueStore.any(parent) && !GlueStore.anyCreative(parent)
                            && GlueStore.getLocal(child, 0, -1, 0, 1) == 2
                            && GlueStore.rule(level, DamageBodies.plotPos(child, 0, 1, 0), Direction.DOWN).equals(rule),
                            "Split bridged the gap or lost the internal joint");
                    var data = SubLevelSerializer.toData(child, List.of());
                    container.removeSubLevel(child, SubLevelRemovalReason.UNLOADED);
                    var reloaded = SubLevelSerializer.fullyLoad(level, data);
                    helper.assertTrue(reloaded != null && uuid.equals(DamageBodies.id(reloaded))
                            && GlueStore.getLocal(reloaded, 0, -1, 0, 1) == 2
                            && GlueStore.protectedLocal(reloaded, 0, 1, 0, GlueRule.SHEAR, 2500)
                            && !GlueStore.protectedLocal(reloaded, 0, 0, 0, GlueRule.SHEAR, 2501)
                            && !GlueStore.protectedLocal(reloaded, 0, 0, 0, GlueRule.DIRECT, 100)
                            && GlueStore.protectedLocal(reloaded, 0, 0, 0, GlueRule.DETACH, 0),
                            "Reload lost the joint or its protection settings");
                } finally {
                    var live = DamageBodies.byId(level, uuid);
                    if (live != null) container.removeSubLevel(live, SubLevelRemovalReason.REMOVED);
                }
            } finally {
                if (!parent.isRemoved()) container.removeSubLevel(parent, SubLevelRemovalReason.REMOVED);
            }
            helper.succeed();
        });
    }

    @GameTest(batch = "ti_glue_turn", templateNamespace = "sable", template = "physicstest.gravity")
    public static void rotatedJointChangesAxisAndKeepsItsCoating(GameTestHelper helper) {
        var level = helper.getLevel();
        var from = helper.absolutePos(new BlockPos(2, 4, 2));
        var to = from.above(2);
        for (var pos : List.of(from, from.east(), to, to.north())) {
            level.setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), 2);
        }
        GlueStore.set(level, from.east(), Direction.WEST, 2);
        var pair = GlueStore.capture(level, List.of(from, from.east()));
        helper.assertTrue(pair.size() == 1 && GlueStore.capture(level, List.of(from)).isEmpty(),
                "A one-ended move retained a coating");
        level.removeBlock(from, false);
        GlueStore.restore(level, pair, pos -> to.north(pos.getX() - from.getX()));
        helper.assertTrue(GlueStore.get(level, to.north(), Direction.SOUTH) == 2
                && GlueStore.get(level, to, Direction.NORTH) == 2
                && GlueStore.get(level, to, Direction.EAST) == 0
                && GlueStore.get(level, from, Direction.EAST) == 0, "Rotated face has the wrong axis");
        var rule = new GlueRule(true, 0, GlueRule.SHOCK | GlueRule.WEIGHT);
        GlueStore.set(level, to, Direction.NORTH, 3, rule);
        var reverse = GlueStore.capture(level, List.of(to, to.north()));
        level.removeBlock(to, false);
        level.setBlock(from, Blocks.OAK_PLANKS.defaultBlockState(), 2);
        GlueStore.restore(level, reverse, pos -> from.east(to.getZ() - pos.getZ()));
        helper.assertTrue(GlueStore.get(level, from, Direction.EAST) == 3
                && GlueStore.rule(level, from.east(), Direction.WEST).equals(rule)
                && GlueStore.rule(level, to, Direction.NORTH).equals(GlueRule.DEFAULT)
                && GlueStore.protectedAt(level, from, GlueRule.SHOCK, 1e12)
                && !GlueStore.protectedAt(level, from, GlueRule.DIRECT, 1), "Rotation lost the custom rule");
        GlueStore.set(level, from, Direction.EAST, 0);
        helper.succeed();
    }
}
