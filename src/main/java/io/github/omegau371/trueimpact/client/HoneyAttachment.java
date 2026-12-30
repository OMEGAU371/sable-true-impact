package io.github.omegau371.trueimpact.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Fixed visual pose for a solid chip on honey. Physics stays on the inset collision box. */
record HoneyAttachment(BlockPos anchor, BlockPos lightPos, Vec3 centre, Quaternionf facing) {
   static HoneyAttachment on(BlockPos anchor, Direction face, Vec3 contact, float roll) {
      // The translucent outer shell fills the block, unlike the 14 x 15 x 14 collision shape.
      // Keep the entire quad parallel to and just outside that shell, including at grazing angles.
      int nx = face.getStepX(), ny = face.getStepY(), nz = face.getStepZ();
      double distance = 0.5 + GroundDrop.plane();
      Vec3 centre = new Vec3(
         nx == 0 ? contact.x : anchor.getX() + 0.5 + nx * distance,
         ny == 0 ? contact.y : anchor.getY() + 0.5 + ny * distance,
         nz == 0 ? contact.z : anchor.getZ() + 0.5 + nz * distance);
      Quaternionf rotation = ny == 0
         ? new Quaternionf().rotationY((float)Math.atan2(nx, nz))
         : new Quaternionf().rotationX((float)(-ny * Math.PI / 2));
      return new HoneyAttachment(anchor, anchor.relative(face), centre, rotation.rotateZ(roll));
   }
}
