package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.physics.FragmentMotion;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** One rising tongue becomes one wisp. Frame changes do not create particles or resize their pixels. */
final class FireParticle extends TextureSheetParticle {
   @Override public java.util.Optional<net.minecraft.core.particles.ParticleGroup> getParticleGroup() {
      return ImpactParticles.FRAGMENTS;
   }

   private static final int FRAMES = 17;
   private static TextureAtlasSprite[] flame, soul, smallFlame, smallSoul, coal, soulCoal, ash;
   private final boolean small;
   private final boolean blue;
   private final boolean flake;
   private final boolean flip;
   private final int start;
   private final float phase;
   private final FragmentMotion drift;

   static void reload(TextureAtlas atlas) {
      flame = load(atlas, "flame", FRAMES);
      soul = load(atlas, "soul", FRAMES);
      smallFlame = load(atlas, "flame_small", FRAMES);
      smallSoul = load(atlas, "soul_small", FRAMES);
      coal = load(atlas, "coal", 5);
      soulCoal = load(atlas, "soul_coal", 5);
      ash = load(atlas, "ash", 3);
   }

   private static TextureAtlasSprite[] load(TextureAtlas atlas, String name, int length) {
      var frames = new TextureAtlasSprite[length];
      for (int i = 0; i < length; i++) {
         var id = ResourceLocation.fromNamespaceAndPath("true_impact", "impact/fire/" + name + "_" + i);
         frames[i] = atlas.getSprite(id);
         if (frames[i].contents().name().equals(MissingTextureAtlasSprite.getLocation())) return null;
      }
      return frames;
   }

   static TextureAtlasSprite[] charcoal(boolean blue) {
      return blue ? soulCoal : coal;
   }

   static TextureAtlasSprite[] frames(boolean blue, boolean flake, boolean small) {
      if (flake) return ash;
      if (small) return blue ? smallSoul : smallFlame;
      return blue ? soul : flame;
   }

   FireParticle(ClientLevel level, double x, double y, double z, FragmentMotion velocity,
                FragmentMotion gravity, boolean blue, boolean flake, boolean small,
              io.github.omegau371.trueimpact.ParticleSettings settings) {
      super(level, x, y, z);
      this.blue = blue;
      this.small = small;
      this.flake = flake;
      flip = random.nextBoolean();
      start = random.nextInt(3);
      phase = random.nextFloat() * 6.2831855F;
      drift = gravity.scaled(flake ? 0.072 : -0.094);
      lifetime = settings.ticks(flake ? 28 + random.nextInt(17) : (small ? 20 : 26) + random.nextInt(10));
      quadSize = (flake ? 4 : small ? 6 : 8) / 32F;
      hasPhysics = false;
      setParticleSpeed(velocity.x(), velocity.y(), velocity.z());
      setSprite(frames(blue, flake, small)[start]);
      if (flake) roll = oRoll = phase;
   }

   @Override public void tick() {
      xo = x;
      yo = y;
      zo = z;
      oRoll = roll;
      var frames = frames(blue, flake, small);
      if (++age >= lifetime || frames == null) {
         remove();
         return;
      }
      // The incoming velocity already includes Sable motion. Stop on solid or liquid contact,
      // including a plot hit whose position would be in storage coordinates.
      var from = new Vec3(x, y, z);
      var to = from.add(xd, yd, zd);
      var hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
         ClipContext.Fluid.ANY, CollisionContext.empty()));
      if (hit.getType() != HitResult.Type.MISS) {
         remove();
         return;
      }
      setPos(to.x, to.y, to.z);
      double drag = flake ? 0.92 : 0.88;
      double bend = Math.sin(phase + age * 0.36) * (flake ? 0.006 : 0.003);
      xd = xd * drag + drift.x() + bend;
      yd = yd * drag + drift.y();
      zd = zd * drag + drift.z() + (flip ? bend : -bend);
      float t = (float)age / lifetime;
      if (flake) {
         roll += (float)(bend * 32);
         setAlpha(Math.clamp((1 - t) * 3, 0, 1));
      } else {
         setSprite(frames[start + (frames.length - start) * age / lifetime]);
         setAlpha(Math.clamp((1 - t) * 2.4F, 0, 1));
      }
   }

   @Override protected int getLightColor(float partialTick) {
      var pos = BlockPos.containing(x, y, z);
      int packed = level.hasChunkAt(pos) ? LevelRenderer.getLightColor(level, pos) : 0;
      if (flake) return packed;
      float frame = start + (FRAMES - start) * (age + partialTick) / lifetime;
      int glow = Math.round(Math.clamp((13 - frame) * 2.5F, 0, 15));
      return LightTexture.pack(Math.max(glow, LightTexture.block(packed)), LightTexture.sky(packed));
   }

   @Override protected float getU0() { return flip ? super.getU1() : super.getU0(); }
   @Override protected float getU1() { return flip ? super.getU0() : super.getU1(); }
   @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
}
