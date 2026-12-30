package io.github.omegau371.trueimpact.network;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RopeEvidenceTest {
    @Test
    void stationaryPulleyNeedsItsOwnRopeOrEndMagnet() {
        assertTrue(RopeEvidence.segment("create", "rope"));
        assertTrue(RopeEvidence.segment("create", "pulley_magnet"));
        assertFalse(RopeEvidence.segment("create", "rope_pulley"));
        assertFalse(RopeEvidence.segment("minecraft", "air"));
        assertFalse(RopeEvidence.segment("other", "rope"));
        assertFalse(RopeEvidence.segment("other", "pulley_magnet"));
    }

    @Test
    void onlyLiveTravelBeyondTheRetractedMagnetCounts() {
        assertFalse(RopeEvidence.extended(false, 2.5F));
        assertTrue(RopeEvidence.extended(true, 2.5F));
        assertTrue(RopeEvidence.extended(true, 0.26F));
        for (float value : new float[]{-1, 0, 0.25F, Float.NaN, Float.POSITIVE_INFINITY}) {
            assertFalse(RopeEvidence.extended(true, value));
        }
    }
}
