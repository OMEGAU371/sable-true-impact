package io.github.omegau371.trueimpact.sable;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RepairQueueTest {
    @Test void continuousBreaksCannotStarveARepair() {
        var queue = new RepairQueue<String>();
        var id = new UUID(0,1);
        int count = 0;
        for (long tick=0;tick<90;tick++) {
            queue.changed(id,"world",tick);
            var job = queue.snapshot().getFirst();
            if (queue.take(job,tick)) {
                assertEquals(8+9*count++,tick);
                assertFalse(queue.take(job,tick));
            }
        }
        assertEquals(10,count);
    }

    @Test void newBreaksRespectNativeRetryAndDoNotReplaceIt() {
        var queue = new RepairQueue<String>();
        var id = new UUID(0,2);
        queue.changed(id,"world",0);
        var job = queue.snapshot().getFirst();
        assertTrue(queue.take(job,8));
        queue.busy(job,8);
        queue.changed(id,"world",11);
        var retry = queue.snapshot().getFirst();
        assertFalse(queue.take(job,12));
        assertFalse(queue.take(retry,11));
        assertTrue(queue.take(retry,12));
        assertTrue(queue.isEmpty());
    }
}
