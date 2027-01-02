package io.github.omegau371.trueimpact.network;

import io.github.omegau371.trueimpact.client.DiagramPage;
import io.github.omegau371.trueimpact.sable.DiagramServer;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** One pull from an open diagram. Nothing on the server keeps a viewer subscribed. */
public record DiagramRequest(int diagramId, UUID body, int sequence, ResourceLocation dimension)
        implements CustomPacketPayload {
    public static final Type<DiagramRequest> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("true_impact", "diagram_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DiagramRequest> CODEC = StreamCodec.ofMember(
            DiagramRequest::write, in -> new DiagramRequest(in.readVarInt(), in.readUUID(),
                    in.readVarInt(), in.readResourceLocation()));

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1").optional();
        registrar.playToServer(TYPE, CODEC, (request, context) -> {
            if (context.player() instanceof ServerPlayer player) DiagramServer.request(player, request);
        });
        registrar.playToClient(DiagramSnapshot.TYPE, DiagramSnapshot.CODEC,
                (packet, context) -> DiagramPage.accept(packet));
    }

    private void write(RegistryFriendlyByteBuf out) {
        out.writeVarInt(diagramId);
        out.writeUUID(body);
        out.writeVarInt(sequence);
        out.writeResourceLocation(dimension);
    }

    @Override public Type<DiagramRequest> type() { return TYPE; }
}
