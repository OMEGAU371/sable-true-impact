package io.github.omegau371.trueimpact.stress;

import static io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.omegau371.trueimpact.stress.SupportStress.Cell;
import io.github.omegau371.trueimpact.stress.SupportStress.Mode;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class JointReinforcementTest {
   private static final double EPS = 1e-9;

   @Test void coatingOneOfThreeCraneRootFacesLeavesTwoUntouchedAndChangesTheNextFailure() {
      var cells = new ArrayList<Cell>();
      for (int x=0; x<=2; x++) for (int z=-1; z<=1; z++)
         cells.add(new Cell(x,0,z,x == 2 ? 30 : 0,100,WOOD,x == 0));
      var bare = SupportStress.sample(cells,0,-10,0,1);
      var root = bare.critical();
      assertEquals(Mode.BENDING, root.mode());
      assertEquals(1.44, root.ratio(), EPS);
      for (int type : List.of(1,2)) {
         JointReinforcement glue = (x,y,z,axis) -> axis == 0 && x == 0 && z == root.low().z() ? type : 0;
         var read = SupportStress.sample(cells,0,-10,0,1,glue.inspection());
         assertEquals(read.peak(),SupportStress.solve(cells,0,-10,0,1,glue));
         assertNotEquals(root.low().z(), read.critical().low().z());
         assertEquals(root.ratio(), read.critical().ratio(), EPS);
         assertEquals(bare.joints().size(), read.joints().size());
         for (int i=0; i<read.joints().size(); i++) {
            var j = read.joints().get(i);
            if (bare.joints().get(i) != root) assertEquals(bare.joints().get(i),j);
            else {
               assertEquals(root.loadN(),j.loadN(),EPS);
               assertEquals(root.momentNm(),j.momentNm(),EPS);
               assertEquals(root.demandJ(),j.demandJ(),EPS);
               assertEquals(150,j.capacityJ(),EPS);
               assertEquals(.96,j.ratio(),EPS);
            }
         }
      }
   }

   @Test void creativeEndpointsRemainVisibleToInspectionAndPassLoadsOnToAnUnprotectedCell() {
      var cells = List.of(new Cell(0,0,0,0,100,WOOD,true), new Cell(1,0,0,0,100,WOOD,false),
                          new Cell(2,0,0,100,120,WOOD,false));
      JointReinforcement glue = (x,y,z,axis) -> x == 0 && y == 0 && z == 0 && axis == 0 ? 3 : 0;
      var bare = SupportStress.sample(cells,0,-10,0,1);
      assertEquals(bare,SupportStress.sample(cells,0,-10,0,1,glue.inspection()));
      assertTrue(glue.protects(cells.get(0)));
      assertTrue(glue.protects(cells.get(1)));
      assertFalse(glue.protects(cells.get(2)));
      var peak = SupportStress.solve(cells,0,-10,0,1,glue);
      assertEquals(cells.get(2),peak.cell());
      assertEquals(cells.get(1),peak.other());
      assertEquals(120,peak.capacityJ(),EPS);
      assertTrue(peak.ratio()>1);
   }

   @Test void compressedAndGroundFacesDoNotGetGlueStrength() {
      var stack = List.of(new Cell(0,0,0,0,100,WOOD,true),new Cell(0,1,0,100,100,WOOD,false));
      var bare = SupportStress.sample(stack,0,-10,0,1);
      assertEquals(Mode.COMPRESSION,bare.peak().mode());
      assertEquals(bare,SupportStress.sample(stack,0,-10,0,1,(JointReinforcement)(x,y,z,a)->2));
   }

   @Test void impactGainConsidersMaterialAreaAndDirectionOnlyOnce() {
      JointReinforcement glue = new JointReinforcement() {
         public int kind(int x,int y,int z,int axis) { return x == -1 && y == 6 && z == 2 && axis == 1 ? 2 : 0; }
         public double area(int x,int y,int z,int axis) { return .5; }
      };
      assertEquals(1.5,glue.impact(-1,6,2,2,WOOD,WOOD),EPS);
      assertEquals(1.5,glue.impact(-1,7,2,3,WOOD,WOOD),EPS);
      assertEquals(1,glue.impact(-1,6,2,0,WOOD,WOOD),EPS);
      assertEquals(1.125,glue.impact(-1,6,2,2,BRITTLE,WOOD),EPS);
      assertEquals(1.125,glue.impact(-1,7,2,3,WOOD,BRITTLE),EPS);
      assertEquals(1.05,glue.impact(-1,6,2,2,WOOD,SOFT_SOIL),EPS);
   }
}
