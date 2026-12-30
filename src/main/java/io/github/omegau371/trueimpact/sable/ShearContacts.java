package io.github.omegau371.trueimpact.sable;

import io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent;
import io.github.omegau371.trueimpact.damage.ImpactRuntimeConfig;
import io.github.omegau371.trueimpact.observation.BodySnapshot;
import io.github.omegau371.trueimpact.stress.SectionShear;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Physics callbacks only capture numbers. The server consumes matching contacts at tick end. */
public final class ShearContacts {
   private record Key(String level, int id, long tick) {}
   private static final Map<Key, ShearContacts> pending = new HashMap<>();
   private final double[] low = new double[3], high = new double[3], normal = new double[3];
   private double force;

   private ShearContacts() {
      Arrays.fill(low, Double.POSITIVE_INFINITY);
      Arrays.fill(high, Double.NEGATIVE_INFINITY);
   }

   static void record(String level, long tick, BodySnapshot body, double[] before,
         double[] data, int base, boolean bodyA) {
      if (body == null || !body.comValid() || !body.velocityReadValid() || before == null
            || !(data[base+2] > 0) || !Double.isFinite(data[base+2])) return;
      int w = base + (bodyA ? 6 : 3);
      double v0 = before[0]*data[w] + before[1]*data[w+1] + before[2]*data[w+2];
      double v1 = body.linVelX()*data[w] + body.linVelY()*data[w+1] + body.linVelZ()*data[w+2];
      double dv = Math.abs(v0) - Math.abs(v1);
      record(level, tick, body, data, base, bodyA, dv);
   }

   static synchronized void record(String level, long tick, BodySnapshot body,
         double[] data, int base, boolean bodyA, double dv) {
      if (!body.comValid()) return;
      Key key = new Key(level, body.runtimeId(), tick);
      if (pending.size() >= io.github.omegau371.trueimpact.damage.DeferredSublevelDamageQueue.MAX_PENDING && !pending.containsKey(key)) return;
      ShearContacts hit = pending.computeIfAbsent(key, k -> new ShearContacts());
      int point = base + (bodyA ? 9 : 12);
      hit.extend(0, data[point] + (body.comX() - body.plotCenterX()));
      hit.extend(1, data[point+1] + (body.comY() - body.plotCenterY()));
      hit.extend(2, data[point+2] + (body.comZ() - body.plotCenterZ()));
      int n = base + (bodyA ? 3 : 6);
      double limit = ImpactRuntimeConfig.SUBLEVEL_MAX_DELTA_V_MS;
      if (limit > 0) dv = Math.min(dv, limit);
      if (!(dv >= 2) || !Double.isFinite(dv)) return;
      // A manifold repeats its total force for each point. Never sum those copies.
      double f = Math.min(data[base+2], body.massKpg() * dv / 0.05);
      double length = Math.sqrt(data[n]*data[n]+data[n+1]*data[n+1]+data[n+2]*data[n+2]);
      if (f > hit.force && length > 0.99 && length < 1.01) {
         hit.force = f;
         for (int i = 0; i < 3; i++) hit.normal[i] = data[n+i] / length;
      }
   }

   private void extend(int axis, double value) {
      low[axis] = Math.min(low[axis], value);
      high[axis] = Math.max(high[axis], value);
   }

   public static synchronized SectionShear.Load take(DeferredSublevelDamageEvent event) {
      if (event.otherRuntimeId() >= 0) return null;
      ShearContacts hit = pending.remove(new Key(event.levelKey(), event.sublevelRuntimeId(), event.serverTick()));
      return hit == null || hit.force <= 0 ? null : new SectionShear.Load(hit.force, hit.normal, hit.low, hit.high);
   }

   public static synchronized void clear() { pending.clear(); }
}
