package io.github.omegau371.trueimpact.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.omegau371.trueimpact.ParticleSettings;
import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.ParticleGroup;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** One budgeted, emissive sculk speck. Its halo is a second quad on the same particle. */
final class SculkMote extends TextureSheetParticle {
   private static final float RADIUS = 1 / 32F;
   private final TextureAtlasSprite core;
   private final TextureAtlasSprite glow;
   private final Optional<ParticleGroup> group;
   private final SculkMoteFlight flight;

   SculkMote(ClientLevel level, double x, double y, double z, FragmentMotion velocity,
             TextureAtlasSprite core, TextureAtlasSprite glow, ParticleSettings settings,
             Optional<ParticleGroup> group) {
      super(level, x, y, z);
      this.core = core;
      this.glow = glow;
      this.group = group;
      flight = SculkMoteFlight.launch(velocity, random.nextDouble() * Math.TAU, 0.15 + random.nextDouble() * 0.05);
      lifetime = settings.ticks(50 + random.nextInt(31));
      hasPhysics = false;
      setSize(2 * RADIUS, 2 * RADIUS);
      quadSize = RADIUS;
      setSprite(core);
   }

   @Override public Optional<ParticleGroup> getParticleGroup() { return group; }
   @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
   @Override protected int getLightColor(float partialTick) { return LightTexture.FULL_BRIGHT; }

   @Override public void tick() {
      xo = x;
      yo = y;
      zo = z;
      if (++age >= lifetime) {
         remove();
         return;
      }
      var v = flight.step(age - 1);
      // Keep the unblocked components of the drift. No solid response or second Sable impulse.
      var step = Entity.collideBoundingBox(null, new Vec3(v.x(), v.y(), v.z()), getBoundingBox(), level, List.of());
      setPos(x + step.x, y + step.y, z + step.z);
   }

   @Override public void render(VertexConsumer out, Camera camera, float partialTick) {
      float time = age + partialTick;
      float pulse = flight.pulse(time);
      float fade = SculkMoteFlight.fade(time / lifetime);
      if (glow != null && camera.getPosition().distanceToSqr(x, y, z) <= 16 * 16) {
         // This is the neutral mask. Keep its rim bluer than the luminous centre.
         setSprite(glow);
         quadSize = 3 * RADIUS;
         setColor(0.03F, 0.90F, 1);
         setAlpha(fade * (0.40F + 0.5F * pulse));
         super.render(out, camera, partialTick);
         setSprite(core);
         quadSize = RADIUS;
      }
      setColor(0.12F + 0.55F * pulse, 0.77F + 0.23F * pulse, 0.84F + 0.14F * pulse);
      setAlpha(fade * (0.47F + 0.53F * pulse));
      super.render(out, camera, partialTick);
   }
}
