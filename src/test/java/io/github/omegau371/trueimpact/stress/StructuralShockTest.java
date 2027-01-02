package io.github.omegau371.trueimpact.stress;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.physics.LoadCell;
import io.github.omegau371.trueimpact.stress.StructuralShock.Cell;
import java.util.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StructuralShockTest {
   @Test
   void equalThreeByThreeFaceLoadsBreakMoreSnowThanIce() {
      var contacts = new ArrayList<LoadCell>();
      for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
         contacts.add(new LoadCell(x, 0, z, 1.0 / 9, x, -1, z));
      }
      // Compare identical 27-cell cubes under the same work, independent of which body is the striker.
      var snow = StructuralShock.selectFailures(cube("snow_block"), 0, 0, 0, 10, 1350, 1, contacts);
      var ice = StructuralShock.selectFailures(cube("ice"), 0, 0, 0, 10, 1350, 1, contacts);
      assertTrue(snow.size() > ice.size(), "snow " + snow.size() + ", ice " + ice.size());
   }

   private static List<Cell> cube(String block) {
      var material = MaterialThresholdProfile.classify("minecraft:" + block);
      double work = MaterialThresholdProfile.threshold(material) * MaterialThresholdProfile.breakMultiplier(material);
      var cells = new ArrayList<Cell>();
      for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y < 3; y++) {
         cells.add(new Cell(x, y, z, material, true, work));
      }
      return cells;
   }

   private static List<Cell> buildHouse() {
      // 9x6x9 hollow house: stone foundation, wood walls, glass windows, non-full roof stairs,
      // and a central 3x3x3 heavy metal/stone reinforced core.
      List<Cell> cells = new ArrayList<>();
      for (int x = -4; x <= 4; x++) {
         for (int z = -4; z <= 4; z++) {
            // Stone foundation floor (y = 0)
            cells.add(new Cell(x, 0, z, MaterialClass.STONE, true, 500));
            boolean wall = Math.abs(x) == 4 || Math.abs(z) == 4;
            if (wall) {
               for (int y = 1; y <= 4; y++) {
                  boolean window = y == 2 && (Math.abs(x) == 2 || Math.abs(z) == 2);
                  cells.add(new Cell(x, y, z, window ? MaterialClass.BRITTLE : MaterialClass.WOOD, !window, window ? 45 : 100));
               }
            }
            // Non-full sloped wooden roof tiles (y = 5..6)
            if (Math.abs(x) <= 4 && Math.abs(z) <= 4 && (Math.abs(x) == 4 || Math.abs(z) == 4 || Math.abs(x) == 3 || Math.abs(z) == 3)) {
               cells.add(new Cell(x, 5, z, MaterialClass.WOOD, false, 100));
            }
         }
      }
      // Thick 3x3x3 heavy reinforced iron core in the middle (y = 1..3)
      for (int x = -1; x <= 1; x++) {
         for (int y = 1; y <= 3; y++) {
            for (int z = -1; z <= 1; z++) {
               cells.add(new Cell(x, y, z, MaterialClass.METAL, true, 1800));
            }
         }
      }
      return cells;
   }

   @Test
   void lowSpeedDrivingAndSmallBlocksNeverTriggerWholeStructureShock() {
      var house = buildHouse();
      assertTrue(StructuralShock.selectFailures(house, 0, 0, 0, 4.5, 8000, 1.0).isEmpty(), "low speed must never shatter");
      assertTrue(StructuralShock.selectFailures(house, 0, 0, 0, 18.0, 400, 1.0).isEmpty(), "low energy must never shatter");
      assertTrue(StructuralShock.selectFailures(house.subList(0, 8), 0, 0, 0, 30.0, 50000, 1.0).isEmpty(), "tiny structures skipped");
   }

   @Test
   void highSpeedHouseCrashShattersGlassRoofAtJointsWhilePreservingHeavyCore() {
      var house = buildHouse();
      var failed = StructuralShock.selectFailures(house, -4, 1, 0, 24.0, 45000, 1.0);
      assertFalse(failed.isEmpty(), "severe house crash must shatter weak components");
      assertTrue(failed.size() < house.size() * 0.65, "thick surviving pieces must remain to detach as 3D chunks");

      long totalGlass = house.stream().filter(c -> c.material() == MaterialClass.BRITTLE).count();
      long brokenGlass = failed.stream().filter(c -> c.material() == MaterialClass.BRITTLE).count();
      long totalRoof = house.stream().filter(c -> !c.fullCube() && c.material() == MaterialClass.WOOD).count();
      long brokenRoof = failed.stream().filter(c -> !c.fullCube() && c.material() == MaterialClass.WOOD).count();
      long totalMetal = house.stream().filter(c -> c.material() == MaterialClass.METAL).count();
      long brokenMetal = failed.stream().filter(c -> c.material() == MaterialClass.METAL).count();

      assertTrue(brokenGlass >= totalGlass * 0.8, "almost all windows should shatter on crash (" + brokenGlass + "/" + totalGlass + ")");
      assertTrue(brokenRoof >= totalRoof * 0.5, "fragile roof stairs/eaves should heavily break (" + brokenRoof + "/" + totalRoof + ")");
      assertTrue(brokenMetal < totalMetal * 0.2, "heavy reinforced metal core should mostly survive (" + brokenMetal + "/" + totalMetal + ")");
   }

   @Test
   void wallsCannotTransmitAcrossAirAndZeroDamageDisablesShock() {
      var house = buildHouse();
      Cell loose = new Cell(6, 2, 0, MaterialClass.BRITTLE, false, 45);
      house.add(loose);
      var broken = StructuralShock.selectFailures(house, 0, 0, 0, 24, 45000, 1);
      assertFalse(broken.contains(loose));
      assertTrue(StructuralShock.selectFailures(house, 0, 0, 0, 24, 45000, 0).isEmpty());
      assertTrue(StructuralShock.selectFailures(house, 0, 0, 0, 24, 45000, Double.NaN).isEmpty());
      assertTrue(StructuralShock.soilReaction(45000, 0.8) > StructuralShock.soilReaction(45000, 0));
   }

   @Test
   void tangentialMotionDoesNotTriggerCollapse() {
      var motion = new io.github.omegau371.trueimpact.physics.RigidMotion(0,0,0,60,-2,0,0,0,0);
      var event = new io.github.omegau371.trueimpact.damage.DeferredSublevelDamageEvent(
         0,"world",1,0,0,0,45000,0,-1,0,0,0,0,0,-1,0,30,-1,0,0,0,motion,List.of(),true);
      assertEquals(2.0, StructuralShock.effectiveCrashSpeed(event));
   }

   @Test
   void loadedJointFailsBeforeStraightBeamRegardlessOfTranslation() {
      for (int offset : new int[]{0, 77, -49}) {
         var frame = new ArrayList<Cell>();
         for (int x = -6; x <= 6; x++) frame.add(new Cell(offset+x,3,0,MaterialClass.WOOD,true,100));
         for (int y = 0; y < 3; y++) frame.add(new Cell(offset,y,0,MaterialClass.WOOD,true,100));
         var broken = StructuralShock.selectFailures(frame, offset,0,0,18,3000,1);
         assertTrue(broken.contains(frame.get(6)));
         assertFalse(broken.contains(frame.get(3)));
         assertFalse(broken.contains(frame.get(9)));
      }
   }

   @Test
   void roofAndFoundationAreNotPartOfTheTimberGrain() {
      var cells = new ArrayList<Cell>();
      for (int x = -3; x <= 3; x++) {
         cells.add(new Cell(x,0,0,MaterialClass.STONE,true,500));
         cells.add(new Cell(x,5,0,MaterialClass.WOOD,false,100));
      }
      for (int y = 1; y <= 4; y++) cells.add(new Cell(0,y,0,MaterialClass.WOOD,true,100,12));
      var broken = StructuralShock.selectFailures(cells,0,0,0,24,3600,1);
      assertTrue(broken.contains(cells.get(14)));
      assertFalse(broken.contains(cells.get(15)));
      assertFalse(broken.contains(cells.get(16)));
      assertTrue(broken.contains(cells.get(17)));
   }
}
