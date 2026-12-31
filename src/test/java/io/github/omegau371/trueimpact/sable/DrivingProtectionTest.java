package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.damage.DeferredContraptionDamageQueue;
import io.github.omegau371.trueimpact.damage.DeferredDamageQueue;
import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageQueue;
import io.github.omegau371.trueimpact.damage.DeferredWorldContactQueue;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.damage.Phase3ADamage;
import io.github.omegau371.trueimpact.observation.BodySnapshot;
import io.github.omegau371.trueimpact.observation.BodyType;
import io.github.omegau371.trueimpact.observation.SnapshotPhase;
import java.util.Map;
import java.util.Set;
import java.util.stream.DoubleStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DrivingProtectionTest {
    private final boolean enabled = ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED;
    private final boolean shear = ImpactRuntimeConfig.ENABLE_IMPACT_SHEAR;
    private final double min = ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS;

    @BeforeEach void setup() {
        clear();
        ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED = true;
        ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS = 2;
        ImpactRuntimeConfig.ENABLE_IMPACT_SHEAR = true;
    }

    @AfterEach void teardown() {
        clear();
        ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED = enabled;
        ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS = min;
        ImpactRuntimeConfig.ENABLE_IMPACT_SHEAR = shear;
    }

    private static void clear() {
        SableImpactCapture.setDragged(Set.of());
        SableVictimCapture.clearForTick();
        TrueImpactBlockCallbackRegistry.clear();
        DeferredDamageQueue.clear();
        DeferredWorldContactQueue.clear();
        DeferredContraptionDamageQueue.clear();
        DeferredSublevelDamageQueue.clear();
        ContactMotion.clear();
        ShearContacts.clear();
    }

    private static BodySnapshot body(int id, double mass, double vx, double vy) {
        return new BodySnapshot(42, 3, SnapshotPhase.POST_STEP, BodyType.ACTIVE_SUBLEVEL, id,
            mass, true, 20481032.5, 128.5, 20481032.5,
            25000000.5, 35.5, 10.5, 0, 0, 0, 1, 0, 0, 0,
            20481032, 128, 20481032, true, vx, vy, 0, 0, 0, 0);
    }

    private static double[] floor(int id, double x) {
        return new double[]{-1, id, 40000, 0,1,0, 0,-1,0,
            25000000.5+x, 35, 10.5, x,-0.5,0};
    }

    private static double[] wall(int id) {
        return new double[]{id, -1, 40000, 1,0,0, -1,0,0,
            0.5,0,0, 25000001,35.5,10.5};
    }

    private static double[] join(double[] first, double[] second) {
        return DoubleStream.concat(DoubleStream.of(first), DoubleStream.of(second)).toArray();
    }

    private static void process(double[] data, BodySnapshot body, double... before) {
        SableImpactCapture.process(data, 42, 4, Map.of(body.runtimeId(), body), Map.of(body.runtimeId(), before));
    }

    @Test void slidingProducesOneCosmeticPointAndNoDamage() {
        boolean old = ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK;
        try {
            ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK = true;
            process(join(floor(1,0), floor(1,1)), body(1,100,12,0), 12,0,0,0,0,0);
            assertNoDamage();
            assertEquals(1, ContactMotion.scrapes.size());
            var point = ContactMotion.scrapes.values().iterator().next();
            assertEquals(20481032, point.bx());
            assertEquals(128, point.by());
            assertEquals(25000000.5, point.x());
            assertEquals(12, point.motion().vx());
            clear();
            ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK = false;
            process(floor(1,0), body(1,100,12,0), 12,0,0,0,0,0);
            assertTrue(ContactMotion.scrapes.isEmpty());
            assertNoDamage();
        } finally {
            ImpactRuntimeConfig.ENABLE_DAMAGE_FEEDBACK = old;
        }
    }

    @Test void fastEffectsUseApproachRatherThanMassOrTangentialMotion() {
        process(wall(1), body(1,10000,0,28), 4,28,0);
        assertFalse(DeferredSublevelDamageQueue.drainAll().getFirst().fastImpact());
        assertFalse(DeferredWorldContactQueue.drainAll().getFirst().fastImpact());
        clear();
        process(wall(1), body(1,10,0,0), 10,0,0);
        assertTrue(DeferredSublevelDamageQueue.drainAll().getFirst().fastImpact());
        assertTrue(DeferredWorldContactQueue.drainAll().getFirst().fastImpact());
    }

    @Test void twoFastBodiesNeedRelativeSpeedAtTheContact() {
        double[] data = {1, 2, 40000, 1,0,0, -1,0,0, .5,0,0, -.5,0,0};
        var a = body(1,100,20,0);
        var b = body(2,100,20,0);
        for (double closing : new double[]{5, 15}) {
            var hit = DrivingProtection.evaluate(data, 0, a, b,
                Map.of(1,new double[]{20 + closing,0,0}, 2,new double[]{20,0,0}), 2);
            assertNotNull(hit);
            assertEquals(closing, hit.closingSpeed());
            assertEquals(closing >= 10, hit.fastImpact());
            assertEquals(hit.fastImpact(), hit.reversed().fastImpact());
        }
    }

    @Test void stoppedContactRetainsPreSolverVelocityAfterInputArrayIsReused() {
        double[] before = {20, 0, 0, 0, 2, 0};
        process(wall(1), body(1,100,0,0), before);
        java.util.Arrays.fill(before, 0);
        var source = DeferredSublevelDamageQueue.drainAll().getFirst().motion();
        assertEquals(20, source.vx());
        assertEquals(-1, source.at(25000001,35.5,10.5).z());
    }

    @Test void contactsAtDifferentBuildHeightsAreDistinct() {
        TrueImpactBlockCallbackRegistry.record(0, -1024, 0, "a", 10);
        TrueImpactBlockCallbackRegistry.record(0, 1024, 0, "b", 8);
        assertEquals("a", TrueImpactBlockCallbackRegistry.at(0,-1024,0).blockId());
        assertEquals("b", TrueImpactBlockCallbackRegistry.at(0,1024,0).blockId());
    }

    private static void assertNoDamage() {
        assertTrue(DeferredDamageQueue.drainAll().isEmpty(), "block callback");
        assertTrue(DeferredWorldContactQueue.drainAll().isEmpty(), "world contact");
        assertTrue(DeferredSublevelDamageQueue.drainAll().isEmpty(), "structure");
        assertTrue(DeferredContraptionDamageQueue.drainAll().isEmpty(), "contraption");
    }

    @Test void heavyChassisSlidingOrLandingGentlyNeverDamagesAnyPath() {
        // 7 x 3 x 7 netherite chassis, 0.09 m drop and 12 m/s lateral motion.
        for (int tick = 0; tick < 20; tick++) {
            TrueImpactBlockCallbackRegistry.record(25000000, 34, 10, "minecraft:dirt", 12);
            SableImpactCapture.process(floor(1,0), tick, 4, Map.of(1, body(1,588,11,0)),
                Map.of(1, new double[]{11.946, tick == 0 ? -1.094 : -0.05, 0}));
        }
        assertNoDamage();
    }

    @Test void brakingWithoutAnyContactIsNotAnImpactAndLegacyModeCanBeRestored() {
        var body = body(1,588,0,0);
        double[] before = {20,0,0};
        SableImpactCapture.tryEnqueueVelocityDelta(1, body, before, 5010, "test");
        assertNoDamage();
        ImpactRuntimeConfig.DRIVING_PROTECTION_ENABLED = false;
        SableImpactCapture.tryEnqueueVelocityDelta(1, body, before, 5010, "test");
        assertEquals(1, DeferredWorldContactQueue.drainAll().size());
    }

    @Test void pressureSeparationAndInvalidNormalsAreNotHits() {
        process(floor(1,0), body(1,588,0,-3.99), 0,-4,0);
        process(floor(1,0), body(1,588,0,0), 0,12,0);
        process(floor(1,0), body(1,588,0,-16), 0,-12,0);
        double[] broken = floor(1,0);
        broken[4] = Double.NaN;
        process(broken, body(1,588,0,0), 0,-12,0);
        assertNoDamage();
    }

    @Test void configurableNormalSpeedIsIndependentOfMass() {
        ImpactRuntimeConfig.DRIVING_MIN_NORMAL_SPEED_MS = 3.5;
        process(floor(1,0), body(1,588,0,0), 0,-3.5,0);
        assertNoDamage();
        process(floor(1,0), body(1,588,0,0), 0,-3.6,0);
        assertEquals(1, DeferredWorldContactQueue.drainAll().size());
    }

    @Test void wallAndFloorAreIndependentAndRepeatedPointsDoNotDuplicateEnergy() {
        var input = join(floor(1,0), join(wall(1), wall(1)));
        process(input, body(1, 10, 2, 0), 10,-1,0);
        var world = DeferredWorldContactQueue.drainAll();
        assertEquals(1, world.size());
        assertEquals(480, world.getFirst().kImpact(), 1e-6);
        assertEquals(25000001, Math.floor(world.getFirst().worldCpX()));
        var structure = DeferredSublevelDamageQueue.drainAll();
        assertEquals(1, structure.size());
        assertEquals(1, structure.getFirst().impactDirX());
        assertEquals(0, structure.getFirst().impactDirY(), 1e-12);
        assertEquals(1, DeferredContraptionDamageQueue.drainAll().size());
    }

    @Test void negativeWallAndCeilingSampleInsideTheStruckFace() {
        double[] wall = {1,-1,40000, -1,0,0, 1,0,0, -0.5,0,0, 25000000,35.5,10.5};
        double[] ceiling = {-1,1,40000, 0,-1,0, 0,1,0, 25000000.5,36,10.5, 0,0.5,0};
        process(join(wall,ceiling), body(1,10,0,0), -10,10,0);
        var world = DeferredWorldContactQueue.drainAll();
        assertEquals(2, world.size());
        assertEquals(24999999, Math.floor(world.getFirst().worldCpX()));
        assertEquals(36, Math.floor(world.getLast().worldCpY() - 0.1));
        assertEquals(500, world.getFirst().kImpact() + world.getLast().kImpact(), 1e-6);
    }

    @Test void highFallAndElasticReboundRetainNormalEnergyAndFullSupportFootprint() {
        process(join(floor(1,-3), floor(1,3)), body(1,588,8,12.5), 12,-12.5,0);
        var world = DeferredWorldContactQueue.drainAll();
        assertEquals(2, world.size());
        assertEquals(0.5 * 588 * 12.5 * 12.5, world.get(0).kImpact() + world.get(1).kImpact(), 1e-6);
        var load = ShearContacts.take(DeferredSublevelDamageQueue.drainAll().getFirst());
        assertNotNull(load);
        assertEquals(6, load.high()[0] - load.low()[0]);
    }

    @Test void rotationAloneProducesATipImpactButTheRetreatingTipIsSafe() {
        // A 9 x 1 x 1 uniform beam. Applying all 10 kg at the tip used to give 720 J,
        // even though this beam has only 307.5 J of rotational energy.
        double inertia = 10.0 * (81 + 1) / 12;
        process(join(floor(1,-4), floor(1,4)), body(1,10,0,0), 0,0,0, 0,0,-3, 0.6,1/inertia,1/inertia,0,0,0);
        var world = DeferredWorldContactQueue.drainAll();
        assertEquals(1, world.size());
        assertEquals(0.5 * 144 / (0.1 + 16 / inertia), world.getFirst().kImpact(), 1e-6);
        assertTrue(world.getFirst().kImpact() < 0.5 * inertia * 9);
        var event = DeferredSublevelDamageQueue.drainAll().getFirst();
        assertTrue(event.fastImpact());
        assertTrue(world.getFirst().fastImpact());
        assertEquals(4, event.cpX());
        assertEquals(-1, event.impactDirY());
        assertNotNull(ShearContacts.take(event));
    }

    @Test void sameTickCallbacksOnlyIdentifyTheirOwnVictimsAndCannotBoostEnergy() {
        TrueImpactBlockCallbackRegistry.record(25000000,34,10,"minecraft:dirt",100);
        TrueImpactBlockCallbackRegistry.record(25000001,35,10,"minecraft:stone",100);
        SableImpactCapture.process(join(floor(1,0),wall(2)),42,4,
            Map.of(1,body(1,588,30,0), 2,body(2,10,0,0)),
            Map.of(1,new double[]{30,-1,0}, 2,new double[]{10,0,0}));
        var impacts = DeferredDamageQueue.drainAll();
        assertEquals(1, impacts.size());
        assertTrue(impacts.getFirst().withThreshold(200).withKImpact(80).withDirection(0,1,0).fastImpact());
        assertEquals("minecraft:stone", impacts.getFirst().victimBlock());
        assertEquals(500, impacts.getFirst().kImpact(), 1e-6);
        assertEquals(2, DeferredSublevelDamageQueue.drainAll().getFirst().sublevelRuntimeId());
        assertTrue(DeferredWorldContactQueue.drainAll().isEmpty());
    }

    @Test void movingBodiesNeedRelativeNormalClosingSpeedAndSupportReversedPairOrder() {
        double[] side = {1,2,40000, 0,1,0, 0,-1,0, 0,0,0, 0,0,0};
        double[] front = {2,1,40000, -1,0,0, 1,0,0, -2,0,0, 2,0,0};
        var bodies = Map.of(1,body(1,10,5,0), 2,body(2,10,5,0));
        var before = Map.of(1, new double[]{10,0,0}, 2, new double[]{0,0,0});
        SableImpactCapture.process(side,42,4,bodies,before);
        assertNoDamage();
        SableImpactCapture.process(join(side,front),42,4,bodies,before);
        var impacts = DeferredSublevelDamageQueue.drainAll();
        assertEquals(2, impacts.size());
        // 0.5 * 5 kg reduced mass * (10 m/s)^2 is shared by both callbacks.
        assertEquals(250, impacts.getFirst().kImpact()+impacts.getLast().kImpact(), 1e-6);
        for (var hit : impacts) {
            assertEquals(125, hit.kImpact(), 1e-6);
            assertEquals(10, hit.closingSpeed(), 1e-6);
        }
        assertEquals(1, impacts.getFirst().impactDirX());
        assertEquals(-1, impacts.getLast().impactDirX());
    }

    @Test void cornerOfOneVoxelMapsBackToThatVoxelOnEveryAxis() {
        double[] corner = floor(1, 0.5);
        corner[14] = 0.5;
        process(corner, body(1,1,0,0), 0,-20,0);
        var event = DeferredSublevelDamageQueue.drainAll().getFirst();
        assertEquals(0, Phase3ADamage.faceAwareRound(event.cpX()));
        assertEquals(0, Phase3ADamage.faceAwareRound(event.cpY()));
        assertEquals(0, Phase3ADamage.faceAwareRound(event.cpZ()));
    }

    @Test void abruptStopIsOnlyACandidateAndNeverEmitsAnUnverifiedHit() {
        var rest = body(1,10,0,0);
        assertNull(DrivingProtection.abruptStop(rest, new double[]{0,-3,0}, 2));
        assertNull(DrivingProtection.abruptStop(body(1,10,0,-15), new double[]{0,-20,0}, 2));
        assertNull(DrivingProtection.abruptStop(rest, new double[]{12,-12,0}, 2));
        var hit = DrivingProtection.abruptStop(body(1,10,5,0), new double[]{5,-24,0}, 2);
        assertNotNull(hit);
        assertEquals(-1, hit.dy());
        assertEquals(576, hit.energySpeedSq(), 1e-6);
        assertNoDamage();
    }

    @Test void sweptVoxelRequiresARealSurfaceAndIgnoresSideWallsAndFloor() {
        var x = DrivingProtection.abruptStop(body(1,10,0,0), new double[]{20,0,0}, 2);
        assertNotNull(x);
        // A slab entirely between the centre and back face still intersects the projectile.
        assertEquals(-0.3, DrivingProtection.overlap(x, -0.4,-0.5,-0.5, -0.2,0.5,0.5), 1e-6);
        assertEquals(0.5, DrivingProtection.overlap(x, 0.5,-0.5,-0.5, 1.5,0.5,0.5));
        assertTrue(Double.isNaN(DrivingProtection.overlap(x, 0.501,-0.5,-0.5, 1.5,0.5,0.5)));
        assertTrue(Double.isNaN(DrivingProtection.overlap(x, -1.5,-0.5,-0.5, -0.5,0.5,0.5)));
        assertTrue(Double.isNaN(DrivingProtection.overlap(x, -0.5,-1.5,-0.5, 0.5,-0.5,0.5)));
        assertTrue(Double.isNaN(DrivingProtection.overlap(x, -0.5,-0.5,0.5, 0.5,0.5,1.5)));
    }

    @Test void verifiedSingleVoxelAndNativeContactCannotDoubleStructureDamage() {
        var rest = body(1,10,0,0);
        var hit = DrivingProtection.abruptStop(rest, new double[]{0,-24,0}, 2);
        SableImpactCapture.enqueueSingleBlockImpact(rest, "minecraft:overworld", hit, 2880, 0.25);
        assertTrue(DeferredWorldContactQueue.drainAll().isEmpty());
        assertTrue(DeferredContraptionDamageQueue.drainAll().isEmpty());
        process(floor(1,0), rest, 0,-24,0);
        var impacts = DeferredSublevelDamageQueue.drainAll();
        assertEquals(1, impacts.size());
        assertEquals(2880, impacts.getFirst().kImpact(), 1e-6);
    }

    @Test void staffProtectionWinsEvenForHighEnergyContacts() {
        SableImpactCapture.setDragged(Set.of(1));
        process(join(wall(1),floor(1,0)), body(1,100,0,0), 20,-20,0);
        assertNoDamage();
    }
}
