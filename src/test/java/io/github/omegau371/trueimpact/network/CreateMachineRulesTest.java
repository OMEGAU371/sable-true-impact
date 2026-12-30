package io.github.omegau371.trueimpact.network;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CreateMachineRulesTest {
    @Test
    void fanMatchesBothRendererLimitsWithoutStartingAStoppedRotor() {
        assertEquals(0f, CreateMachineRules.fanSpeed(0f));
        assertEquals(0f, CreateMachineRules.fanSpeed(Float.NaN));
        assertEquals(0f, CreateMachineRules.fanSpeed(Float.POSITIVE_INFINITY));
        for (int sign : new int[] {-1, 1}) {
            assertEquals(sign * 80f, CreateMachineRules.fanSpeed(sign));
            assertEquals(sign * 160f, CreateMachineRules.fanSpeed(sign * 32));
            assertEquals(sign * 1280f, CreateMachineRules.fanSpeed(sign * 512));
        }
    }

    @Test
    void pressureByItselfCannotSupplyFluid() {
        assertFalse(CreateMachineRules.flowing(32, false, 1, 0));
        assertFalse(CreateMachineRules.flowing(-32, true, 1, -1));
        assertFalse(CreateMachineRules.flowing(32, false, 0, 1000));
        assertFalse(CreateMachineRules.flowing(32, false, Float.NaN, 1000));
        assertFalse(CreateMachineRules.flowing(Float.POSITIVE_INFINITY, false, 1, 1000));
        assertTrue(CreateMachineRules.flowing(-32, true, .01f, 1));
        assertTrue(CreateMachineRules.flowing(32, false, 1, 1000));
    }

    @Test
    void staleFlowsAfterDisconnectionOrReversalAreDry() {
        for (boolean inbound : new boolean[] {true, false}) {
            assertFalse(CreateMachineRules.flowing(0, inbound, 1, 1000));
            assertFalse(CreateMachineRules.flowing(inbound ? 16 : -16, inbound, 1, 1000));
        }
    }

    @Test
    void junctionChoosesStrongestOutletAndKeepsStableTies() {
        assertTrue(CreateMachineRules.preferred(-8, 0));
        assertTrue(CreateMachineRules.preferred(-16, -8));
        assertTrue(CreateMachineRules.preferred(2, -16));
        assertFalse(CreateMachineRules.preferred(-64, 2));
        assertTrue(CreateMachineRules.preferred(4, 2));
        assertFalse(CreateMachineRules.preferred(4, 4));
        assertFalse(CreateMachineRules.preferred(2, 4));
    }

    @Test
    void aLayerAtTheExactSurfaceStaysDryUntilFluidEntersIt() {
        assertFalse(CreateMachineRules.wetLayer(0, 32000, 4, 0, false));
        assertTrue(CreateMachineRules.wetLayer(1, 32000, 4, 0, false));
        assertFalse(CreateMachineRules.wetLayer(8000, 32000, 4, 1, false));
        assertTrue(CreateMachineRules.wetLayer(8001, 32000, 4, 1, false));
        assertFalse(CreateMachineRules.wetLayer(32000, 32000, 4, -1, false));
        assertFalse(CreateMachineRules.wetLayer(32000, 32000, 4, 4, false));
        assertFalse(CreateMachineRules.wetLayer(1, 0, 4, 0, false));
        assertTrue(CreateMachineRules.wetLayer(Integer.MAX_VALUE, Integer.MAX_VALUE, 8, 7, false));
    }

    @Test
    void lighterThanAirContentsFillFromTheTop() {
        assertTrue(CreateMachineRules.wetLayer(1, 32000, 4, 3, true));
        assertFalse(CreateMachineRules.wetLayer(8000, 32000, 4, 2, true));
        assertTrue(CreateMachineRules.wetLayer(8001, 32000, 4, 2, true));
        assertFalse(CreateMachineRules.wetLayer(24000, 32000, 4, 0, true));
    }
}
