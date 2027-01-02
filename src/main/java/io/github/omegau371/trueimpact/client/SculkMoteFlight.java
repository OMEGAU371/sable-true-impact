package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.physics.FragmentMotion;

/** A short kick followed by slow wandering. Velocities are in blocks per tick. */
record SculkMoteFlight(FragmentMotion kick, double phase, double frequency) {
   static SculkMoteFlight launch(FragmentMotion velocity, double phase, double frequency) {
      double speed = Math.hypot(velocity.x(), velocity.z());
      double scale = speed > 0.25 ? 0.05 / speed : 0.2;
      return new SculkMoteFlight(new FragmentMotion(velocity.x() * scale,
         Math.clamp(velocity.y() * 0.2, 0, 0.025), velocity.z() * scale), phase, frequency);
   }

   FragmentMotion step(int tick) {
      double carry = Math.pow(0.82, tick);
      double turn = phase + tick * 0.108;
      return new FragmentMotion(kick.x() * carry + 0.012 * Math.cos(turn),
         kick.y() * carry + 0.010 + 0.007 * Math.sin(phase + tick * 0.16),
         kick.z() * carry + 0.012 * Math.sin(turn));
   }

   float pulse(float age) {
      return (float)(0.5 + 0.5 * Math.sin(phase + age * frequency));
   }

   static float fade(float progress) {
      float t = Math.clamp((1 - progress) / 0.35F, 0, 1);
      return t * t * (3 - 2 * t);
   }
}
