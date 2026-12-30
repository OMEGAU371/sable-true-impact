package io.github.omegau371.trueimpact.network;

import java.util.ArrayList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** Negotiated extension. Older peers continue to exchange the byte-identical fragments packet.
 * Three 12-bit masks select rotation, liquid and belt velocity, without a second message. */
public record MachineBurstPacket(BurstPacket batch) implements CustomPacketPayload {
    static final Type<MachineBurstPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("true_impact", "machine_fragments"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MachineBurstPacket> CODEC =
        StreamCodec.ofMember(MachineBurstPacket::write, MachineBurstPacket::read);

    @Override public Type<MachineBurstPacket> type() { return TYPE; }

    private void write(RegistryFriendlyByteBuf buf) {
        BurstPacket.CODEC.encode(buf, batch);
        int rotation = 0, liquid = 0, belt = 0;
        for (int i = 0; i < batch.bursts().size(); i++) {
            var m = batch.bursts().get(i).machine();
            if (m.wx() != 0 || m.wy() != 0 || m.wz() != 0) rotation |= 1 << i;
            if (m.fluid() != null) liquid |= 1 << i;
            if (m.belt().lengthSqr() > 0) belt |= 1 << i;
        }
        buf.writeShort(rotation).writeShort(liquid).writeShort(belt);
        for (int i = 0; i < batch.bursts().size(); i++) {
            var m = batch.bursts().get(i).machine();
            if ((rotation & (1 << i)) != 0) buf.writeFloat(m.wx()).writeFloat(m.wy()).writeFloat(m.wz());
            if ((liquid & (1 << i)) != 0) {
                buf.writeResourceLocation(m.fluid());
                buf.writeFloat(m.fx()).writeFloat(m.fy()).writeFloat(m.fz());
            }
            if ((belt & (1 << i)) != 0) {
                buf.writeFloat((float)m.belt().x).writeFloat((float)m.belt().y).writeFloat((float)m.belt().z);
            }
        }
    }

    private static MachineBurstPacket read(RegistryFriendlyByteBuf buf) {
        var packet = BurstPacket.CODEC.decode(buf);
        int rotation = buf.readUnsignedShort(), liquid = buf.readUnsignedShort(), belt = buf.readUnsignedShort();
        if (((rotation | liquid | belt) >>> packet.bursts().size()) != 0) throw new IllegalArgumentException("Invalid machine source");
        var list = new ArrayList<>(packet.bursts());
        for (int i = 0; i < list.size(); i++) {
            boolean spin = (rotation & (1 << i)) != 0;
            boolean wet = (liquid & (1 << i)) != 0;
            boolean moving = (belt & (1 << i)) != 0;
            if (!spin && !wet && !moving) continue;
            var effect = new MachineEffect(spin ? buf.readFloat() : 0, spin ? buf.readFloat() : 0, spin ? buf.readFloat() : 0,
                wet ? buf.readResourceLocation() : null, wet ? buf.readFloat() : 0, wet ? buf.readFloat() : 0, wet ? buf.readFloat() : 0,
                moving ? new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat()) : Vec3.ZERO);
            list.set(i, list.get(i).withMachine(effect));
        }
        return new MachineBurstPacket(new BurstPacket(packet.dimension(), list));
    }
}
