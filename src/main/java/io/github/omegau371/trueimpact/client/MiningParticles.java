package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.ParticleConfig;
import io.github.omegau371.trueimpact.ParticleSettings;
import io.github.omegau371.trueimpact.network.ImpactBurst;
import io.github.omegau371.trueimpact.platform.DistInfo;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;

/** The local player's tool only. Never sends packets, replaces vanilla particles or initiates a break. */
@EventBusSubscriber(modid = "true_impact", value = Dist.CLIENT)
public final class MiningParticles {
   private static final MiningProgress progress = new MiningProgress();
   private MiningParticles() {}

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public static void mine(LeftClickBlock event) {
      if (!event.getLevel().isClientSide() || event.getUseItem().isFalse() || event.getUseBlock().isFalse()) return;
      boolean start = event.getAction() == LeftClickBlock.Action.START;
      if (!start && event.getAction() != LeftClickBlock.Action.CLIENT_HOLD) return;
      var mc = Minecraft.getInstance();
      var level = mc.level;
      var player = mc.player;
      var side = event.getFace();
      if (player == null || player != event.getEntity() || player.isSpectator() || level == null || side == null) return;
      var settings = ParticleConfig.current();
      if (!settings.mining() || settings.density() == ParticleSettings.Density.OFF) return;
      BlockPos pos = event.getPos();
      var state = level.getBlockState(pos);
      if (state.isAir() || !state.shouldSpawnTerrainParticles() || state.liquid()) return;
      float delta = player.isCreative() ? 1 : state.getDestroyProgress(player, level, pos);
      int power = progress.sample(pos.asLong(), player.tickCount, start, delta);
      if (power == 0) return;
      Vec3 n = Vec3.atLowerCornerOf(side.getNormal());
      var point = mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(pos) && hit.getDirection() == side
         ? hit.getLocation() : pos.getCenter().add(n.scale(.5));
      if (DistInfo.isSableLoaded() && SableHit.emit(level, pos, state, point, n, power)) return;
      emit(state, point, n, Vec3.ZERO, power, 0);
   }

   private static void emit(BlockState state, Vec3 point, Vec3 normal, Vec3 velocity, int power, int flags) {
      var out = point.add(normal.scale(.046));
      ImpactParticles.mine(new ImpactBurst(state, out.x, out.y, out.z,
         (float) velocity.x, (float) velocity.y, (float) velocity.z,
         (float) normal.x, (float) normal.y, (float) normal.z, power, flags));
   }

   // Keep optional Sable types out of the event subscriber when Sable isn't installed.
   private static final class SableHit {
      static boolean emit(ClientLevel level, BlockPos pos, BlockState state, Vec3 point, Vec3 normal, int power) {
         var helper = dev.ryanhcode.sable.Sable.HELPER;
         var body = helper.getContaining(level, pos);
         if (body == null) return false;
         // The ray hit and face are in plot space. Velocity also takes the local point,
         // but returns its world velocity in blocks/second, including rotation.
         var pose = body.logicalPose();
         MiningParticles.emit(state, pose.transformPosition(point), pose.transformNormal(normal).normalize(),
            helper.getVelocity(level, body, point), power, ImpactBurst.MOVING);
         return true;
      }
   }
}
