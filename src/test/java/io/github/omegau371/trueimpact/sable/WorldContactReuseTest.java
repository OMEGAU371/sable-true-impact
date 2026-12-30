package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.sable.TrueImpactBlockCallbackRegistry.BlockContact;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.sable.TrueImpactBlockCallbackRegistry.*;
import static org.junit.jupiter.api.Assertions.*;

class WorldContactReuseTest {
   @BeforeEach @AfterEach void reset() { clear(); }

   @Test void zeroKeyAndSameSpeedPreserveIdentityAndSnapshots() {
      record(0, 0, 0, "first", 2);
      var first = at(0, 0, 0);
      record(0, 0, 0, "tie", 2);
      assertEquals("first", blockIdAt(0, 0, 0));
      record(0, 0, 0, "faster", 3);
      var batch = snapshotAndClear();
      assertFalse(hasContact(0, 0, 0));
      assertNull(blockIdAt(0, 0, 0));
      record(0, 0, 0, "new", 1);
      assertEquals(new BlockContact(0, 0, 0, "first", 2), first);
      assertEquals(new BlockContact(0, 0, 0, "faster", 3), batch.getFirst());
      assertEquals("new", at(0, 0, 0).blockId());
   }

   @Test void overCapacityDoesNotDropEntriesOrReusePreviousSpeeds() {
      for (int x = 0; x < 40000; x++) record(x, -64, -x, "old", 100);
      var old = snapshotAndClear();
      assertEquals(40000, old.size());
      for (int x = 39999; x >= 0; x--) record(x, -64, -x, "new", 1);
      var next = snapshotAndClear();
      assertEquals(old.size(), next.size());
      for (int x = 0; x < old.size(); x++) {
         assertEquals(new BlockContact(x, -64, -x, "old", 100), old.get(x));
         assertEquals(new BlockContact(x, -64, -x, "new", 1), next.get(39999-x));
      }
   }

   @Test void matchesOrderedFastestContactsAcrossLevels() {
      var rng = new Random(2701);
      for (int step = 0; step < 8; step++) {
         beginStep("level" + step, 100);
         var expected = new LinkedHashMap<Integer, BlockContact>();
         for (int i = 0; i < 4000; i++) {
            int k = rng.nextInt(500);
            int x = 29_990_000 + k, y = k - 250, z = -x;
            String id = "id" + i;
            double speed = rng.nextInt(5);
            record(x, y, z, id, speed);
            if (!expected.containsKey(k) || speed > expected.get(k).speed()) {
               expected.put(k, new BlockContact(x, y, z, id, speed));
            }
            assertEquals(expected.get(k), at(x, y, z));
         }
         assertEquals(new ArrayList<>(expected.values()), snapshotAndClear());
      }
   }
}
