package io.github.omegau371.trueimpact.client;

import java.util.Random;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurfacePoseTest {
   @Test void seeingTheBackKeepsEveryCornerInPlace() {
      var pose = SurfacePose.sample(0, 1, 0, 2, 0.23F, 0.74F);
      Vector3f n = pose.normal();
      assertTrue(pose.fromBehind(n.x, n.y, n.z));
      assertFalse(pose.fromBehind(-n.x, -n.y, -n.z));
      for (int x : new int[]{-1, 1}) {
         for (int y : new int[]{-1, 1}) {
            var front = pose.facing().transform(new Vector3f(x, y, 0));
            var back = pose.back().transform(new Vector3f(-x, y, 0));
            assertEquals(0, front.distance(back), 1e-5);
         }
      }
   }

   @Test void oneInThreeLiesFlatWithAllFourCornersOutsideEveryFace() {
      Random random = new Random(67);
      for (int[] face : new int[][]{{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}}) {
         var normal = new Vector3f(face[0],face[1],face[2]);
         int flat = 0;
         for (int i = 0; i < 300; i++) {
            var pose = SurfacePose.sample(face[0],face[1],face[2],i % 3,random.nextFloat(),random.nextFloat());
            if (pose.flat()) flat++;
            float dot = pose.facing().transform(new Vector3f(0,0,1)).dot(normal);
            if (pose.flat()) assertEquals(1, dot, 1e-5);
            else assertTrue(dot > 0.30 && dot < 0.98);
            for (int x = -1; x <= 1; x += 2) {
               for (int y = -1; y <= 1; y += 2) {
                  float height = pose.facing().transform(new Vector3f(x,y,0)).dot(normal) + pose.rise();
                  assertEquals(y < 0 ? 0 : 2 * pose.rise(), height, 1e-5);
               }
            }
         }
         assertEquals(100, flat);
      }
   }
}
