package io.github.omegau371.trueimpact.sable;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StaffLandingGuardTest {
    @Test void releaseExpiresAndDoesNotProtectOtherBodies() {
        var guard = new StaffLandingGuard<Object>();
        var a = new Object();
        assertTrue(guard.protects(a, 10, true));
        assertFalse(guard.protects(new Object(), 11, false));
        assertTrue(guard.protects(a, 30, false));
        assertFalse(guard.protects(a, 31, false));
    }

    @Test void regrabRestartsWindowAndTimeRollbackClearsIt() {
        var guard = new StaffLandingGuard<Object>();
        var a = new Object();
        guard.protects(a, 10, true);
        guard.protects(a, 25, true);
        assertTrue(guard.protects(a, 40, false));
        assertFalse(guard.protects(a, 5, false));
        assertFalse(guard.protects(a, 26, false));
    }
}
