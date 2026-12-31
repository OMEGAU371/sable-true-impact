package io.github.omegau371.trueimpact.stress;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;

class ImpactBudgetTest {
    @Test void splitReserveAndPenetrationCannotBothUseTheSameJoules() {
        double reserve = ImpactBudget.reserve(10000,2);
        assertEquals(400,reserve);
        double shear = 600;
        double consumed = ImpactBudget.consumed(5000,2100,1400,1500);
        assertEquals(5500,10000-reserve-shear-consumed);
        assertEquals(0,ImpactBudget.excess(200,210));
        assertEquals(22,ImpactBudget.excess(222,200));
        assertThrows(IllegalArgumentException.class,()-> ImpactBudget.consumed(100,75,50,0));
        assertThrows(IllegalArgumentException.class,()-> ImpactBudget.consumed(100,10,10,Double.NaN));
    }

    @Test void localBranchCannotCloneTheSeed() {
        var failed = StressPropagator.propagate(0,0,0,10,
            (x,y,z)->Math.abs(x)+Math.abs(y)+Math.abs(z)==1 ? MaterialClass.BRITTLE : null,5);
        assertTrue(failed.isEmpty());
    }

    @Test void workLeftAfterBreakingGlassCanBreakASecondPane() {
        var failed = StressPropagator.propagate(0,0,0,100,
            (x,y,z)->x>0 && x<=2 && y==0 && z==0 ? MaterialClass.BRITTLE : null,5);
        assertEquals(2,failed.size());
    }

    @Test void independentlyCountedEnergyBalancesOnRandomCyclicStructures() {
        var random = new java.util.Random(463729);
        for (int test=0; test<500; test++) {
            var cells = new java.util.ArrayList<StructuralShock.Cell>();
            for (int x=-3;x<=3;x++) for (int y=0;y<5;y++) for (int z=-3;z<=3;z++) {
                if ((x!=0 || y!=0 || z!=0) && random.nextDouble() < .3) continue;
                var m = MaterialClass.values()[random.nextInt(MaterialClass.values().length)];
                cells.add(new StructuralShock.Cell(x,y,z,m,random.nextBoolean(),5+random.nextDouble()*500));
            }
            double input = 1+random.nextDouble()*100000;
            var result = ImpactWave.solve(cells,0,0,0,random.nextDouble(),1,0,30,input,1,java.util.List.of());
            assertEquals(input,result.dissipatedJ()+result.residualJ()+result.fractureJ(),1e-7);
            assertEquals(result.failures().size(),new java.util.HashSet<>(result.failures()).size());
        }
    }
}
