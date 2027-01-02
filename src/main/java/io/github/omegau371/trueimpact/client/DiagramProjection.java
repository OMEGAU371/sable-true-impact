package io.github.omegau371.trueimpact.client;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.Arrays;
import org.joml.Matrix4d;
import org.joml.Matrix4fc;
import org.joml.Quaterniond;
import org.joml.Quaternionfc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * Small orthographic ID buffer in diagram pixels. A seam is visible only where its two
 * endpoints touch in the frontmost layer. No readback of Simulated's GL framebuffer.
 */
final class DiagramProjection {
    private final int width, height;
    private final Matrix4d transform;
    private final int[] owner, seams;
    private final double[] depth;
    // Adjacent voxel IDs have highly correlated bits. A mixed 64-bit hash also
    // avoids boxing pairs while sampling the two visible edges at each pixel.
    private final Long2IntOpenHashMap links = new Long2IntOpenHashMap();

    DiagramProjection(int width, int height, Quaternionfc orientation, Vector3dc camera, Matrix4fc projection,
                      int centerX, int centerY, int centerZ) {
        this.width = width;
        this.height = height;
        // Camera is in embedded plot coordinates. Subtract at double precision before
        // rotating, or individual blocks disappear at Sable's distant plot addresses.
        transform = new Matrix4d().translate(width * .5, height * .5, 0)
                .scale(width * .5, height * -.5, 1).mul(new Matrix4d(projection))
                .rotate(new Quaterniond(orientation).invert())
                .translate(centerX - camera.x(), centerY - camera.y(), centerZ - camera.z());
        owner = new int[width * height];
        seams = new int[owner.length];
        depth = new double[owner.length];
        Arrays.fill(depth, Double.POSITIVE_INFINITY);
        Arrays.fill(seams, -1);
    }

    Vector3d position(double x, double y, double z) {
        return transform.transformPosition(x, y, z, new Vector3d());
    }

    void box(int id, double x0, double y0, double z0, double x1, double y1, double z1) {
        var origin = position(x0, y0, z0);
        var dx = transform.transformDirection(x1 - x0, 0, 0, new Vector3d());
        var dy = transform.transformDirection(0, y1 - y0, 0, new Vector3d());
        var dz = transform.transformDirection(0, 0, z1 - z0, new Vector3d());
        side(id, origin, dx, dy, dz);
        side(id, origin, dy, dz, dx);
        side(id, origin, dz, dx, dy);
    }

    private void side(int id, Vector3d origin, Vector3d u, Vector3d v, Vector3d offset) {
        double area = u.x * v.y - u.y * v.x;
        if (Math.abs(area) < 1e-5) return;
        // Negative winding faces the camera because the GUI's Y axis points down.
        var p = area < 0 ? offset.add(origin, new Vector3d()) : origin;
        int x0 = Math.max(0, (int)Math.floor(p.x + Math.min(0, u.x) + Math.min(0, v.x)));
        int y0 = Math.max(0, (int)Math.floor(p.y + Math.min(0, u.y) + Math.min(0, v.y)));
        int x1 = Math.min(width, (int)Math.ceil(p.x + Math.max(0, u.x) + Math.max(0, v.x)));
        int y1 = Math.min(height, (int)Math.ceil(p.y + Math.max(0, u.y) + Math.max(0, v.y)));
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            double dx = x + .5 - p.x, dy = y + .5 - p.y;
            double a = (dx * v.y - dy * v.x) / area;
            double b = (dy * u.x - dx * u.y) / area;
            if (a < 0 || a > 1 || b < 0 || b > 1) continue;
            int i = y * width + x;
            double z = p.z + u.z * a + v.z * b;
            if (z >= -1 && z <= 1 && z < depth[i]) {
                depth[i] = z;
                owner[i] = id;
            }
        }
    }

    void link(int low, int high, int face) {
        if (low > 0 && high > 0) links.put(key(low, high), face);
    }

    private static long key(int a, int b) {
        return ((long)Math.min(a, b) << 32) | Math.max(a, b);
    }

    void resolve(double[] ratios) {
        for (int i = 0; i < owner.length; i++) {
            if (owner[i] == 0) continue;
            if ((i + 1) % width != 0) edge(i, i + 1, ratios);
            if (i + width < owner.length) edge(i, i + width, ratios);
        }
    }

    private void edge(int a, int b, double[] ratios) {
        if (owner[b] == 0 || owner[a] == owner[b]) return;
        int face = links.getOrDefault(key(owner[a], owner[b]), -1);
        if (face < 0) return;
        if (seams[a] < 0 || ratios[face] > ratios[seams[a]]) seams[a] = face;
        if (seams[b] < 0 || ratios[face] > ratios[seams[b]]) seams[b] = face;
    }

    int seam(int x, int y) {
        return seams[y * width + x];
    }

    int pick(int mouseX, int mouseY) {
        if (mouseX < 0 || mouseX >= width || mouseY < 0 || mouseY >= height) return -1;
        int result = -1, best = 10;
        for (int y = Math.max(0, mouseY - 3); y <= Math.min(height - 1, mouseY + 3); y++) {
            for (int x = Math.max(0, mouseX - 3); x <= Math.min(width - 1, mouseX + 3); x++) {
                int distance = (x - mouseX) * (x - mouseX) + (y - mouseY) * (y - mouseY);
                if (distance < best && seam(x, y) >= 0) {
                    best = distance;
                    result = seam(x, y);
                }
            }
        }
        return result;
    }
}
