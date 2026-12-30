package io.github.omegau371.trueimpact.network;

import java.util.ArrayList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** Sparse state extension over the 0.5.33 machine codec. A player still receives one batch per tick. */
public record DeviceBurstPacket(BurstPacket batch) implements CustomPacketPayload {
    static final Type<DeviceBurstPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("true_impact", "device_fragments"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DeviceBurstPacket> CODEC =
        StreamCodec.ofMember(DeviceBurstPacket::write, DeviceBurstPacket::read);

    @Override public Type<DeviceBurstPacket> type() { return TYPE; }

    private void write(RegistryFriendlyByteBuf buf) {
        MachineBurstPacket.CODEC.encode(buf, new MachineBurstPacket(batch));
        int mask = 0;
        for (int i = 0; i < batch.bursts().size(); i++) {
            if (batch.bursts().get(i).machine().hasDevice()) mask |= 1 << i;
        }
        buf.writeShort(mask);
        for (int i = 0; i < batch.bursts().size(); i++) {
            if ((mask & (1 << i)) == 0) continue;
            var m = batch.bursts().get(i).machine();
            var dir = m.direction();
            boolean directed = dir.lengthSqr() > 0;
            buf.writeVarInt((m.device() << 1) | (directed ? 1 : 0));
            if (directed) buf.writeFloat((float)dir.x).writeFloat((float)dir.y).writeFloat((float)dir.z);
        }
    }

    private static DeviceBurstPacket read(RegistryFriendlyByteBuf buf) {
        var base = MachineBurstPacket.CODEC.decode(buf).batch();
        int mask = buf.readUnsignedShort();
        if ((mask >>> base.bursts().size()) != 0) throw new IllegalArgumentException("Invalid device source");
        var items = new ArrayList<>(base.bursts());
        for (int i = 0; i < items.size(); i++) {
            if ((mask & (1 << i)) == 0) continue;
            int word = buf.readVarInt();
            if ((word >>> 12) != 0) throw new IllegalArgumentException("Invalid device state");
            var dir = (word & 1) == 0 ? Vec3.ZERO : new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat());
            var item = items.get(i);
            items.set(i, item.withMachine(item.machine().withDevice(word >>> 1, dir)));
        }
        return new DeviceBurstPacket(new BurstPacket(base.dimension(), items));
    }
}
