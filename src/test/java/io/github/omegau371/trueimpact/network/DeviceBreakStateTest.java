package io.github.omegau371.trueimpact.network;

import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.network.DeviceBreakState.AdjustableBurner.strength;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DeviceBreakStateTest {
    record Burner(int signal) {
        public int getSignalStrength() { return signal; }
    }

    @Test
    void burnerKeepsEachRedstoneLevelIncludingZero() {
        for (int level = 0; level <= 15; level++) {
            assertEquals(level, strength(new Burner(level)));
        }
    }

    @Test
    void missingOrIncompatibleBurnerStateStaysCold() {
        assertEquals(0, strength(new Burner(-1)));
        assertEquals(0, strength(new Burner(16)));
        assertEquals(0, strength(new Object()));
        assertEquals(0, strength(new Object() {
            public boolean getSignalStrength() { return true; }
        }));
        assertEquals(0, strength(new Object() {
            public int getSignalStrength() { throw new IllegalStateException(); }
        }));
    }
}
