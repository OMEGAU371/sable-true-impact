package io.github.omegau371.trueimpact.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Fixed visual pose for a solid chip on honey. Physics stays on the inset collision box. */
record HoneyAttachment(BlockPos anchor, BlockPos lightPos, Vec3 point, Direction face) {
   static HoneyAttachment on(BlockPos anchor, Direction face, Vec3 contact) {
      // The translucent outer shell fills the block, unlike the 14 x 15 x 14 collision shape.
      int nx = face.getStepX(), ny = face.getStepY(), nz = face.getStepZ();
      double distance = 0.5 + GroundDrop.plane();
      Vec3 point = new Vec3(
         nx == 0 ? contact.x : anchor.getX() + 0.5 + nx * distance,
         ny == 0 ? contact.y : anchor.getY() + 0.5 + ny * distance,
         nz == 0 ? contact.z : anchor.getZ() + 0.5 + nz * distance);
      return new HoneyAttachment(anchor, anchor.relative(face), point, face);
   }
}
