package io.github.omegau371.trueimpact.network;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.stress.SupportStress;
import io.github.omegau371.trueimpact.stress.SupportStress.Mode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

/** Plot-relative, positive-axis seams. Never send embedded chunk addresses, forces or world state. */
public record DiagramSnapshot(int diagramId, UUID body, int sequence, long tick, long geometry, String status,
        int blocks, int supports, int unsupported, double ratio, BlockPos peak, int critical,
        boolean damageAllowed, boolean protectedPeak, List<Face> faces) implements CustomPacketPayload {
    public static final Type<DiagramSnapshot> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("true_impact", "diagram_snapshot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DiagramSnapshot> CODEC =
            StreamCodec.ofMember(DiagramSnapshot::write, DiagramSnapshot::read);
    private static final MaterialClass[] MATERIALS = MaterialClass.values();
    private static final Mode[] MODES = Mode.values();
    private static final StreamCodec<RegistryFriendlyByteBuf, Block> BLOCK = ByteBufCodecs.registry(Registries.BLOCK);

    public record Face(BlockPos low, int axis, MaterialClass lowMaterial, MaterialClass highMaterial,
                       Mode mode, double ratio, double demandJ, double capacityJ, int glue, Block lowBlock, Block highBlock) {
        public Face {
            if (lowBlock == null || highBlock == null || axis < 0 || axis > 2 || glue < 0 || glue > 3
                    || !(ratio >= 0) || !Double.isFinite(ratio)
                    || !(demandJ >= 0) || !Double.isFinite(demandJ) || !(capacityJ > 0))
                throw new IllegalArgumentException("Invalid diagram joint");
            low = low.immutable();
        }

        public BlockPos high() {
            return axis == 0 ? low.east() : axis == 1 ? low.above() : low.south();
        }

        public boolean sameSeam(Face other) {
            return axis == other.axis && low.equals(other.low);
        }

        private void write(RegistryFriendlyByteBuf out) {
            out.writeBlockPos(low);
            out.writeByte(axis | glue << 2 | mode.ordinal() << 4);
            out.writeByte(lowMaterial.ordinal() | highMaterial.ordinal() << 4);
            // Preserve the solver's strict > 1 overload decision, including near-ties.
            out.writeDouble(ratio).writeDouble(demandJ).writeDouble(capacityJ);
            BLOCK.encode(out, lowBlock);
            BLOCK.encode(out, highBlock);
        }

        private static Face read(RegistryFriendlyByteBuf in) {
            BlockPos low = in.readBlockPos();
            int flags = in.readUnsignedByte(), materials = in.readUnsignedByte();
            int a = materials & 15, b = materials >>> 4, mode = flags >>> 4;
            if (a >= MATERIALS.length || b >= MATERIALS.length || mode >= MODES.length)
                throw new IllegalArgumentException("Invalid diagram joint type");
            return new Face(low, flags & 3, MATERIALS[a], MATERIALS[b], MODES[mode],
                    in.readDouble(), in.readDouble(), in.readDouble(), flags >>> 2 & 3, BLOCK.decode(in), BLOCK.decode(in));
        }
    }

    public DiagramSnapshot {
        checkCount(blocks, faces.size());
        if (supports < 0 || supports > blocks || unsupported < 0 || unsupported > blocks
                || critical < -1 || critical >= faces.size() || !Double.isFinite(ratio) || ratio < 0)
            throw new IllegalArgumentException("Invalid diagram summary");
        if (peak != null) peak = peak.immutable();
        faces = List.copyOf(faces);
    }

    private static void checkCount(int blocks, int count) {
        // At most three outgoing faces per occupied cell, at most 44 bytes each, < 529 KiB total.
        if (blocks < 0 || blocks > SupportStress.MAX_CELLS || count < 0 || count > 3 * blocks)
            throw new IllegalArgumentException("Invalid diagram size");
    }

    public boolean valid() {
        return status.equals("stable") || status.equals("overload") || status.equals("partial");
    }

    private void write(RegistryFriendlyByteBuf out) {
        out.writeVarInt(diagramId);
        out.writeUUID(body);
        out.writeVarInt(sequence);
        out.writeVarLong(tick);
        out.writeLong(geometry);
        out.writeUtf(status, 24);
        out.writeVarInt(blocks);
        out.writeVarInt(supports);
        out.writeVarInt(unsupported);
        out.writeDouble(ratio);
        out.writeBoolean(peak != null);
        if (peak != null) out.writeBlockPos(peak);
        out.writeVarInt(critical + 1);
        out.writeBoolean(damageAllowed).writeBoolean(protectedPeak);
        out.writeVarInt(faces.size());
        for (var face : faces) face.write(out);
    }

    private static DiagramSnapshot read(RegistryFriendlyByteBuf in) {
        int id = in.readVarInt();
        UUID body = in.readUUID();
        int sequence = in.readVarInt();
        long tick = in.readVarLong(), geometry = in.readLong();
        String status = in.readUtf(24);
        int blocks = in.readVarInt(), supports = in.readVarInt(), unsupported = in.readVarInt();
        double ratio = in.readDouble();
        BlockPos peak = in.readBoolean() ? in.readBlockPos() : null;
        int critical = in.readVarInt() - 1;
        boolean damage = in.readBoolean(), protectedPeak = in.readBoolean();
        int count = in.readVarInt();
        checkCount(blocks, count);
        var faces = new ArrayList<Face>(count);
        for (int i = 0; i < count; i++) faces.add(Face.read(in));
        return new DiagramSnapshot(id, body, sequence, tick, geometry, status, blocks, supports,
                unsupported, ratio, peak, critical, damage, protectedPeak, faces);
    }

    @Override public Type<DiagramSnapshot> type() { return TYPE; }
}
