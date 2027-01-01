package org.firstinspires.ftc.teamcode.shottuner;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Tells the driver where to stand and what rpm to try, and builds the table. No FTC classes here, so it runs on a PC.
 *
 * FULL: a few distances, about 5 shots at each. For a new shooter.
 * TRIM: one distance, about 5 shots; the whole table is moved by the same percentage. For a table that used to work.
 */
public class ShotTuner {
    public enum Mode { TRIM, FULL }

    public static final int SHOTS = 5;      // per distance
    public static final int SPOTS = 4;      // distances in FULL

    public final Mode mode;
    private final ShotTable start;
    private final double maxRpm;
    private final double[] plan;
    private final TreeMap<Integer, Spot> done = new TreeMap<>();
    private final List<Integer> history = new ArrayList<>();
    private int at = 0;
    private double next, best;              // kept between shots: working them out takes a few ms

    public ShotTuner(Mode mode, ShotTable start, double maxRpm) {
        this.mode = mode;
        this.start = start;
        this.maxRpm = maxRpm;
        double lo = start.min(), span = start.max() - lo;
        if (mode == Mode.TRIM || span <= 0) plan = new double[]{lo + span / 2};
        else {
            // closer together near the goal, where the rpm changes fastest; middle first, where the start table is safest
            double[] share = {.54, 1, .19, 0};
            plan = new double[SPOTS];
            for (int i = 0; i < SPOTS; i++) plan[i] = lo + span * (.03 + .97 * share[i]);
        }
        think();
    }

    public int spots() { return plan.length; }
    public int spot() { return at; }
    /** Where to stand now. */
    public double distance() { return done.containsKey(at) ? done.get(at).distance : plan[at]; }
    public int shots() { return done.containsKey(at) ? done.get(at).shots() : 0; }
    public int totalShots() { return history.size(); }
    List<double[]> log() {
        List<double[]> l = new ArrayList<>();
        for (Spot s : done.values()) l.addAll(s.log());
        return l;
    }
    /** Rpm for the next shot. */
    public double nextRpm() { return next; }
    /** Best rpm known for this distance. */
    public double bestRpm() { return best; }
    public double doubt() { return done.containsKey(at) ? done.get(at).doubt() : 1; }
    public boolean spotDone() { return shots() >= SHOTS; }
    public boolean allDone() {
        for (int i = 0; i < plan.length; i++) if (!done.containsKey(i) || done.get(i).shots() < SHOTS) return false;
        return true;
    }

    /** Moves the current spot, before the first shot there, to where the robot really stands. */
    public void standAt(double distance) {
        if (done.containsKey(at) || !(distance > 0) || Double.isInfinite(distance)) return;
        if (Math.abs(plan[at] - distance) < 1e-9) return;
        plan[at] = distance;
        think();
    }

    public void record(double rpm, Spot.Result r) {
        if (!(rpm > 0)) return;
        if (!done.containsKey(at)) done.put(at, fresh());
        done.get(at).add(rpm, r);
        history.add(at);
        think();
    }

    /** Takes back the last answer, even if the robot has already moved on. Returns the rpm of that shot, 0 = nothing to undo. */
    public double undo() {
        if (history.isEmpty()) return 0;
        at = history.remove(history.size() - 1);
        Spot s = done.get(at);
        List<double[]> l = s.log();
        double rpm = l.get(l.size() - 1)[1];
        s.undo();
        if (s.shots() == 0) done.remove(at);
        think();
        return rpm;
    }

    public void go(int step) {
        at = Math.max(0, Math.min(plan.length - 1, at + step));
        think();
    }

    /** The start table with everything learned so far. Equal to the start table before the first shot. */
    public ShotTable table() {
        if (done.isEmpty()) return start;
        TreeMap<Double, Double> rows = new TreeMap<>();
        for (double d : start.distances()) rows.put(d, 0.0);
        for (Spot s : done.values()) if (start.distances().length > 1) rows.put(s.distance, 0.0);
        double[] d = new double[rows.size()], r = new double[d.length];
        double[][] f = factors(-1);
        int i = 0;
        for (double x : rows.keySet()) {
            d[i] = x;
            r[i++] = Math.min(maxRpm, Math.rint(start.rpm(x) * ShotTable.line(f[0], f[1], x)));
        }
        return new ShotTable(d, r);
    }

    private Spot fresh() {
        double[][] f = factors(at);
        double d = plan[at];
        return f[0].length == 0 ? new Spot(d, start.rpm(d), 1, mode == Mode.TRIM ? .06 : .12)
                : new Spot(d, start.rpm(d), ShotTable.line(f[0], f[1], d), .07);
    }

    private void think() {
        Spot s = done.containsKey(at) ? done.get(at) : fresh();
        next = Math.min(maxRpm, Math.rint(s.next()));
        best = Math.min(maxRpm, Math.rint(s.best()));
    }

    /** {distances, corrections} of the finished spots, without spot number "skip". */
    private double[][] factors(int skip) {
        TreeMap<Double, double[]> m = new TreeMap<>();
        for (java.util.Map.Entry<Integer, Spot> e : done.entrySet()) {
            if (e.getKey() == skip) continue;
            Spot s = e.getValue();
            double[] q = m.containsKey(s.distance) ? m.get(s.distance) : new double[2];
            q[0] += s.factor() * s.shots();
            q[1] += s.shots();
            m.put(s.distance, q);
        }
        double[][] f = new double[2][m.size()];
        int i = 0;
        for (java.util.Map.Entry<Double, double[]> e : m.entrySet()) {
            f[0][i] = e.getKey();
            f[1][i++] = e.getValue()[0] / e.getValue()[1];
        }
        return f;
    }
}
