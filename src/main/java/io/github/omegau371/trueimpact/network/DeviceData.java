package io.github.omegau371.trueimpact.network;

/** No item stacks, text, player identifiers or container contents travel with a burst. */
public record DeviceData(boolean active, boolean stored, boolean open, int level, CreateBreakState rotation) {
    public static final DeviceData EMPTY = new DeviceData(false, false, false, 0, CreateBreakState.EMPTY);

    public DeviceData {
        level = Math.clamp(level, 0, 255);
    }

    int bits() {
        return (level << 3) | (active ? 1 : 0) | (stored ? 2 : 0) | (open ? 4 : 0);
    }
}
