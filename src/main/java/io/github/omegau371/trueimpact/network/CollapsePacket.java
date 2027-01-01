package io.github.omegau371.trueimpact.network;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Optional near-field extension. Keep the existing codecs (including their 12-bit
 * machine masks) and allocate effects across all samples as one client batch. */
public record CollapsePacket(ResourceLocation dimension, List<ImpactBurst> bursts) implements CustomPacketPayload {
    private static final int GROUPS = 8;
    static final int MAX = GROUPS * BurstPacket.MAX;
    static final Type<CollapsePacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("true_impact", "collapse"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CollapsePacket> CODEC =
        StreamCodec.ofMember(CollapsePacket::write, CollapsePacket::read);

    public CollapsePacket {
        if (bursts.isEmpty() || bursts.size() > MAX) throw new IllegalArgumentException("Invalid collapse size");
        bursts = List.copyOf(bursts);
    }

    @Override public Type<CollapsePacket> type() { return TYPE; }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeByte(Math.ceilDiv(bursts.size(), BurstPacket.MAX));
        for (int i = 0; i < bursts.size(); i += BurstPacket.MAX) {
            int end = Math.min(bursts.size(), i + BurstPacket.MAX);
            GeometryBurstPacket.CODEC.encode(buf, new GeometryBurstPacket(new BurstPacket(dimension, bursts.subList(i, end))));
        }
    }

    private static CollapsePacket read(RegistryFriendlyByteBuf buf) {
        int count = buf.readUnsignedByte();
        if (count == 0 || count > GROUPS) throw new IllegalArgumentException("Invalid collapse group count");
        var points = new ArrayList<ImpactBurst>(count * BurstPacket.MAX);
        ResourceLocation dimension = null;
        for (int i = 0; i < count; i++) {
            var batch = GeometryBurstPacket.CODEC.decode(buf).batch();
            if (dimension != null && !dimension.equals(batch.dimension())) throw new IllegalArgumentException("Mixed dimensions");
            dimension = batch.dimension();
            points.addAll(batch.bursts());
        }
        return new CollapsePacket(dimension, points);
    }
}
