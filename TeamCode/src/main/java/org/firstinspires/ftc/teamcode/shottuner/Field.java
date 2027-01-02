package org.firstinspires.ftc.teamcode.shottuner;

import java.util.Locale;

/**
 * The BIOBUZZ field and where to put the robot on it. No FTC classes here, so it runs on a PC.
 *
 * Inches, as in Pedro Pathing: 0, 0 is the lower left corner seen from the audience, x goes right, y goes away from the
 * audience, heading in radians, 0 = along x, turning left is plus. Sizes: Competition Manual, figures 9-2 and 9-8 to 9-11.
 */
public final class Field {
    public static final double SIZE = 141.5, TILE = SIZE / 6;
    private static final double MID = SIZE / 2;
    /** From the side the rpm is almost the same as from straight ahead, but past this angle fewer balls go in. */
    private static final int MAX_ANGLE = 55;
    private static final double[][] FLOWERS = {{47.2, 139}, {139, 94.3}, {2.5, 47.2}, {94.3, 2.5}};

    private Field() { }

    /** The point on the floor that distances are measured to. far = the side away from the audience. */
    public static double[] goal(boolean red, boolean far) {
        return new double[]{MID + (red ? -12.76 : 12.76), MID + (far ? 10 : -10)};
    }

    /**
     * {x, y, heading} at this distance from the goal, facing it: straight ahead if there is room, else as little to the
     * side as possible, and 1.5 inches from everything if that works. null = a robot of this size does not fit anywhere.
     */
    public static double[] spot(double distance, double[] goal, boolean far, double robot) {
        int outside = goal[0] < MID ? -1 : 1;
        for (double air = 1.5; air >= 0; air -= 1.5)
        for (int a = 0; a <= MAX_ANGLE; a++)
            for (int side = outside, i = 0; i < 2; i++, side = -side) {
                double r = Math.toRadians(a), x = goal[0] + side * distance * Math.sin(r), y = goal[1] + (far ? 1 : -1) * distance * Math.cos(r);
                double heading = Math.atan2(goal[1] - y, goal[0] - x);
                if (fits(x, y, heading, robot + 2 * air)) return new double[]{x, y, heading};
            }
        return null;
    }

    /** The place somebody picked on the map, or null if the robot does not fit there or the raised cell faces elsewhere. */
    static double[] picked(double x, double y, double[] goal, boolean far, double robot) {
        double out = (far ? 1 : -1) * (y - goal[1]), heading = Math.atan2(goal[1] - y, goal[0] - x);
        if (out <= 0 || Math.toDegrees(Math.atan2(Math.abs(x - goal[0]), out)) > MAX_ANGLE + 2 || !fits(x, y, heading, robot)) return null;
        return new double[]{x, y, heading};
    }

    /** Is the straight way free of the HIVE and the FLOWERs, if the robot turns evenly on it? Other robots are not seen. */
    static boolean clear(double[] from, double[] to, double robot) {
        double turn = Math.atan2(Math.sin(to[2] - from[2]), Math.cos(to[2] - from[2]));
        int n = (int) Math.ceil(Math.hypot(to[0] - from[0], to[1] - from[1])) + 1;
        for (int i = 0; i <= n; i++) {
            double x = from[0] + (to[0] - from[0]) * i / n, y = from[1] + (to[1] - from[1]) * i / n;
            if (Math.hypot(Math.max(0, Math.abs(x - MID) - 25), Math.max(0, Math.abs(y - MID) - 19.5)) < .71 * robot) return false;
            for (double[] f : FLOWERS) if (gap(f, x, y, from[2] + turn * i / n, robot / 2) < 2.6) return false;       // corners, too
        }
        return true;
    }

    /** The point to drive through when the straight way is blocked: the shortest way with one corner. null = none. */
    static double[] around(double[] from, double[] to, double robot) {
        double[] best = null, turns = {to[2], from[2], 0, Math.PI / 2, Math.PI, -Math.PI / 2};
        double shortest = Double.MAX_VALUE;
        for (double x = 8; x < SIZE; x += 4) for (double y = 8; y < SIZE; y += 4) {
            double way = Math.hypot(x - from[0], y - from[1]) + Math.hypot(x - to[0], y - to[1]);
            if (way >= shortest) continue;
            for (double turn : turns) {
                double[] p = {x, y, turn};
                if (!fits(x, y, turn, robot) || !clear(from, p, robot) || !clear(p, to, robot)) continue;
                shortest = way;
                best = p;
                break;
            }
        }
        return best;
    }

    static boolean fits(double x, double y, double heading, double robot) {
        double c = Math.cos(heading), s = Math.sin(heading), half = robot / 2, reach = half * (Math.abs(c) + Math.abs(s));
        if (x < reach || y < reach || x > SIZE - reach || y > SIZE - reach) return false;
        if (Math.abs(x - MID) < 25 + reach && Math.abs(y - MID) < 19.5 + reach) return false;       // the HIVE frame
        for (double[] f : FLOWERS) if (gap(f, x, y, heading, half) < 2.6) return false;
        return true;
    }

    /** From the middle of a FLOWER to the robot's side. */
    private static double gap(double[] flower, double x, double y, double heading, double half) {
        double c = Math.cos(heading), s = Math.sin(heading), dx = flower[0] - x, dy = flower[1] - y;
        return Math.hypot(Math.max(0, Math.abs(dx * c + dy * s) - half), Math.max(0, Math.abs(dy * c - dx * s) - half));
    }

    /** "tile 3 from the left, 6 from the audience, 27 cm from its left and 12 cm from its near edge". perInch: 2.54 for cm. */
    public static String words(double[] spot, double perInch, String unit) {
        int i = tile(spot[0]), j = tile(spot[1]);
        String n = perInch < .2 ? "%.2f" : "%.0f";
        return String.format(Locale.US, "tile %d from the left, %d from the audience, " + n + " %s from its left and " + n + " %s from its near edge",
                i + 1, j + 1, (spot[0] - i * TILE) * perInch, unit, (spot[1] - j * TILE) * perInch, unit);
    }

    private static int tile(double v) { return Math.max(0, Math.min(5, (int) (v / TILE))); }

    /** How many of this unit are in an inch, 0 = unknown unit. */
    public static double perInch(String unit) {
        switch (unit.trim().toLowerCase(Locale.US)) {
            case "in": case "inch": case "inches": case "\"": return 1;
            case "cm": return 2.54;
            case "mm": return 25.4;
            case "m": return .0254;
            case "ft": return 1 / 12.;
            default: return 0;
        }
    }
}
