package io.github.omegau371.trueimpact.damage;

import io.github.omegau371.trueimpact.damage.SublevelDamageAccumulator.AccKey;
import static io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass.BRITTLE;
import static io.github.omegau371.trueimpact.damage.SublevelDamageAccumulator.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;

class StaticCrackTest {
   private final AccKey key = new AccKey("test:world", 4, 5, 6, 7, BRITTLE);
   private final String glass = "minecraft:glass";
   private final boolean enabled = ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION;

   @BeforeEach void before() {
      clear();
      ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION = true;
   }
   @AfterEach void after() {
      clear();
      ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION = enabled;
   }

   @Test void sameLoadIsNotCountedTwiceAndGoesAwayWithSupport() {
      setStaticLoad(key, glass, 100, 0.45, 5);
      var snap = setStaticLoad(key, glass, 100, 0.45, 15);
      assertEquals(0.45, snap.ratio(), 1e-9);
      assertEquals(0, snap.hitCount());
      int[] restored = {9};
      releaseStaticLoad(key, progress -> restored[0] = progress);
      assertEquals(-1, restored[0]);
      assertNull(getSnapshot("test:world", 4, 5, 6, 7, BRITTLE));
   }

   @Test void initialHitUsesItsOwnConfinementAndSurvivesUnloading() {
      setStaticLoad(key, glass, 100, 0.65, 10);
      var hit = accumulate("test:world", 4, 5, 6, 7, BRITTLE, 80, 200, 10, glass);
      assertEquals(200, hit.breakThresholdJ());
      assertEquals(DamageState.CRITICAL, hit.damageState());
      releaseStaticLoad(key, value -> {});
      var retained = getSnapshot("test:world", 4, 5, 6, 7, BRITTLE);
      assertEquals(80, retained.accumulatedJ());
      assertEquals(1, retained.hitCount());
   }

   @Test void sameLocalIndicesAcrossLevelsAndReplacedMaterialsDoNotShareLoad() {
      setStaticLoad(key, glass, 100, 0.9, 10);
      var other = new AccKey("test:nether", 4, 5, 6, 7, BRITTLE);
      assertEquals(0.2, setStaticLoad(other, glass, 100, 0.2, 10).ratio());
      var ice = accumulate("test:world", 4, 5, 6, 7, BRITTLE, 30, 100, 10, "minecraft:ice");
      assertEquals(0.3, ice.ratio());
      releaseStaticLoad(key, value -> fail("Overlay of replaced block was cleared"));
   }

   @Test void disabledAccumulationKeepsNoEntry() {
      ImpactRuntimeConfig.ENABLE_DAMAGE_ACCUMULATION = false;
      assertEquals(DamageState.CRITICAL, setStaticLoad(key, glass, 90, 1, 20).damageState());
      assertNull(getSnapshot("test:world", 4, 5, 6, 7, BRITTLE));
   }
}
