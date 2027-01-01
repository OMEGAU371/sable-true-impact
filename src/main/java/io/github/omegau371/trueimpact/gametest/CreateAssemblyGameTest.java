package io.github.omegau371.trueimpact.gametest;

import java.util.List;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.neoforge.gametest.SableTestHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

@GameTestHolder("true_impact")
@PrefixGameTestTemplate(false)
public final class CreateAssemblyGameTest {
    @GameTest(batch = "ti_create_assembly", templateNamespace = "sable", template = "physicstest.gravity")
    public static void itemDrainPreservesContents(GameTestHelper helper) {
        probe(helper, "item_drain");
    }

    @GameTest(batch = "ti_create_assembly", templateNamespace = "sable", template = "physicstest.gravity")
    public static void millstonePreservesAllSlots(GameTestHelper helper) {
        probe(helper, "millstone");
    }

    static void probe(GameTestHelper helper, String path) {
        var level = helper.getLevel();
        if (!net.neoforged.fml.ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("create:" + path)).orElseThrow();
        var pos = helper.absolutePos(new BlockPos(2, 3, 2));
        var below = pos.below();
        level.setBlock(below, Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(pos, block.defaultBlockState(), 2);
        var origin = level.getBlockEntity(pos);
        // Create exposes the drain inventory on horizontal faces only.
        var face = path.equals("item_drain") ? Direction.NORTH : Direction.UP;
        var inv = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, face);
        if (inv == null) helper.fail("No inventory for " + path);
        if (path.equals("millstone")) {
            // Exercise both input and output. clearContent() only clears the input.
            var mod = (IItemHandlerModifiable)inv;
            for (int slot=0;slot<mod.getSlots();slot++) {
                mod.setStackInSlot(slot, new ItemStack(slot==0?Items.WHEAT:Items.SUGAR, 7+slot));
            }
        } else {
            var remainder = inv.insertItem(0, new ItemStack(Items.WHEAT, 17), false);
            if (!remainder.isEmpty()) helper.fail("Drain rejected input " + remainder);
        }
        ItemStack[] before = new ItemStack[inv.getSlots()];
        int input=0;
        for (int i = 0; i < before.length; i++) {
            before[i] = inv.getStackInSlot(i).copy();
            input += before[i].getCount();
        }
        if(input <= 7) helper.fail("Insufficient initial stock in " + path);
        final int countBefore=input;
        // Sable may reuse a just-removed plot in the same tick while the
        // previous Create block entity is still visible at its centre.
        helper.runAfterDelay(path.equals("millstone") ? 3 : 1, () -> {
            var body = SubLevelAssemblyHelper.assembleBlocks(level, pos, List.of(pos,below), new BoundingBox3i(
                below.getX(), below.getY(), below.getZ(), pos.getX()+1, pos.getY()+1, pos.getZ()+1));
            try {
                boolean cleaned = origin != null && origin.isRemoved() && level.getBlockEntity(pos)==null && level.getBlockState(pos).isAir();
                var dest = body.getPlot().getCenterBlock();
                var moved = level.getCapability(Capabilities.ItemHandler.BLOCK, dest, face);
                if (moved == null || moved.getSlots() != before.length) {
                    helper.fail("Missing slots " + path + " expected=" + before.length +
                            " got=" + (moved == null ? "none" : moved.getSlots()) +
                            " at=" + dest + " state=" + level.getBlockState(dest));
                }
                int total=0;
                for (int i = 0; i < before.length; i++) {
                    var got = moved.getStackInSlot(i);
                    if (!ItemStack.matches(before[i], got)) helper.fail("inventory changed: " + path + " slot=" + i + " expected=" + before[i] + " got=" + got);
                    total+=got.getCount();
                }
                int dropped=level.getEntitiesOfClass(ItemEntity.class, helper.getBounds()).stream().mapToInt(e->e.getItem().getCount()).sum();
                System.out.printf("[TI-ASSEMBLY] %s initial=%d moved=%d dropped=%d slots=%d sourceRemoved=%b%n", path, countBefore, total, dropped, before.length, cleaned);
                if (!cleaned || dropped!=0 || countBefore!=total) helper.fail("Transfer not lossless: "+path);
                helper.succeed();
            } finally {
                SableTestHelper.removeSubLevel(SubLevelContainer.getContainer(level), body);
            }
        });
    }
}
