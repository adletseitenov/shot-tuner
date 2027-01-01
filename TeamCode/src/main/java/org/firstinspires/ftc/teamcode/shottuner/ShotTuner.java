package org.firstinspires.ftc.teamcode.shottuner;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Tells the driver where to stand and what rpm to try, and builds the table. No FTC classes here, so it runs on a PC.
 *
 * FULL: 4 distances, 20 shots. For a new shooter.
 * TRIM: 2 distances, one far and one near, 12 shots. For a table that used to work.
 * Between the distances the correction (in percent) changes evenly; outside them it stays the same.
 */
public class ShotTuner {
    public enum Mode { TRIM, FULL }

    private static final int[] SHOTS = {7, 5, 4, 4};    // the first place needs the most: later ones start from what it found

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
        // FULL: closer together near the goal, where the rpm changes fastest; middle first, where the start table is safest
        double[] share = span <= 0 ? new double[]{0} : mode == Mode.TRIM ? new double[]{.85, .2} : new double[]{.55, 1, .21, .03};
        plan = new double[share.length];
        for (int i = 0; i < plan.length; i++) plan[i] = round(lo + span * share[i]);
        think();
    }

    public int spots() { return plan.length; }
    public int spot() { return at; }
    /** Where to stand now. */
    public double distance() { return done.containsKey(at) ? done.get(at).distance : plan[at]; }
    public int shots() { return done.containsKey(at) ? done.get(at).shots() : 0; }
    /** How many shots this place needs. */
    public int need() { return SHOTS[at]; }
    public int totalShots() { return history.size(); }
    List<double[]> log() {
        List<double[]> l = new ArrayList<>();
        for (Spot s : done.values()) l.addAll(s.log());
        return l;
    }
    /** {distance, shots, needed} of every place. */
    double[][] progress() {
        double[][] p = new double[plan.length][];
        for (int i = 0; i < p.length; i++) p[i] = new double[]{done.containsKey(i) ? done.get(i).distance : plan[i], done.containsKey(i) ? done.get(i).shots() : 0, SHOTS[i]};
        return p;
    }
    /** Rpm for the next shot. */
    public double nextRpm() { return next; }
    /** Best rpm known for this distance. */
    public double bestRpm() { return best; }
    public double doubt() { return done.containsKey(at) ? done.get(at).doubt() : 1; }
    public boolean spotDone() { return shots() >= need(); }
    public boolean allDone() {
        for (int i = 0; i < plan.length; i++) if (!done.containsKey(i) || done.get(i).shots() < SHOTS[i]) return false;
        return true;
    }

    /** True when a finished TRIM found that the start table scores about as well as the corrected one. */
    public boolean tableFine() {
        if (mode != Mode.TRIM || !allDone()) return false;
        for (Spot s : done.values()) if (s.chance(s.best()) - s.chance(start.rpm(s.distance)) > .04) return false;
        return true;
    }

    /** True when at least 2 answers cannot be right together: wrong buttons, or the same rpm does not give the same shot. */
    public boolean inconsistent() {
        int bad = 0;
        for (Spot s : done.values()) bad += s.contradictions();
        return bad >= 2;
    }

    /** Moves the current spot, before the first shot there, to where the robot really stands. */
    public void standAt(double distance) {
        if (done.containsKey(at) || !(distance > 0) || Double.isInfinite(distance)) return;
        distance = round(distance);
        if (distance <= 0 || plan[at] == distance) return;
        plan[at] = distance;
        think();
    }

    /** 60.0004 and 60 would be two rows in the table. */
    private static double round(double d) { return Math.rint(d * 1000) / 1000; }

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
        boolean first = f[0].length == 0, trim = mode == Mode.TRIM;
        return new Spot(d, start.rpm(d), first ? 1 : ShotTable.line(f[0], f[1], d), trim ? first ? .1 : .07 : first ? .2 : .1, trim ? .3 : 0);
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
