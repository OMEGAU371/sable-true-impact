package io.github.omegau371.trueimpact.stress;

import static org.junit.jupiter.api.Assertions.*;

import io.github.omegau371.trueimpact.stress.SectionShear.Cell;
import io.github.omegau371.trueimpact.stress.SectionShear.Load;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SectionShearTest {
    private static List<Cell> beam(int axis, int width, int weak, double endMass) {
        List<Cell> cells = new ArrayList<>();
        for (int i=-12; i<=12; i++) {
            for (int j=0; j<width; j++) {
                int[] xyz = new int[3];
                xyz[axis] = i;
                xyz[(axis+1)%3] = j;
                cells.add(new Cell(xyz[0],xyz[1],xyz[2], Math.abs(i)>10 ? endMass : 1,
                        weak==i ? 180 : 28000));
            }
        }
        return cells;
    }

    private static Load load(int axis, boolean axial, boolean both, double force) {
        double[] normal={0,0,0}, low={0,0,0}, high={1,1,1};
        normal[axial ? axis : (axis+1)%3] = 1;
        low[axis]=-12;
        high[axis]=both ? 12 : -10;
        return new Load(force,normal,low,high);
    }

    @Test void selectsOnlyWeakJointOnEveryAxis() {
        for(int a=0; a<3; a++) {
            var result=SectionShear.select(beam(a,1,2,50), load(a,false,false,50000),36000);
            assertNotNull(result);
            assertEquals(a,result.axis());
            assertEquals(2,result.plane());
            assertEquals(1,result.cells().size());
        }
    }

    @Test void unbalancedEndsReduceTransmittedLoad() {
        var cells=beam(0,1,0,100);
        cells.removeIf(c->c.x()>10);
        assertNull(SectionShear.select(cells,load(0,false,false,50000),36000));
    }

    @Test void axialAndDistributedSupportDoNotCutTheNeck() {
        var cells=beam(0,1,0,50);
        assertNull(SectionShear.select(cells,load(0,true,false,50000),36000));
        assertNull(SectionShear.select(cells,load(0,false,true,50000),36000));
    }

    @Test void noCutOnRigidBeamOrThickSection() {
        var load=load(0,false,false,50000);
        assertNull(SectionShear.select(beam(0,1,99,50),load,36000));
        assertNull(SectionShear.select(beam(0,9,0,50),load,36000));
    }

    @Test void rejectsGapsAndUnbreakableJoints() {
        var cells=beam(0,1,0,50);
        cells.removeIf(c->c.x()==1);
        var load=load(0,false,false,50000);
        assertNull(SectionShear.select(cells,load,36000));
        cells.add(new Cell(1,0,0,1,28000));
        cells.add(new Cell(0,1,0,1,Double.POSITIVE_INFINITY));
        assertNull(SectionShear.select(cells,load,36000));
    }

    @Test void workLimitedByBothForceAndAvailableImpactEnergy() {
        var cells=beam(0,1,0,50);
        var load=load(0,false,false,50000);
        assertEquals(120,SectionShear.select(cells,load,1200).workJ(),1e-9);
        assertNull(SectionShear.select(cells,load,20));
        assertNull(SectionShear.select(cells,load(0,false,false,100),36000));
        assertNull(SectionShear.select(cells,load,Double.NaN));
    }
}
