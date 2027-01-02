package io.github.omegau371.trueimpact.glue;

import io.github.omegau371.trueimpact.client.GlueOverlay;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** A bounded, display-only snapshot. Actions use the normal server item-use path. */
public record GlueView(ResourceLocation dimension, int tube, BlockPos anchor, boolean replace, int aimed,
                       String status, int added, int replaced, int skipped, int cost,
                       List<Mark> marks) implements CustomPacketPayload {
    static final int NEARBY = 192;
    private static final int LIMIT = NEARBY + 1536; // Accept legacy snapshots. New boxes only need totals.
    static final Type<GlueView> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("true_impact", "glue_view"));
    private static final StreamCodec<RegistryFriendlyByteBuf, GlueView> CODEC =
            StreamCodec.ofMember(GlueView::write, GlueView::read);

    public record Mark(BlockPos pos, Direction face, int kind, boolean pending) {}

    // The signed aim byte normally identifies a hovered seam. While selecting,
    // legacy clients treat all negative values as "no seam" and send -1.
    static int encodeFace(Direction face) {
        return face == null ? -1 : -2 - face.get3DDataValue();
    }

    public Direction anchorFace() {
        return anchor != null && aimed >= -7 && aimed <= -2 ? Direction.from3DDataValue(-2 - aimed) : null;
    }

    public static boolean fits(int tube, BlockPos start, BlockPos end) {
        return GluePlan.fits(tube, Math.abs((long) start.getX() - end.getX()) + 1,
                Math.abs((long) start.getY() - end.getY()) + 1, Math.abs((long) start.getZ() - end.getZ()) + 1);
    }

    public static boolean batched(BlockPos start, BlockPos end) {
        long budget = GluePlan.BATCH / (Math.abs((long) start.getX() - end.getX()) + 1);
        budget /= Math.abs((long) start.getY() - end.getY()) + 1;
        return Math.abs((long) start.getZ() - end.getZ()) + 1 > budget;
    }

    public GlueView {
        if (marks.size() > LIMIT) throw new IllegalArgumentException("Too many glue seams");
        marks = List.copyOf(marks);
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(TYPE, CODEC, (view, ctx) -> {
            if (view.dimension.equals(ctx.player().level().dimension().location())) GlueOverlay.accept(view);
        });
    }

    @Override public Type<GlueView> type() { return TYPE; }

    private void write(RegistryFriendlyByteBuf out) {
        out.writeResourceLocation(dimension);
        out.writeByte(tube);
        out.writeNullable(anchor, (buf, pos) -> buf.writeBlockPos(pos));
        out.writeBoolean(replace).writeByte(aimed);
        out.writeUtf(status, 16);
        out.writeVarInt(added).writeVarInt(replaced).writeVarInt(skipped).writeVarInt(cost);
        out.writeVarInt(marks.size());
        for (var m : marks) {
            out.writeBlockPos(m.pos);
            out.writeByte(m.face.get3DDataValue() | m.kind << 3 | (m.pending ? 32 : 0));
        }
    }

    private static GlueView read(RegistryFriendlyByteBuf in) {
        var dimension = in.readResourceLocation();
        int tube = in.readByte();
        var anchor = in.readNullable(buf -> buf.readBlockPos());
        boolean replace = in.readBoolean();
        int aimed = in.readByte();
        String status = in.readUtf(16);
        int added = in.readVarInt(), replaced = in.readVarInt(), skipped = in.readVarInt(), cost = in.readVarInt();
        int size = in.readVarInt();
        if (size < 0 || size > LIMIT) throw new IllegalArgumentException("Invalid glue seam count");
        var marks = new ArrayList<Mark>(size);
        for (int i = 0; i < size; i++) {
            BlockPos pos = in.readBlockPos();
            int bits = in.readUnsignedByte();
            marks.add(new Mark(pos, Direction.from3DDataValue(bits & 7), (bits >> 3) & 3, (bits & 32) != 0));
        }
        return new GlueView(dimension, tube, anchor, replace, aimed, status, added, replaced, skipped, cost, marks);
    }
}
