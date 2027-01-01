package org.firstinspires.ftc.teamcode.shottuner;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Distance -> flywheel rpm. Straight line between the rows; outside the table the nearest row is used.
 * Any distance unit works, as long as it is the same everywhere.
 *
 *   ShotTable table = new ShotTable(new double[]{60, 120, 200}, new double[]{2300, 2500, 3100});
 *   double rpm = table.rpm(distance);
 */
public final class ShotTable {
    private final double[] d, rpm;

    public ShotTable(double[] distance, double[] rpm) {
        int n = distance.length;
        if (n == 0 || n != rpm.length) throw new IllegalArgumentException("ShotTable: need as many rpm as distances, at least 1");
        double[][] rows = new double[n][];
        for (int i = 0; i < n; i++) {
            if (!(distance[i] >= 0) || !(rpm[i] > 0) || Double.isInfinite(distance[i] + rpm[i]))
                throw new IllegalArgumentException("ShotTable: bad row " + distance[i] + ", " + rpm[i]);
            rows[i] = new double[]{distance[i], rpm[i]};
        }
        Arrays.sort(rows, (a, b) -> Double.compare(a[0], b[0]));
        d = new double[n];
        this.rpm = new double[n];
        for (int i = 0; i < n; i++) {
            if (i > 0 && rows[i][0] == rows[i - 1][0]) throw new IllegalArgumentException("ShotTable: distance " + rows[i][0] + " is there twice");
            d[i] = rows[i][0];
            this.rpm[i] = rows[i][1];
        }
    }

    public double rpm(double distance) { return line(d, rpm, distance); }
    public double min() { return d[0]; }
    public double max() { return d[d.length - 1]; }
    public double[] distances() { return d.clone(); }
    public double[] rpms() { return rpm.clone(); }

    /** Ready to paste into your code. */
    public String toJava() {
        StringBuilder a = new StringBuilder(), b = new StringBuilder();
        for (int i = 0; i < d.length; i++) {
            a.append(i > 0 ? ", " : "").append(text(d[i]));
            b.append(i > 0 ? ", " : "").append(text(rpm[i]));
        }
        return "new ShotTable(new double[]{" + a + "}, new double[]{" + b + "})";
    }

    /** Writes a new file first and then swaps it in, so a power cut cannot leave half a table. */
    public void save(File f) throws IOException {
        File dir = f.getAbsoluteFile().getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
        File t = new File(dir, f.getName() + ".new");
        try (FileOutputStream o = new FileOutputStream(t); Writer w = new OutputStreamWriter(o, "US-ASCII")) {
            w.write("distance,rpm\n");
            for (int i = 0; i < d.length; i++) w.write(d[i] + "," + rpm[i] + "\n");
            w.flush();
            o.getFD().sync();       // on the disk before the swap: robots are switched off right after saving
        }
        if (!t.renameTo(f)) throw new IOException("cannot write " + f);
    }

    /** The saved table, or the fallback when there is no file or it is damaged. Never throws. */
    public static ShotTable load(File f, ShotTable fallback) {
        if (!f.isFile()) return fallback;
        List<double[]> rows = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            r.readLine();
            for (String s; (s = r.readLine()) != null; ) {
                if (s.trim().isEmpty()) continue;
                String[] p = s.split(",");
                rows.add(new double[]{Double.parseDouble(p[0]), Double.parseDouble(p[1])});
            }
            double[] a = new double[rows.size()], b = new double[a.length];
            for (int i = 0; i < a.length; i++) { a[i] = rows.get(i)[0]; b[i] = rows.get(i)[1]; }
            return new ShotTable(a, b);
        } catch (IOException | RuntimeException e) {
            return fallback;
        }
    }

    static double line(double[] x, double[] y, double v) {
        int n = x.length;
        if (v <= x[0]) return y[0];
        if (v >= x[n - 1]) return y[n - 1];
        int i = 1;
        while (x[i] < v) i++;
        return y[i - 1] + (y[i] - y[i - 1]) * (v - x[i - 1]) / (x[i] - x[i - 1]);
    }

    private static String text(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
