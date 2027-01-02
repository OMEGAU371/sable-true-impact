package io.github.omegau371.trueimpact.stress;

import io.github.omegau371.trueimpact.glue.GlueRule;
import io.github.omegau371.trueimpact.physics.LoadCell;
import io.github.omegau371.trueimpact.stress.StructuralShock.Cell;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass.WOOD;
import static io.github.omegau371.trueimpact.glue.GlueRule.*;
import static org.junit.jupiter.api.Assertions.*;

class CreativeProtectionTest {
    // One creative seam in +Z. Both endpoints have independent material failure checks.
    private record Coating(int atX, GlueRule rule) implements JointReinforcement {
        public int kind(int x, int y, int z, int axis) {
            return x == atX && y == 0 && z == 0 && axis == 2 ? 3 : 0;
        }
        public boolean protectedAt(int x, int y, int z, int type, double incidentJ) {
            return protectedAt(x,y,z) && rule.protects(type,incidentJ);
        }
    }

    @Test void weightProtectionIsIndependentOfAllThreeEnergyChecksAndDoesNotHideLoads() {
        var cells = List.of(new SupportStress.Cell(0,0,0,0,100,WOOD,true),
                new SupportStress.Cell(0,0,1,100,100,WOOD,false));
        var bare = SupportStress.solve(cells,0,-10,0,1);
        assertNotNull(bare);
        assertTrue(bare.ratio()>1);
        var weight = new Coating(0,new GlueRule(false,1,WEIGHT));
        assertNull(SupportStress.solve(cells,0,-10,0,1,weight));
        assertEquals(bare,SupportStress.solve(cells,0,-10,0,1,weight.inspection()));
        var impulses = new Coating(0,new GlueRule(true,0,DIRECT|SHEAR|SHOCK|DETACH));
        assertEquals(bare,SupportStress.solve(cells,0,-10,0,1,impulses));
    }

    @Test void shearUsesTheOriginalStrandShareAndReturnsUnspentWork() {
        var beam = new ArrayList<SectionShear.Cell>();
        for (int x=-12;x<=12;x++) for (int y=0;y<2;y++)
            beam.add(new SectionShear.Cell(x,y,0,Math.abs(x)>10?50:1,x==0?180:28000,WOOD));
        var load = new SectionShear.Load(50000,new double[]{0,1,0},new double[]{-12,0,0},new double[]{-10,1,1});
        var bare = SectionShear.select(beam,load,2000);
        assertEquals(200,bare.workJ());
        var shield = new Coating(0,new GlueRule(false,100,SHEAR));
        for (double work : new double[]{1980,2000}) {
            var cut = SectionShear.select(beam,load,work,shield);
            assertEquals(1,cut.cells().size());
            assertEquals(1,cut.cells().getFirst().y());
            assertEquals(work/20,cut.incidentJ());
            assertEquals(work/20,cut.workJ());
        }
        assertEquals(SectionShear.select(beam,load,2020),SectionShear.select(beam,load,2020,shield));
        assertEquals(bare,SectionShear.select(beam,load,2000,new Coating(0,new GlueRule(true,0,DIRECT|SHOCK))));
    }

    @Test void mergingWaveBranchesUseTheCombinedIncidentPulseWithoutCountingTheEchoTwice() {
        var cells = List.of(new Cell(-1,0,0,WOOD,true,5000),new Cell(0,0,0,WOOD,true,10),
                new Cell(1,0,0,WOOD,true,5000));
        var contacts = List.of(new LoadCell(-1,0,0,.5,0,0,0),new LoadCell(1,0,0,.5,0,0,0));
        // Each source sends 94.5 J. The centre is a 61 J failure, not a 61 J incident.
        for (var rule : List.of(new GlueRule(false,189,SHOCK),new GlueRule(false,188,SHOCK),
                new GlueRule(true,0,DIRECT|SHEAR),DEFAULT)) {
            var arrivals = new ArrayList<Double>();
            var wave = ImpactWave.solve(cells,0,0,0,0,1,0,100,200,1,contacts,new Coating(0,rule),
                    (cell,joules) -> arrivals.add(joules));
            assertEquals(200,wave.fractureJ()+wave.residualJ()+wave.dissipatedJ(),1e-9);
            if (rule.protects(SHOCK,189)) {
                assertTrue(arrivals.isEmpty());
                assertTrue(wave.failures().isEmpty());
                assertEquals(0,wave.fractureJ());
            } else {
                assertEquals(List.of(189.0),arrivals);
                assertEquals(List.of(cells.get(1)),wave.failures());
                assertEquals(61,wave.fractureJ(),1e-9);
            }
        }
    }

    @Test void secondaryFracturesCompareTheFrontierWorkBeforeSubtractingAnyCost() {
        StressPropagator.BlockSampler beam = (x,y,z) -> x>=0 && x<=2 && y==0 && z==0 ? WOOD : null;
        var shield = new Coating(2,new GlueRule(false,15,SHOCK));
        assertTrue(StressPropagator.propagateWithWork(0,0,0,60,beam,3,1,0,0,shield).isEmpty());
        var work = StressPropagator.propagateWithWork(0,0,0,64,beam,3,1,0,0,shield);
        assertEquals(1,work.size());
        assertEquals(16,work.getFirst().incidentJ(),1e-9);
        assertEquals(10.5,work.getFirst().joules(),1e-9);
    }
}
