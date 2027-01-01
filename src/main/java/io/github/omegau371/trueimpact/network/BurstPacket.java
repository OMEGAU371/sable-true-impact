package io.github.omegau371.trueimpact.network;

import io.github.omegau371.trueimpact.client.ImpactParticles;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** One bounded, optional clientbound message per viewer per server tick. */
public record BurstPacket(ResourceLocation dimension, List<ImpactBurst> bursts) implements CustomPacketPayload {
    static final int MAX = 12;
    static final Type<BurstPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("true_impact", "fragments"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BurstPacket> CODEC = StreamCodec.ofMember(BurstPacket::write, BurstPacket::read);

    public BurstPacket {
        if (bursts.size() > MAX) throw new IllegalArgumentException("Too many fragment sources");
        bursts = List.copyOf(bursts);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1").optional();
        registrar.playToClient(TYPE, CODEC, (packet, context) -> packet.emit(context.player().level().dimension().location()));
        registrar.playToClient(CollapsePacket.TYPE, CollapsePacket.CODEC, (packet, context) -> {
            if (packet.dimension().equals(context.player().level().dimension().location())) {
                ImpactParticles.emitBatch(packet.bursts());
            }
        });
        registrar.playToClient(GeometryBurstPacket.TYPE, GeometryBurstPacket.CODEC, (packet, context) ->
            packet.batch().emit(context.player().level().dimension().location()));
        registrar.playToClient(DeviceBurstPacket.TYPE, DeviceBurstPacket.CODEC, (packet, context) ->
            packet.batch().emit(context.player().level().dimension().location()));
        registrar.playToClient(MachineBurstPacket.TYPE, MachineBurstPacket.CODEC, (packet, context) ->
            packet.batch().emit(context.player().level().dimension().location()));
    }

    private void emit(ResourceLocation currentDimension) {
        if (currentDimension.equals(dimension)) ImpactParticles.emitBatch(bursts);
    }

    @Override public Type<BurstPacket> type() { return TYPE; }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeResourceLocation(dimension);
        buf.writeByte(bursts.size());
        for (ImpactBurst b : bursts) {
            buf.writeVarInt(Block.getId(b.state()));
            buf.writeDouble(b.x()).writeDouble(b.y()).writeDouble(b.z());
            buf.writeFloat(b.vx()).writeFloat(b.vy()).writeFloat(b.vz());
            buf.writeFloat(b.nx()).writeFloat(b.ny()).writeFloat(b.nz());
            buf.writeFloat(b.energy()).writeByte(b.flags());
        }
    }

    private static BurstPacket read(RegistryFriendlyByteBuf buf) {
        var dimension = buf.readResourceLocation();
        int count = buf.readUnsignedByte();
        if (count > MAX) throw new IllegalArgumentException("Too many fragment sources");
        var list = new ArrayList<ImpactBurst>(count);
        for (int i = 0; i < count; i++) {
            list.add(new ImpactBurst(Block.stateById(buf.readVarInt()), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readUnsignedByte()));
        }
        return new BurstPacket(dimension, list);
    }
}
