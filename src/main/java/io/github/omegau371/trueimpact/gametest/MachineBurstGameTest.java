package io.github.omegau371.trueimpact.gametest;

import io.github.omegau371.trueimpact.network.*;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("true_impact")
@PrefixGameTestTemplate(false)
public final class MachineBurstGameTest {
    @GameTest(batch = "ti_MachineBurstGameTest", templateNamespace = "sable", template = "physicstest.gravity")
    public static void mixedSources(GameTestHelper helper) {
        var world = helper.getLevel();
        var water = ResourceLocation.withDefaultNamespace("water");
        var local = new CreateBreakState(-60, Direction.Axis.X, Direction.SOUTH, water);
        var rotated = MachineEffect.world(local, new Vec3(0, 0, 0.25), v -> new Vec3(v.z, v.y, -v.x));
        helper.assertTrue(Math.abs(rotated.wz() - Math.PI / 10) < 1e-6 && rotated.fx() == 1 && rotated.belt().x == 0.25,
            "Plot rotation must apply once to the signed shaft, flow and belt vectors");
        var items = new ArrayList<ImpactBurst>();
        for (int i = 0; i < 12; i++) {
            var machine = switch (i) {
                case 0 -> new MachineEffect(0, -1, 0, null, 0, 0, 0, Vec3.ZERO);
                case 3 -> new MachineEffect(0, 0, 0, water, 0, 0, 0, Vec3.ZERO);
                case 8 -> new MachineEffect(0, 0, 0, null, 0, 0, 0, new Vec3(-0.25, 0.25, 0));
                case 11 -> rotated;
                default -> MachineEffect.NONE;
            };
            items.add(new ImpactBurst(Blocks.STONE.defaultBlockState(), 21_000_000.5 + i, 65, -4.5,
                4, 0, 0, 0, 1, 0, 500, ImpactBurst.BREAK | ImpactBurst.MOVING, machine));
        }
        var batch = new BurstPacket(world.dimension().location(), items);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), world.registryAccess());
        try {
            MachineBurstPacket.CODEC.encode(buffer, new MachineBurstPacket(batch));
            helper.assertTrue(MachineBurstPacket.CODEC.decode(buffer).batch().equals(batch) && !buffer.isReadable(),
                "Machine metadata crossed source boundaries or left unread bytes");
            buffer.clear();
            var devices = new ArrayList<>(items);
            for (int i : new int[]{0, 3, 11}) {
                var b = items.get(i);
                var m = b.machine().withDevice(i == 11 ? 2047 : (1 << i), i == 0 ? Vec3.ZERO : new Vec3(-1, 0, 0));
                devices.set(i, new ImpactBurst(b.state(), b.x(), b.y(), b.z(), b.vx(), b.vy(), b.vz(),
                    b.nx(), b.ny(), b.nz(), b.energy(), b.flags(), m));
            }
            var updated = new DeviceBurstPacket(new BurstPacket(batch.dimension(), devices));
            DeviceBurstPacket.CODEC.encode(buffer, updated);
            helper.assertTrue(DeviceBurstPacket.CODEC.decode(buffer).equals(updated) && !buffer.isReadable(),
                "State and world directions must follow the correct device");
            buffer.clear();
            MachineBurstPacket.CODEC.encode(buffer, new MachineBurstPacket(updated.batch()));
            helper.assertTrue(MachineBurstPacket.CODEC.decode(buffer).batch().equals(batch) && !buffer.isReadable(),
                "The 0.5.33 machine channel keeps the prior wire format");
            buffer.clear();
            BurstPacket.CODEC.encode(buffer, batch);
            var legacy = BurstPacket.CODEC.decode(buffer);
            helper.assertTrue(!buffer.isReadable() && legacy.bursts().size() == items.size()
                && legacy.bursts().stream().allMatch(b -> b.machine() == MachineEffect.NONE),
                "Legacy packet must end before optional motion and contents");
            buffer.clear();
            devices.set(0, devices.get(0).withPose(new FragmentPose(Blocks.OAK_FENCE.defaultBlockState(),
                new Vec3(0, 1, 0), new Vec3(-1, 0, 0))));
            devices.set(11, devices.get(11).withPose(new FragmentPose(null, new Vec3(0, 0, -1), new Vec3(0, 1, 0))));
            var geometry = new GeometryBurstPacket(new BurstPacket(batch.dimension(), devices));
            GeometryBurstPacket.CODEC.encode(buffer, geometry);
            helper.assertTrue(GeometryBurstPacket.CODEC.decode(buffer).equals(geometry) && !buffer.isReadable(),
                "Shape and local axes must survive alongside rotation, signal and liquid data");
            // Cross both a partial last group and the full near-field limit.
            var points = new ArrayList<ImpactBurst>();
            for (int i = 0; i < 8; i++) points.addAll(devices);
            for (int size : new int[]{13, 95, 96}) {
                buffer.clear();
                var collapse = new CollapsePacket(batch.dimension(), points.subList(0, size));
                CollapsePacket.CODEC.encode(buffer, collapse);
                helper.assertTrue(CollapsePacket.CODEC.decode(buffer).equals(collapse) && !buffer.isReadable(),
                    "Collapse packet lost a group boundary at " + size + " points");
            }
        } finally {
            buffer.release();
        }
        helper.succeed();
    }
}
