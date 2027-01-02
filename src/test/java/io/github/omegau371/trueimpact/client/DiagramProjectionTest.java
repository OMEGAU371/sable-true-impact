package io.github.omegau371.trueimpact.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DiagramProjectionTest {
    private static DiagramProjection front() {
        return new DiagramProjection(40, 40, new Quaternionf(), new Vector3d(0, .5, 5),
                new Matrix4f().ortho(-2, 2, -2, 2, .1f, 10), 0, 0, 0);
    }

    @Test
    void farPlotAndRotatedCameraUseTheSameLocalOrigin() {
        int plot = 40_000_000;
        var rotation = new Quaternionf().rotateY((float)Math.PI / 2);
        var camera = new Vector3d(plot + 5, 12, -plot);
        var projection = new Matrix4f().ortho(-2, 2, -2, 2, .1f, 10);
        var view = new DiagramProjection(88, 88, rotation, camera, projection, plot, 12, -plot);
        assertEquals(44, view.position(0, 0, 0).x, 1e-4);
        assertEquals(22, view.position(0, 1, 1).x, 1e-4);
        assertEquals(22, view.position(0, 1, 1).y, 1e-4);
        view.box(1, 0, 0, -1, 1, 1, 0);
        view.box(2, 0, 0, 0, 1, 1, 1);
        view.link(1, 2, 0);
        view.resolve(new double[]{.85});
        assertEquals(0, view.pick(44, 33));
        assertEquals(-1, view.pick(44, 55));
        assertEquals(new Vector3d(plot + 5, 12, -plot), camera);
    }

    @Test
    void aPartialFrontShapeHidesOnlyTheCoveredPartOfASeam() {
        var view = front();
        view.box(3, -.5, .5, 1, .5, 1, 2);
        view.box(1, -1, 0, 0, 0, 1, 1);
        view.box(2, 0, 0, 0, 1, 1, 1);
        view.link(1, 2, 0);
        view.resolve(new double[]{1.2});
        assertEquals(-1, view.seam(19, 18));
        assertEquals(-1, view.seam(20, 18));
        assertEquals(0, view.seam(19, 22));
        assertEquals(0, view.seam(20, 22));
        assertEquals(-1, view.seam(25, 22));
    }

    @Test
    void aCrossingFavorsTheHigherUtilizationAndIgnoresUnsampledNeighbors() {
        var view = front();
        view.box(1, -1, 0, 0, 0, 1, 1);
        view.box(2, 0, 0, 0, 1, 1, 1);
        view.box(3, 0, 1, 0, 1, 2, 1);
        view.box(4, -1, 1, 0, 0, 2, 1);
        view.link(1, 2, 0);
        view.link(2, 3, 1);
        view.resolve(new double[]{.85, 1.1});
        assertEquals(1, view.seam(20, 15));
        assertEquals(0, view.seam(20, 16));
        assertEquals(-1, view.seam(19, 12));
    }

    @Test
    void noteClipsWithoutWrappingOrCapturingThePointerOutsideIt() {
        var view = front();
        view.box(1, -2, -100, 0, -1.9, 100, 1);
        view.box(2, -1.9, -100, 0, 3, 100, 1);
        view.link(1, 2, 0);
        view.resolve(new double[]{1});
        assertEquals(0, view.pick(0, 0));
        assertEquals(0, view.pick(1, 39));
        assertEquals(-1, view.pick(-1, 0));
        assertEquals(-1, view.pick(1, 40));
        assertEquals(-1, view.pick(39, 0));
    }
}
