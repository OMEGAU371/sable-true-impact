package io.github.omegau371.trueimpact.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.omegau371.trueimpact.client.DustProfile.Size;
import io.github.omegau371.trueimpact.physics.FragmentMotion;
import java.util.List;
import net.minecraft.client.Camera;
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
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ConcretePowderBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import net.neoforged.neoforge.common.Tags;

/** World-space dust. The vanilla particle atlas includes textures/particle in all namespaces. */
@EventBusSubscriber(modid = "true_impact", value = Dist.CLIENT)
public final class ImpactDust extends TextureSheetParticle {
   @Override public java.util.Optional<net.minecraft.core.particles.ParticleGroup> getParticleGroup() {
      return ImpactParticles.FRAGMENTS;
   }

   private static final TextureAtlasSprite[][][] sprites =
      new TextureAtlasSprite[DustProfile.values().length][Size.values().length][];
   private static final TextureAtlasSprite[][][] neutral =
      new TextureAtlasSprite[DustProfile.values().length][Size.values().length][];
   private final boolean matched;
   private final Size size;
   private final FragmentMotion surface;
   private boolean escaping;
   private boolean occluded;
   private int lastCheck = -1;
   private final DustProfile profile;
   private final FragmentMotion acceleration;
   private final boolean flip;
   private final int charge;

   @SubscribeEvent
   static void reload(TextureAtlasStitchedEvent event) {
      TextureAtlas atlas = event.getAtlas();
      if (!TextureAtlas.LOCATION_PARTICLES.equals(atlas.location())) return;
      for (DustProfile profile : DustProfile.values()) {
         for (Size size : Size.values()) {
            if (!profile.supports(size)) continue;
            boolean mask = profile == DustProfile.WOOD || profile == DustProfile.FINES;
            sprites[profile.ordinal()][size.ordinal()] = loadFrames(atlas, profile, size, mask ? "neutral/" : "");
            if (profile == DustProfile.SAND || profile == DustProfile.ROCK || profile == DustProfile.SNOW) {
               neutral[profile.ordinal()][size.ordinal()] = loadFrames(atlas, profile, size, "neutral/");
            }
         }
      }
   }

   private static TextureAtlasSprite[] loadFrames(TextureAtlas atlas, DustProfile profile, Size size, String prefix) {
      var frames = new TextureAtlasSprite[DustProfile.FRAMES];
      for (int i = 0; i < frames.length; i++) {
         var id = ResourceLocation.fromNamespaceAndPath("true_impact", prefix + profile.texture(size, i));
         frames[i] = atlas.getSprite(id);
         if (frames[i].contents().name().equals(MissingTextureAtlasSprite.getLocation())) return null;
      }
      return frames;
   }

   // A recipe containing a stick or a wooden sound alone is insufficient for composite devices.
   static boolean timber(BlockState state, boolean vanilla) {
      return state.is(BlockTags.PLANKS) || state.is(BlockTags.LOGS) || state.is(BlockTags.BAMBOO_BLOCKS)
         || state.is(BlockTags.WOODEN_STAIRS) || state.is(BlockTags.WOODEN_SLABS) || state.is(BlockTags.WOODEN_FENCES)
         || state.is(BlockTags.WOODEN_DOORS) || state.is(BlockTags.WOODEN_TRAPDOORS)
         || vanilla && state.is(BlockTags.FENCE_GATES)
         || state.is(Blocks.BAMBOO_MOSAIC) || state.is(Blocks.BAMBOO_MOSAIC_STAIRS) || state.is(Blocks.BAMBOO_MOSAIC_SLAB);
   }

   static DustProfile profile(BlockState state) {
      if (state.is(BlockTags.CONCRETE_POWDER) || state.getBlock() instanceof ConcretePowderBlock) return DustProfile.POWDER;
      if (state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.SNOW) || state.is(Blocks.POWDER_SNOW)) return DustProfile.SNOW;
      if (state.is(BlockTags.SAND) || state.is(Blocks.SOUL_SAND)) return DustProfile.SAND;
      if (state.is(Tags.Blocks.GRAVELS) || state.is(Blocks.SUSPICIOUS_GRAVEL)) return DustProfile.GRAVEL;
      if (state.is(Blocks.DIRT_PATH) || state.is(Blocks.FARMLAND) || state.is(Blocks.SOUL_SOIL)) return DustProfile.DIRT;
      if (state.is(BlockTags.DIRT) && !state.is(Blocks.MOSS_BLOCK) && !state.is(Blocks.MUD)
         && !state.is(Blocks.MUDDY_MANGROVE_ROOTS)) return DustProfile.DIRT;
      return null;
   }

   static boolean ready(DustProfile profile, Size size) {
      return sprites[profile.ordinal()][size.ordinal()] != null;
   }

   ImpactDust(ClientLevel level, DustProfile profile, boolean match, double x, double y, double z, int color,
              FragmentMotion velocity, FragmentMotion acceleration, Size size, FragmentMotion surface, int charge,
              io.github.omegau371.trueimpact.ParticleSettings settings) {
      super(level, x, y, z);
      this.profile = profile;
      matched = (match || profile == DustProfile.SNOW) && neutral[profile.ordinal()][size.ordinal()] != null;
      this.size = size;
      this.surface = surface;
      this.charge = charge;
      escaping = surface != null;
      this.acceleration = acceleration;
      flip = random.nextBoolean();
      hasPhysics = false;
      lifetime = settings.ticks(profile.lifetime(size, random.nextInt(3)));
      // Vanilla quads take a half-width. Each authored pixel spans 1/16 block at every age.
      quadSize = size.pixels / 32.0F;
      setSize(quadSize, quadSize);
      setParticleSpeed(velocity.x(), velocity.y(), velocity.z());
      if (profile == DustProfile.REDSTONE) {
         updateCharge();
      } else if (profile == DustProfile.SNOW) {
         setColor(1F, 1F, 1F);
      } else {
         float light = (matched || profile == DustProfile.WOOD || profile == DustProfile.FINES ? 1F : 1.06F + random.nextFloat() * 0.18F) / 255;
         setColor(Math.min(1, (color >> 16 & 255) * light), Math.min(1, (color >> 8 & 255) * light),
            Math.min(1, (color & 255) * light));
      }
      setSprite((matched ? neutral : sprites)[profile.ordinal()][size.ordinal()][0]);
      setAlpha(opacity(0));
   }

   @Override
   public void tick() {
      xo = x;
      yo = y;
      zo = z;
      var frames = (matched ? neutral : sprites)[profile.ordinal()][size.ordinal()];
      if (++age >= lifetime || frames == null) {
         remove();
         return;
      }
      // Motion already includes the source's world-space point velocity. Avoid Sable's second kick in move().
      // Start the ground jet in contact with the surface, including at low render rates.
      // Moving sources keep their full inherited velocity right from the first tick.
      double step = surface != null && age == 1 ? 0.1 : surface != null && age == 2 ? 0.45 : 1;
      if (!advance(xd * step, yd * step, zd * step)) {
         remove();
         return;
      }
      xd = xd * profile.drag + acceleration.x() * profile.weight;
      yd = yd * profile.drag + acceleration.y() * profile.weight;
      zd = zd * profile.drag + acceleration.z() * profile.weight;
      if (charge > 0) updateCharge();
      setSprite(frames[DustProfile.frame(age, lifetime)]);
      setAlpha(opacity((float)age / lifetime));
   }

   private void updateCharge() {
      int rgb = RedStoneWireBlock.getColorForPower(RedstonePowder.cloudCharge(charge, age, lifetime));
      setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f);
   }

   private float opacity(float progress) {
      if (profile == DustProfile.FINES) return DustProfile.opacity(progress) * (size == Size.SMALL ? 0.56F : 0.84F);
      if (profile == DustProfile.WOOD) return DustProfile.opacity(progress) * 0.56F;
      if (profile == DustProfile.REDSTONE) return DustProfile.opacity(progress) * 0.74F;
      if (profile == DustProfile.SNOW) return DustProfile.opacity(progress) * 0.86F;
      return DustProfile.opacity(progress) * (profile == DustProfile.ROCK ? 0.68F : 1F);
   }

   // A swept ray also sees Sable plots. A plot hit is in storage coordinates, so never
   // assign its location to a world particle. No second inherited velocity is added.
   private BlockHitResult trace(Vec3 from, Vec3 to) {
      return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
         ClipContext.Fluid.NONE, CollisionContext.empty()));
   }

   private boolean advance(double dx, double dy, double dz) {
      Vec3 start = new Vec3(x, y, z);
      Vec3 end = start.add(dx, dy, dz);
      BlockHitResult hit = trace(start, end);
      if (hit.getType() == HitResult.Type.MISS) {
         // Once the squeezed plume clears the underside, carry some of its
         // remaining lateral speed upward instead of leaving it buried in the rim.
         if (escaping && age > 2 && profile == DustProfile.DIRT) {
            double normalSpeed = xd * surface.x() + yd * surface.y() + zd * surface.z();
            double tangent = Math.sqrt(Math.max(0, xd*xd + yd*yd + zd*zd - normalSpeed*normalSpeed));
            double lift = Math.max(0, 0.65 * tangent - normalSpeed);
            if (lift > 0) {
               xd = 0.75 * xd + surface.x() * lift;
               yd = 0.75 * yd + surface.y() * lift;
               zd = 0.75 * zd + surface.z() * lift;
            }
         }
         escaping = false;
         setPos(end.x, end.y, end.z);
         return true;
      }
      if (hit.getLocation().distanceToSqr(start) > start.distanceToSqr(end) + 1e-6) {
         // A collapsing floor can emit just inside a descending plate. Allow only
         // tangential escape along that initial interface, never travel through its thickness.
         if (!escaping || !hit.isInside()) return false;
         double dot = dx * surface.x() + dy * surface.y() + dz * surface.z();
         Vec3 slide = new Vec3(dx - dot * surface.x(), dy - dot * surface.y(), dz - dot * surface.z());
         Vec3 allowed = Entity.collideBoundingBox(null, slide,
            new AABB(x - .01, y, z - .01, x + .01, y + .02, z + .01), level, List.of());
         setPos(x + allowed.x, y + allowed.y, z + allowed.z);
         return true;
      }
      escaping = false;
      if (hit.isInside()) return false;
      // Stay on the incident side of a wall and let the next tick carry the dust along it.
      Vec3 at = hit.getLocation();
      var face = hit.getDirection();
      setPos(at.x + face.getStepX() * 0.002, at.y + face.getStepY() * 0.002, at.z + face.getStepZ() * 0.002);
      switch (face.getAxis()) {
         case X -> xd = 0;
         case Y -> yd = 0;
         case Z -> zd = 0;
      }
      return true;
   }

   @Override
   protected int getLightColor(float partialTick) {
      // These particles are already in world space. Sampling the plot again can turn
      // a sunlit cloud black when its centre is covered by the striking body.
      BlockPos pos = BlockPos.containing(x, y, z);
      int packed = level.hasChunkAt(pos) ? LevelRenderer.getLightColor(level, pos) : 0;
      int light = RedstonePowder.cloudCharge(charge, age, lifetime);
      return light > LightTexture.block(packed) ? LightTexture.pack(light, LightTexture.sky(packed)) : packed;
   }

   @Override
   public void render(VertexConsumer vertices, Camera camera, float partialTick) {
      // At grazing angles part of a large billboard can extend through a nearby wall.
      // Test only its own diagonal, once per tick, rather than casting back from the camera.
      if (quadSize >= 0.75F && lastCheck != age) {
         lastCheck = age;
         Vec3 start = new Vec3(x, y, z);
         Vec3 view = camera.getPosition().subtract(start);
         double length = view.length();
         double boundary = Math.min(length, quadSize * Math.sqrt(2));
         occluded = length > 1e-5 && trace(start, start.add(view.scale(boundary / length))).getType() == HitResult.Type.BLOCK;
      }
      if (!occluded) super.render(vertices, camera, partialTick);
   }

   @Override
   protected float getU0() {
      return flip ? super.getU1() : super.getU0();
   }

   @Override
   protected float getU1() {
      return flip ? super.getU0() : super.getU1();
   }

   @Override
   public ParticleRenderType getRenderType() {
      return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
   }
}
