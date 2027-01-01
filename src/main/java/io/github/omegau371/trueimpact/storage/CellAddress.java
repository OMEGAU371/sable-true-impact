package io.github.omegau371.trueimpact.storage;

import java.util.UUID;

/** Floor division and four-bit local indices also work west/below/north of zero. */
record CellAddress(SectionKey section, short offset) {
    static CellAddress at(String dimension, UUID body, int x, int y, int z) {
        return new CellAddress(new SectionKey(dimension, body, x >> 4, y >> 4, z >> 4), offset(x, y, z));
    }

    static short offset(int x, int y, int z) {
        return (short) ((x & 15) << 8 | (z & 15) << 4 | y & 15);
    }

    int x() { return (section.x() << 4) + (offset >> 8); }
    int y() { return (section.y() << 4) + (offset & 15); }
    int z() { return (section.z() << 4) + (offset >> 4 & 15); }
}
