package io.github.omegau371.trueimpact.stress;

import io.github.omegau371.trueimpact.damage.MaterialThresholdProfile.MaterialClass;
import io.github.omegau371.trueimpact.glue.GlueRule;
import io.github.omegau371.trueimpact.physics.LoadCell;
import io.github.omegau371.trueimpact.stress.StructuralShock.Cell;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ObjDoubleConsumer;

/**
 * Two bounded sweeps of a face-connected contact graph. A round advances one
 * voxel, not one server tick. Each interface splits its incident work into a
 * forward pulse and an echo. Echoes traverse only surviving return paths.
 */
public final class ImpactWave {
    private final JointReinforcement glue;
    private final ObjDoubleConsumer<Cell> onFailure;

    private ImpactWave(JointReinforcement glue, ObjDoubleConsumer<Cell> onFailure) {
        this.glue = glue;
        this.onFailure = onFailure;
    }

    public record Result(List<Cell> failures, double fractureJ, double dissipatedJ, double residualJ, int rounds) {}

    private static final int[][] FACES = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
    private static final int MAX_DEPTH = 48;

    private static final class Node {
        final Cell cell;
        final Node[] links = new Node[6];
        final double impedance;
        int depth = -1, supports;
        double load = 1, pulse, echo, cost, relief;
        boolean broken;

        Node(Cell cell) {
            this.cell = cell;
            // Relative impedance for scattering, not a second fracture threshold.
            impedance = switch (cell.material()) {
                case SOFT_SOIL -> 0.45;
                case WOOD -> 1;
                case GENERIC -> 1.3;
                case BRITTLE -> 1.6;
                case STONE -> 2;
                case METAL -> 3;
                case HIGH_STRENGTH -> 4;
            };
        }

        void resolveSection(double scale) {
            int mask = 0, fibres = 0, matching = 0;
            for (int k = 0; k < links.length; k++) {
                Node n = links[k];
                if (n == null) continue;
                mask |= 1 << k;
                if (n.cell.kind() == cell.kind()) matching++;
                if (n.cell.axisMask() == cell.axisMask()) fibres |= 1 << k;
                if (n.depth < depth) supports++;
            }
            int degree = Integer.bitCount(mask);
            boolean straight = mask == 3 || mask == 12 || mask == 48;
            boolean panel = mask == 15 || mask == 51 || mask == 60;
            double section = !cell.fullCube() ? 0.42 : straight ? 5 : degree >= 5 ? 2.6 : 1;
            if (cell.axisMask() != 0) section = (fibres & cell.axisMask()) == cell.axisMask() ? 9 : 0.65;
            else if (panel && cell.material() != MaterialClass.BRITTLE) section = 2.2;
            cost = cell.breakThresholdJ() * section * BondStrength.factor(degree, matching) / scale;
            // Back-project tributary mass once. It weights the partition of joules,
            // never adds energy to a junction where multiple paths meet.
            for (Node n : links) if (n != null && n.depth < depth) n.load += load / supports;
        }
    }

    private final List<Cell> failures = new ArrayList<>();
    private double fracture, damping, runoff;

    private double absorb(Node node, double incoming, double drive) {
        double intensity = drive * Math.sqrt(Math.min(16, node.load) / Math.max(1, node.supports));
        double cost = JointReinforcement.fractureCost(node.cost, incoming, node.relief);
        if (!node.broken && failures.size() < StructuralShock.MAX_BREAKS_PER_SHOCK
                && cost > 0 && cost <= Math.min(incoming, intensity)) {
            // The frontier has pooled every branch. A returning echo may include the very
            // same joules, so count the larger local pulse once, never their sum.
            double incidentJ = Math.max(node.pulse, incoming);
            Cell c = node.cell;
            if (glue == null || !glue.protectedAt(c.lx(), c.ly(), c.lz(), GlueRule.SHOCK, incidentJ)) {
                if (onFailure != null) onFailure.accept(c, incidentJ);
                node.broken = true;
                failures.add(node.cell);
                fracture += cost;
                incoming -= cost;
            }
        }
        double loss = incoming * switch (node.cell.material()) {
            case SOFT_SOIL -> 0.36;
            case WOOD -> 0.055;
            case METAL, HIGH_STRENGTH -> 0.018;
            default -> 0.04;
        };
        damping += loss;
        return incoming - loss;
    }

    private static double relief(JointReinforcement glue, Node n, Node to, int i, double work) {
        Cell c = n.cell;
        return JointReinforcement.relief(work,
            glue.impact(c.lx(), c.ly(), c.lz(), i, c.material(), to.cell.material(), c.fullCube() && to.cell.fullCube()));
    }

    private void send(Node n, double energy, double[] directional, JointReinforcement glue) {
        double weight = 0;
        for (int i = 0; i < 6; i++) {
            Node to = n.links[i];
            if (to != null && to.depth > n.depth) weight += directional[i] * to.load / to.supports;
        }
        // A free end reflects the wave. A broken end releases its unspent work.
        if (weight == 0) {
            if (!n.broken) {
                n.echo += energy;
                // The free end reflects across the same interface that just withstood the pulse.
                if (n.relief > 0) n.relief *= energy / n.pulse;
            }
            else runoff += energy;
            return;
        }
        // All forward contributions to this node have been processed. Reuse its
        // weight for locally reflected work and the later returning wave.
        n.relief = 0;
        for (int i = 0; i < 6; i++) {
            Node to = n.links[i];
            if (to == null || to.depth <= n.depth) continue;
            double share = energy * (directional[i] * to.load / to.supports / weight);
            double mismatch = (n.impedance - to.impedance) / (n.impedance + to.impedance);
            double reflected = share * mismatch * mismatch;
            // Work transmitted during failure crosses once, before the face opens.
            to.pulse += share - reflected;
            if (glue != null) {
                double coefficient = relief(glue,n,to,i,1);
                to.relief += coefficient * (share - reflected);
                if (!n.broken) n.relief += coefficient * reflected;
            }
            if (!n.broken) n.echo += reflected;
            else runoff += reflected;
        }
    }

    private static int outlets(Node n) {
        int k = 0;
        for (Node to : n.links) if (to != null && to.depth > 0) k++;
        return k;
    }

    /**
     * Contact cells all start at depth 0, so a slab resting on the ground could not pass
     * work sideways and its interior would reflect everything. A connected contact patch
     * moves as one rigid plate: pool its work onto the cells that carry members onward.
     * The total is unchanged.
     */
    private static void poolContactLayer(List<Node> order) {
        var seen = new java.util.HashSet<Node>();
        for (Node start : order) {
            if (start.depth != 0) break;
            if (!seen.add(start)) continue;
            List<Node> patch = new ArrayList<>();
            patch.add(start);
            for (int i = 0; i < patch.size(); i++) {
                for (Node to : patch.get(i).links) if (to != null && to.depth == 0 && seen.add(to)) patch.add(to);
            }
            double sum = 0;
            int total = 0;
            for (Node n : patch) { sum += n.pulse; total += outlets(n); }
            if (total == 0 || patch.size() == 1) continue;
            for (Node n : patch) n.pulse = sum * outlets(n) / total;
        }
    }

    /** The direction points into the impacted structure in plot coordinates. */
    public static Result solve(List<Cell> cells, int x, int y, int z, double dx, double dy, double dz,
                               double speed, double work, double scale, List<LoadCell> contacts) {
        return solve(cells,x,y,z,dx,dy,dz,speed,work,scale,contacts,null);
    }

    public static Result solve(List<Cell> cells, int x, int y, int z, double dx, double dy, double dz,
                               double speed, double work, double scale, List<LoadCell> contacts,
                               JointReinforcement glue) {
        return solve(cells,x,y,z,dx,dy,dz,speed,work,scale,contacts,glue,null);
    }

    static Result solve(List<Cell> cells, int x, int y, int z, double dx, double dy, double dz,
                        double speed, double work, double scale, List<LoadCell> contacts,
                        JointReinforcement glue, ObjDoubleConsumer<Cell> onFailure) {
        if (!(work > 0) || !Double.isFinite(work)) return new Result(List.of(),0,0,0,0);
        Result unused = new Result(List.of(),0,0,work,0);
        if (!(scale > 0 && speed > 0) || !Double.isFinite(scale) || !Double.isFinite(speed)
                || cells.isEmpty() || cells.size() > StructuralShock.MAX_SCAN_CELLS) return unused;
        var map = new Long2ObjectOpenHashMap<Node>(cells.size());
        for (Cell c : cells) map.put(StressPropagator.pack(c.lx(),c.ly(),c.lz()),new Node(c));
        List<Node> order = new ArrayList<>();
        double total = 0;
        if (contacts.isEmpty()) {
            Node n = map.get(StressPropagator.pack(x,y,z));
            if (n == null) return unused;
            n.pulse = total = 1;
            n.depth = 0;
            order.add(n);
        }
        for (LoadCell hit : contacts) {
            Node n = map.get(StressPropagator.pack(hit.x(),hit.y(),hit.z()));
            if (n == null || !(hit.fraction() > 0) || !Double.isFinite(hit.fraction())) continue;
            if (n.depth < 0) {
                n.depth = 0;
                order.add(n);
            }
            n.pulse += hit.fraction();
            total += hit.fraction();
        }
        if (!(total > 0) || !Double.isFinite(total)) return unused;
        for (Node n : order) n.pulse = work * (n.pulse / total);
        for (int i = 0; i < order.size(); i++) {
            Node n = order.get(i);
            for (int k = 0; k < 6; k++) {
                int[] d = FACES[k];
                Node to = map.get(StressPropagator.pack(n.cell.lx()+d[0],n.cell.ly()+d[1],n.cell.lz()+d[2]));
                if (to == null) continue;
                if (to.depth < 0) {
                    if (n.depth == MAX_DEPTH) continue;
                    to.depth = n.depth + 1;
                    order.add(to);
                }
                n.links[k] = to;
            }
        }
        poolContactLayer(order);
        for (int i = order.size()-1; i >= 0; i--) order.get(i).resolveSection(Math.min(60,scale));

        double[] directional = new double[6];
        double length = Math.hypot(Math.hypot(dx,dy),dz);
        for (int i = 0; i < 6; i++) {
            int[] d = FACES[i];
            directional[i] = length > 0 && Double.isFinite(length)
                ? 1 + 0.45 * (dx*d[0] + dy*d[1] + dz*d[2]) / length : 1;
        }
        ImpactWave wave = new ImpactWave(glue,onFailure);
        double drive = 0.5 * speed * speed;
        int rounds = 0;
        for (Node n : order) {
            if (n.pulse <= 0) continue;
            rounds = Math.max(rounds,n.depth+1);
            wave.send(n,wave.absorb(n,n.pulse,drive),directional,glue);
        }
        // An echo cannot cross a gap opened by the first sweep. Surviving nodes absorb
        // reflected work (allowing free-end / impedance-mismatch spalling) and route any
        // remainder strictly down surviving return paths with zero recursive bounce.
        int echoRounds = 0;
        for (int i = order.size()-1; i >= 0; i--) {
            Node n = order.get(i);
            if (n.echo <= 0 || n.broken) continue;
            echoRounds = Math.max(echoRounds, rounds - n.depth);
            double remaining = wave.absorb(n, n.echo, drive);
            if (n.broken || remaining <= 0 || n.supports == 0) { wave.runoff += remaining; continue; }
            int liveSupports = 0;
            for (Node to : n.links) {
                if (to != null && to.depth < n.depth && !to.broken) liveSupports++;
            }
            if (liveSupports == 0) { wave.runoff += remaining; continue; }
            double share = remaining / liveSupports;
            for (int k=0; k<n.links.length; k++) {
                Node to = n.links[k];
                if (to == null || to.depth >= n.depth || to.broken) continue;
                to.echo += share;
                if (glue != null) to.relief += relief(glue,n,to,k,share);
            }
        }
        // Measure runoff independently. Never infer it by subtracting losses, which
        // would silently hide dropped branches or duplicated work.
        return new Result(List.copyOf(wave.failures), wave.fracture, wave.damping, wave.runoff, rounds + echoRounds);
    }
}
