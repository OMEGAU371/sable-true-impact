package io.github.omegau371.trueimpact.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A particle quad starts in XY, with its front facing +Z. Tilt around a local edge
 * after choosing the heading, so exactly one edge remains on the supporting face. */
record SurfacePose(Quaternionf facing, Quaternionf back, Vector3f normal, float rise) {
   static SurfacePose sample(int nx, int ny, int nz, int third, float heading, float incline) {
      float tilt = third == 0 ? 0 : incline(incline);
      Quaternionf facing = ny == 0
         ? new Quaternionf().rotationY((float)Math.atan2(nx, nz))
         : new Quaternionf().rotationX((float)(-ny * Math.PI / 2));
      facing.rotateZ(heading * (float)(Math.PI * 2)).rotateX(tilt);
      return of(facing, (float)Math.sin(tilt));
   }

   static float incline(float sample) {
      return (float)Math.toRadians(12 + 60 * sample);
   }

   static SurfacePose of(Quaternionf facing, float rise) {
      // A half turn around local Y reverses winding. Mirroring U at draw time
      // keeps each texel on the same point of the chip when seen from behind.
      Quaternionf back = new Quaternionf(-facing.z, facing.w, facing.x, -facing.y);
      return new SurfacePose(facing, back, facing.transformPositiveZ(new Vector3f()), rise);
   }

   boolean fromBehind(float relativeX, float relativeY, float relativeZ) {
      return normal.dot(relativeX, relativeY, relativeZ) > 0;
   }

   boolean flat() { return rise == 0; }
}
