package io.github.omegau371.trueimpact.storage;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.zip.CRC32C;
import java.util.zip.CheckedOutputStream;

/** Format 1 is big-endian. CRC32C covers the header, key and every occupied cell. */
final class SectionCodec {
    static final int MAX_BYTES = 16 * 1024 * 1024;
    private static final int MAGIC = 0x54494453; // TIDS
    private static final int VERSION = 1;

    record Snapshot(SectionKey key, List<DamageCell> cells) {}

    private SectionCodec() {}

    // Dimension identifiers can contain slashes. Derive an opaque portable name
    // and verify the serialized key against that name on every read.
    static String name(SectionKey key) {
        try {
            var bytes = new ByteArrayOutputStream();
            writeKey(new DataOutputStream(bytes), key);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        } catch (IOException invalid) {
            throw new IllegalArgumentException(invalid);
        }
    }

    private static void writeKey(DataOutputStream out, SectionKey key) throws IOException {
        if (key.dimension().isBlank()) throw new IOException("Empty dimension");
        out.writeUTF(key.dimension());
        out.writeBoolean(key.body() != null);
        if (key.body() != null) {
            out.writeLong(key.body().getMostSignificantBits());
            out.writeLong(key.body().getLeastSignificantBits());
        }
        out.writeInt(key.x());
        out.writeInt(key.y());
        out.writeInt(key.z());
    }

    private static SectionKey readKey(DataInputStream in) throws IOException {
        var dimension = in.readUTF();
        int type = in.readUnsignedByte();
        if (dimension.isBlank() || type > 1) throw new IOException("Invalid section key");
        UUID body = type == 0 ? null : new UUID(in.readLong(), in.readLong());
        return new SectionKey(dimension, body, in.readInt(), in.readInt(), in.readInt());
    }

    static byte[] encode(SectionKey key, List<DamageCell> cells) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var crc = new CRC32C();
        var out = new DataOutputStream(new CheckedOutputStream(bytes, crc));
        out.writeInt(MAGIC);
        out.writeByte(VERSION);
        writeKey(out, key);
        if (cells.size() > 4096) throw new IOException("Too many cells");
        out.writeShort(cells.size());
        var seen = new BitSet();
        for (var cell : cells) {
            validate(cell, seen);
            out.writeShort(cell.offset());
            out.writeUTF(cell.blockId());
            out.writeUTF(cell.materialId());
            out.writeUTF(cell.materialClass());
            out.writeDouble(cell.energy());
            out.writeDouble(cell.threshold());
            out.writeLong(cell.tick());
            out.writeInt(cell.hits());
            out.writeDouble(cell.raw());
            out.writeDouble(cell.effective());
            if (bytes.size() > MAX_BYTES - Integer.BYTES) throw new IOException("Section too large");
        }
        out.writeInt((int) crc.getValue());
        return bytes.toByteArray();
    }

    static Snapshot decode(byte[] bytes, String expectedName) throws IOException {
        int length = bytes.length - Integer.BYTES;
        if (length < 0 || bytes.length > MAX_BYTES) throw new IOException("Invalid snapshot length");
        var crc = new CRC32C();
        crc.update(bytes, 0, length);
        if ((int) crc.getValue() != ByteBuffer.wrap(bytes).getInt(length)) throw new IOException("Checksum mismatch");
        var in = new DataInputStream(new ByteArrayInputStream(bytes, 0, length));
        if (in.readInt() != MAGIC || in.readUnsignedByte() != VERSION) throw new IOException("Unknown snapshot format");
        var key = readKey(in);
        if (!name(key).equals(expectedName)) throw new IOException("Section filename mismatch");
        int count = in.readUnsignedShort();
        if (count > 4096) throw new IOException("Too many cells");
        var cells = new ArrayList<DamageCell>(count);
        var seen = new BitSet();
        for (int i = 0; i < count; ++i) {
            var cell = new DamageCell(in.readShort(), in.readUTF(), in.readUTF(), in.readUTF(),
                    in.readDouble(), in.readDouble(), in.readLong(), in.readInt(), in.readDouble(), in.readDouble());
            validate(cell, seen);
            cells.add(cell);
        }
        if (in.available() != 0) throw new IOException("Unexpected trailing data");
        return new Snapshot(key, List.copyOf(cells));
    }

    private static void validate(DamageCell c, BitSet seen) throws IOException {
        if (c.offset() < 0 || c.offset() >= 4096 || seen.get(c.offset())
                || c.blockId().isBlank() || c.materialId().isBlank() || c.materialClass().isBlank()
                || !Double.isFinite(c.energy()) || c.energy() < 0
                || !Double.isFinite(c.threshold()) || c.threshold() <= 0
                || !Double.isFinite(c.raw()) || c.raw() < 0
                || !Double.isFinite(c.effective()) || c.effective() < 0 || c.hits() <= 0) {
            throw new IOException("Invalid or duplicate impact at offset " + c.offset());
        }
        seen.set(c.offset());
    }
}
