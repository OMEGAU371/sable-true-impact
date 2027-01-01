package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.GlueContour.Edge;
import io.github.omegau371.trueimpact.client.GlueContour.Bond;
import io.github.omegau371.trueimpact.client.GlueContour.Cell;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GlueContourTest {
    private static final Cell O = new Cell(0, 0, 0);
    private static final int EAST = 0, UP = 1, SOUTH = 2;

    private static List<Edge> outline(List<Bond> bonds) {
        return GlueContour.outline(GlueContour.groups(bonds));
    }

    private static Bond blue(Cell pos, int axis) {
        return new Bond(pos, pos.step(axis, 1), 1);
    }

    private static List<Bond> box(Cell origin, int width, int height, int depth) {
        var marks = new ArrayList<Bond>();
        for (int x=0; x<width; x++) for (int y=0; y<height; y++) for (int z=0; z<depth; z++) {
            var p = origin.offset(x,y,z);
            if (x+1 < width) marks.add(blue(p,EAST));
            if (y+1 < height) marks.add(blue(p,UP));
            if (z+1 < depth) marks.add(blue(p,SOUTH));
        }
        return marks;
    }

    @Test void twentyTwoPaintedSeamsHaveNoInternalGridLines() {
        var marks = box(O,5,3,1);
        assertEquals(22,marks.size());
        assertBox(outline(marks),5,3,1);
        assertBox(outline(box(O,2,3,4)),2,3,4);
    }

    private static void assertBox(List<Edge> edges, int width, int height, int depth) {
        assertEquals(4*(width+height+depth),edges.size());
        assertEquals(edges.size(),new HashSet<>(edges).size());
        int[] lengths = {width,height,depth};
        int[] segments = new int[3];
        for (var edge : edges) {
            int[] cell = {edge.pos().x(),edge.pos().y(),edge.pos().z()};
            float[] lo = {edge.x0(),edge.y0(),edge.z0()};
            float[] hi = {edge.x1(),edge.y1(),edge.z1()};
            int axes = 0;
            for (int i=0; i<3; i++) {
                if (lo[i] == hi[i]) {
                    assertTrue((cell[i] == 0 && lo[i] == -.508f)
                            || (cell[i] == lengths[i]-1 && lo[i] == .508f), () -> "Internal line "+edge);
                } else {
                    assertEquals(cell[i] == 0 ? -.508f : -.5f,lo[i]);
                    assertEquals(cell[i] == lengths[i]-1 ? .508f : .5f,hi[i]);
                    axes++;
                    segments[i]++;
                }
            }
            assertEquals(1,axes);
        }
        assertArrayEquals(new int[]{4*width,4*height,4*depth},segments);
    }

    @Test void lShapeHasAnInwardCornerUntilTheDiagonalCellIsPartOfTheGroup() {
        var inside = new Edge(O,1,.508f,.508f,-.508f,.508f,.508f,.508f);
        var elbow = outline(List.of(blue(O,EAST),blue(O,UP)));
        assertEquals(22,elbow.size());
        assertTrue(elbow.contains(inside));
        assertEquals(6,elbow.stream().filter(e -> e.z0()!=e.z1()).count());
        var closed = outline(List.of(blue(O,EAST),blue(O,UP),blue(O.step(EAST,1),UP)));
        assertFalse(closed.contains(inside));
        assertBox(closed,2,2,1);
    }

    @Test void allFourInsideCornersOfAnOpenWindowArePreserved() {
        var marks = new ArrayList<Bond>();
        for (int i=0; i<2; i++) {
            marks.add(blue(O.offset(i,0,0),EAST));
            marks.add(blue(O.offset(i,2,0),EAST));
            marks.add(blue(O.offset(0,i,0),UP));
            marks.add(blue(O.offset(2,i,0),UP));
        }
        var frame = outline(marks);
        assertEquals(40,frame.size());
        for (int x : new int[]{0,2}) for (int y : new int[]{0,2}) {
            float s = x==0 ? .508f : -.508f, t = y==0 ? .508f : -.508f;
            assertTrue(frame.contains(new Edge(O.offset(x,y,0),1,s,t,-.508f,s,t,.508f)));
        }
    }

    @Test void touchingPairsRequireARealPaintedConnectionAndIgnoreReversedDuplicates() {
        var pair = blue(O,EAST);
        var other = blue(O.step(UP,1),EAST);
        var split = outline(List.of(pair,other));
        assertEquals(32,split.size());
        assertEquals(split,outline(List.of(pair,other,pair,new Bond(pair.b(),pair.a(),1))));
        assertTrue(outline(List.of()).isEmpty());
        assertBox(outline(List.of(pair,other,blue(O,UP))),2,2,1);
    }

    @Test void overlappingTubesKeepTheirOwnEdgesAndColours() {
        var marks = List.of(blue(O,EAST),new Bond(O,O.step(UP,1),2),new Bond(O,O.step(SOUTH,-1),3));
        var together = outline(marks);
        for (var mark : marks) {
            var colour = together.stream().filter(e -> e.kind()==mark.kind()).toList();
            assertEquals(16,colour.size());
            assertEquals(outline(List.of(mark)),colour);
        }
    }

    @Test void farPlotCoordinatesNeverEnterFloatingPointGeometry() {
        var offset = new Cell(29_900_000,211,-29_900_000);
        var near = outline(box(O,5,3,1));
        var far = outline(box(offset,5,3,1));
        assertEquals(near,far.stream().map(e -> new Edge(e.pos().offset(-offset.x(),-offset.y(),-offset.z()),e.kind(),
                e.x0(),e.y0(),e.z0(),e.x1(),e.y1(),e.z1())).toList());
    }
}
