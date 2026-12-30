package io.github.omegau371.trueimpact.network;

import java.util.ArrayList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** Optional sparse extension. Meshes, occupied cells and individual particle positions stay client-side. */
public record GeometryBurstPacket(BurstPacket batch) implements CustomPacketPayload {
    static final Type<GeometryBurstPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("true_impact", "fragment_geometry"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GeometryBurstPacket> CODEC =
        StreamCodec.ofMember(GeometryBurstPacket::write, GeometryBurstPacket::read);

    @Override public Type<GeometryBurstPacket> type() { return TYPE; }

    private void write(RegistryFriendlyByteBuf buf) {
        DeviceBurstPacket.CODEC.encode(buf, new DeviceBurstPacket(batch));
        int mask = 0;
        for (int i = 0; i < batch.bursts().size(); i++) {
            if (batch.bursts().get(i).pose() != FragmentPose.IDENTITY) mask |= 1 << i;
        }
        buf.writeShort(mask);
        for (var burst : batch.bursts()) {
            var pose = burst.pose();
            if (pose == FragmentPose.IDENTITY) continue;
            buf.writeVarInt(pose.shape() == null ? 0 : 1 + Block.getId(pose.shape()));
            axis(buf, pose.right());
            axis(buf, pose.up());
        }
    }

    private static void axis(RegistryFriendlyByteBuf buf, Vec3 v) {
        buf.writeShort((int)Math.round(32767 * v.x)).writeShort((int)Math.round(32767 * v.y)).writeShort((int)Math.round(32767 * v.z));
    }

    private static Vec3 axis(RegistryFriendlyByteBuf buf) {
        return new Vec3(buf.readShort() / 32767.0, buf.readShort() / 32767.0, buf.readShort() / 32767.0);
    }

    private static GeometryBurstPacket read(RegistryFriendlyByteBuf buf) {
        var packet = DeviceBurstPacket.CODEC.decode(buf).batch();
        int mask = buf.readUnsignedShort();
        if ((mask >>> packet.bursts().size()) != 0) throw new IllegalArgumentException("Invalid geometry source");
        var list = new ArrayList<>(packet.bursts());
        for (int i = 0; i < list.size(); i++) {
            if ((mask & (1 << i)) == 0) continue;
            int id = buf.readVarInt();
            if (id < 0) throw new IllegalArgumentException("Invalid shape state");
            var pose = new FragmentPose(id == 0 ? null : Block.stateById(id - 1), axis(buf), axis(buf));
            if (!pose.valid()) throw new IllegalArgumentException("Invalid fragment pose");
            list.set(i, list.get(i).withPose(pose));
        }
        return new GeometryBurstPacket(new BurstPacket(packet.dimension(), list));
    }
}
