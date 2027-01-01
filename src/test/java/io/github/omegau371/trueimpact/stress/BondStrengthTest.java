package io.github.omegau371.trueimpact.stress;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BondStrengthTest {
    @Test void coatingCoversOnlyItsShareOfTheAttachedFaces() {
        double bare = BondStrength.chance(.85,2,0,false,false);
        double one = BondStrength.chance(.85,2,0,false,false,.5);
        double both = BondStrength.chance(.85,2,0,false,false,1);
        assertTrue(bare > one && one > both);
        assertEquals(BondStrength.chance(.85/1.5,2,0,false,false),both,1e-12);
        assertEquals(0,BondStrength.chance(1.01,1,0,false,false,1));
    }

    @Test void looseTipsPreferMixedJoints() {
        double tip = BondStrength.chance(.8,1,0,false,false);
        assertTrue(tip > 0 && tip < 1);
        assertTrue(BondStrength.chance(.999,1,0,false,false) < 1);
        assertTrue(tip > BondStrength.chance(.8,1,1,false,false));
        assertTrue(tip > BondStrength.chance(.8,1,0,false,true));
        assertTrue(tip > BondStrength.chance(.8,2,0,false,false));
    }
    @Test void noDetachmentForInteriorsBeamsOrCrushing() {
        for (double f : new double[]{0,.2,1,2,Double.NaN}) assertEquals(0,BondStrength.chance(f,1,0,false,false));
        assertEquals(0,BondStrength.chance(.9,2,0,true,false));
        assertEquals(0,BondStrength.chance(.9,3,0,false,false));
        assertEquals(0,BondStrength.chance(.9,0,0,false,false));
    }

    @Test void motionOnlyFillsMissingVelocityWithinSharedWork() {
        assertEquals(0,ResidualMotion.fraction(0,0,100));
        assertEquals(0,ResidualMotion.fraction(0,30,0));
        for (double b : new double[]{-50,0,100,1000}) {
            double a = ResidualMotion.fraction(b,200,3);
            assertTrue(a > 0 && a <= .32 && a*(b+200*a) <= 3.00000001);
        }
    }
}
