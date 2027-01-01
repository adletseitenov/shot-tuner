package org.firstinspires.ftc.teamcode.shottuner;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds the right rpm at ONE distance from "hit", "short" and "long".
 *
 * It keeps a grid of guesses: where the middle of the scoring window is, how wide the window is and how much the
 * shooter varies. Every shot makes some guesses more likely and others less. No single shot decides, so one wrong
 * button press does not ruin the result.
 */
public class Spot {
    public enum Result { HIT, SHORT, LONG }

    private static final double[] HALF = {.01, .016, .025, .04, .06, .09};   // half of the scoring window, share of rpm
    private static final double[] HALF_P = {.08, .15, .24, .26, .18, .09};
    private static final double[] VARY = {.008, .015, .03};                  // shot-to-shot variation, share of rpm
    private static final double[] VARY_P = {.25, .5, .25};
    private static final double WRONG = .03;                                 // chance that a given wrong button was pressed
    private static final double STEP = .01;

    public final double distance;
    private final double base;              // rpm of the start table here
    private final double[] middle;          // grid of window middles, share of base
    private final double[] prior;
    private double[] w;                     // weight of [middle][half][vary]
    private final List<double[]> shots = new ArrayList<>();

    /** @param guess expected correction (1 = the table is right), @param doubt how far off it may easily be (0.1 = 10 %) */
    public Spot(double distance, double base, double guess, double doubt) { this(distance, base, guess, doubt, 0); }

    /** @param trust extra belief that the guess is already right to 1 %, so that a good table is not spoiled by one odd shot; 0 = none */
    public Spot(double distance, double base, double guess, double doubt, double trust) {
        this.distance = distance;
        this.base = base;
        int n = 2 * (int) Math.ceil(Math.max(.25, 2.5 * doubt) / STEP) + 1;
        middle = new double[n];
        prior = new double[n * HALF.length * VARY.length];
        for (int i = 0; i < n; i++) {
            middle[i] = guess * (1 + (i - n / 2) * STEP);
            double off = middle[i] / guess - 1, z = off / doubt, y = off / .01;
            double p = Math.exp(-z * z / 2) + .03 / (1 + z * z)     // small tail: a surprise is possible
                    + trust * doubt / .01 * Math.exp(-y * y / 2);
            for (int h = 0; h < HALF.length; h++)
                for (int v = 0; v < VARY.length; v++) prior[at(i, h, v)] = p * HALF_P[h] * VARY_P[v];
        }
        refresh();
    }

    public void add(double rpm, Result r) {
        double[] s = {rpm / base, r.ordinal()};
        shots.add(s);
        learn(s);
    }

    /** Forgets the last shot. */
    public boolean undo() {
        if (shots.isEmpty()) return false;
        shots.remove(shots.size() - 1);
        refresh();
        return true;
    }

    public int shots() { return shots.size(); }
    /** Every shot here as {distance, rpm, 0 hit / 1 short / 2 long}. */
    List<double[]> log() {
        List<double[]> l = new ArrayList<>();
        for (double[] s : shots) l.add(new double[]{distance, s[0] * base, s[1]});
        return l;
    }

    /** The rpm to try next: the one whose result teaches the most about the middle of the window. */
    public double next() {
        double[] c = stats();
        double reach = 2 * Math.sqrt(c[1] * c[1] + .0009), bestV = -1, best = c[0];
        for (int g = -7; g <= 7; g++) {
            double x = c[0] + reach * g / 7, v = 0;
            double[] sw = new double[3], sx = new double[3];
            for (int i = 0; i < middle.length; i++)
                for (int h = 0; h < HALF.length; h++)
                    for (int k = 0; k < VARY.length; k++) {
                        double p = w[at(i, h, k)];
                        if (p < 1e-6) continue;    // too unlikely to matter, saves time
                        double a = p * chance(i, h, k, x, 1), b = p * chance(i, h, k, x, 2), hit = p - a - b;
                        sw[0] += hit; sw[1] += a; sw[2] += b;
                        sx[0] += hit * middle[i]; sx[1] += a * middle[i]; sx[2] += b * middle[i];
                    }
            for (int o = 0; o < 3; o++) v += sx[o] * sx[o] / sw[o];
            if (v > bestV + 1e-12) { bestV = v; best = x; }
        }
        return best * base;
    }

    /** The rpm with the best chance to score, from everything seen so far. */
    public double best() {
        double[] c = stats();
        double bestP = -1, best = c[0];
        for (int g = -8; g <= 8; g++) {
            double x = c[0] + (c[1] + .01) * g / 6, p = hit(x);
            if (p > bestP + 1e-9) { bestP = p; best = x; }
        }
        return best * base;
    }

    /** best() as a share of the start table, 1.03 = the table was 3 % low. */
    public double factor() { return best() / base; }

    /** Expected share of scored balls at this rpm. */
    public double chance(double rpm) { return hit(rpm / base); }

    /** How sure we are about the middle, as a share of rpm. The error is below this about 2 times in 3, below twice this 9 in 10. */
    public double doubt() { return stats()[1]; }

    /** The fewest answers that must be wrong, because no window [a, b] fits all of them. */
    public int contradictions() {
        int least = shots.size();
        for (double[] a : shots)
            for (double[] b : shots) {
                if (a[0] > b[0]) continue;
                int bad = 0;
                for (double[] s : shots) if (s[1] == 1 ? s[0] > a[0] : s[1] == 2 ? s[0] < b[0] : s[0] < a[0] || s[0] > b[0]) bad++;
                least = Math.min(least, bad);
            }
        return least;
    }

    private double hit(double x) {
        double p = 0;
        for (int i = 0; i < middle.length; i++)
            for (int h = 0; h < HALF.length; h++)
                for (int k = 0; k < VARY.length; k++) {
                    double q = w[at(i, h, k)];
                    if (q > 1e-6) p += q * Math.max(0, 1 - bell((middle[i] * (1 - HALF[h]) - x) / (VARY[k] * middle[i]))
                            - bell((x - middle[i] * (1 + HALF[h])) / (VARY[k] * middle[i])));
                }
        return p;
    }

    private double[] stats() {
        double m = 0, q = 0;
        for (int i = 0; i < middle.length; i++) {
            double p = 0;
            for (int j = 0; j < HALF.length * VARY.length; j++) p += w[i * HALF.length * VARY.length + j];
            m += p * middle[i];
            q += p * middle[i] * middle[i];
        }
        return new double[]{m, Math.sqrt(Math.max(0, q - m * m))};
    }

    /** Chance that the driver reports r (1 short, 2 long) at x. */
    private double chance(int i, int h, int k, double x, int r) {
        double c = middle[i], s = VARY[k] * c;
        double p = r == 1 ? bell((c * (1 - HALF[h]) - x) / s) : bell((x - c * (1 + HALF[h])) / s);
        return WRONG + (1 - 3 * WRONG) * p;
    }

    private void learn(double[] shot) {
        double sum = 0;
        for (int i = 0; i < middle.length; i++)
            for (int h = 0; h < HALF.length; h++)
                for (int k = 0; k < VARY.length; k++) {
                    double a = chance(i, h, k, shot[0], 1), b = chance(i, h, k, shot[0], 2);
                    int j = at(i, h, k);
                    w[j] *= shot[1] == 1 ? a : shot[1] == 2 ? b : Math.max(WRONG, 1 - a - b);
                    sum += w[j];
                }
        for (int j = 0; j < w.length; j++) w[j] /= sum;
    }

    private void refresh() {
        w = prior.clone();
        double s = 0;
        for (double p : w) s += p;
        for (int j = 0; j < w.length; j++) w[j] /= s;
        for (double[] q : shots) learn(q);
    }

    private static int at(int i, int h, int v) { return (i * HALF.length + h) * VARY.length + v; }

    /** Share of a bell curve below x (logistic approximation, error under 0.01). */
    private static double bell(double x) { return 1 / (1 + Math.exp(-x * (1.5976 + .07056 * x * x))); }
}
