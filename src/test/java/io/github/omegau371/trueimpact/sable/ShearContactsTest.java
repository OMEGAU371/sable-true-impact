package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import io.github.omegau371.trueimpact.observation.BodySnapshot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShearContactsTest {
    private static final BodySnapshot BODY = new BodySnapshot(42,0,null,null,3,100,true,
          12000000.5,1.5,0.5, 0,0,0, 0,0,0,1, 0,0,0, 12000000,1,0,true, 0,-5,0, 0,0,0);

    private static DeferredSublevelDamageEvent event(String level, long tick, int other) {
        return new DeferredSublevelDamageEvent(tick,level,3,0,0,0,5000,0,1,0,0,0,0,0,1,0,100,other,0,0,0);
    }

    private static void capture(boolean bodyA, double x, double vy) {
        double[] points = bodyA
            ? new double[]{3,-1,99999,0,0,1,0,1,0,x,-0.5,0,66,55,44}
            : new double[]{-1,3,99999,0,1,0,0,0,1,66,55,44,x,-0.5,0};
        ShearContacts.record("dim",42,BODY,new double[]{0,vy,0},points,0,bodyA);
    }

    @AfterEach void cleanup() { ShearContacts.clear(); }

    @Test void repeatedManifoldUsesOneForceAndFullFootprint() {
        capture(false,-12.5,-15);
        capture(true,11.5,-15);
        var hit=ShearContacts.take(event("dim",42,-1));
        assertEquals(20000,hit.force(),1e-9);
        assertArrayEquals(new double[]{0,0,1},hit.normal());
        assertEquals(-12,hit.low()[0]);
        assertEquals(12,hit.high()[0]);
        assertNull(ShearContacts.take(event("dim",42,-1)));
    }

    @Test void scopesByDimensionBodyTypeAndTick() {
        capture(true,5,-15);
        assertNull(ShearContacts.take(event("other",42,-1)));
        assertNull(ShearContacts.take(event("dim",43,-1)));
        assertNull(ShearContacts.take(event("dim",42,4)));
        assertNotNull(ShearContacts.take(event("dim",42,-1)));
    }

    @Test void noForceFromAccelerationOrRestingJitter() {
        capture(false,0,-1);
        capture(false,0,-5.1);
        assertNull(ShearContacts.take(event("dim",42,-1)));
    }
}
