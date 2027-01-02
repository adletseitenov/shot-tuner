import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import org.firstinspires.ftc.teamcode.shottuner.*;
import java.util.*;

/** The field map: where to stand, the distance from the robot's own position, and driving there only while X is held. */
public class MapTest extends Bugs {
    static class M extends R {
        double[] at = {35, 112, -Math.PI / 2}, to; boolean auto = true; double back = 0; int drove;
        protected double[] pose() { return at; }
        protected boolean canDrive() { return auto; }
        protected double shooterHeading() { return back; }
        protected void drive(double[] p) { to = p; if (p != null) drove++; }
    }
    static void ok(boolean b, String what) { say(what, b, ""); }
    static boolean way(double[] a, double[] b, double size) { try { java.lang.reflect.Method m = Field.class.getDeclaredMethod("clear", double[].class, double[].class, double[].class); m.setAccessible(true); return (Boolean) m.invoke(null, a, b, new double[]{size, size, 0, 0, 0}); } catch (Exception e) { throw new RuntimeException(e); } }
    static double far(double[] a, double[] b) { return Math.hypot(a[0] - b[0], a[1] - b[1]); }

    public static void main(String[] args) {
        int none = 0, n = 0;
        for (boolean red : new boolean[]{true, false}) for (boolean away : new boolean[]{true, false}) for (double size : new double[]{14, 16, 18}) for (double d = 30; d <= 88; d++) {
            double[] goal = Field.goal(red, away), s = Field.spot(d, goal, away, size);
            n++;
            if (s == null) { none++; if (d < 75) ok(false, "no place at " + d + " in, robot " + size); continue; }
            if (Math.abs(far(s, goal) - d) > 1e-6) ok(false, "wrong distance at " + d);
            if (away != s[1] > Field.SIZE / 2) ok(false, "wrong side");
            double e = Math.atan2(goal[1] - s[1], goal[0] - s[0]) - s[2];
            if (Math.abs(Math.sin(e)) > 1e-6) ok(false, "does not face the goal");
            double r = size / 2 * (Math.abs(Math.cos(s[2])) + Math.abs(Math.sin(s[2])));
            if (Math.min(Math.min(s[0], s[1]), Math.min(Field.SIZE - s[0], Field.SIZE - s[1])) < r - 1e-6) ok(false, "in the wall at " + d);
        }
        ok(none < n / 6, none + " of " + n + " have no place");
        double[] s = Field.spot(45, Field.goal(true, true), true, 18);
        ok(Math.abs(s[0] - Field.goal(true, true)[0]) < .01, "straight ahead when there is room");
        double[] m = Field.spot(70, Field.goal(true, true), true, 18), b = Field.spot(70, Field.goal(false, false), false, 18);
        ok(Math.abs(m[0] + b[0] - Field.SIZE) < .01 && Math.abs(m[1] + b[1] - Field.SIZE) < .01, "red and blue are the same field turned around");
        ok(Field.words(new double[]{58, 125, 0}, 2.54, "cm").startsWith("tile 3 from the left, 6 from the audience, 28 cm"), "words: " + Field.words(new double[]{58, 125, 0}, 2.54, "cm"));

        // a long robot with the shooter off its centre, looking any way
        for (double look : new double[]{0, 90, 180, -90, 30}) for (double f : new double[]{-6, 0, 4}) for (double l : new double[]{-3, 0, 5}) for (boolean red : new boolean[]{true, false}) for (boolean away : new boolean[]{true, false}) for (double d = 36; d <= 70; d += 2) {
            double[] goal = Field.goal(red, away), rb = {17.7, 14.8, Math.toRadians(look), f, l}, p = Field.spot(d, goal, away, rb);
            if (p == null) { ok(false, "no place at " + d + ", looks " + look); continue; }
            if (Math.abs(Field.distance(p, goal, f, l) - d) > 1e-6) ok(false, "the shooter is not at " + d);
            double[] o = Field.shooter(p, f, l);
            double e = Math.atan2(goal[1] - o[1], goal[0] - o[0]) - p[2] - rb[2];
            if (Math.abs(Math.sin(e)) > 1e-6 || Math.cos(e) < 0) ok(false, "the shooter does not look at the goal");
            for (int i = 0; i < 4; i++) {
                double[] c = Field.shooter(p, (i < 2 ? 1 : -1) * 17.7 / 2, (i % 2 == 0 ? 1 : -1) * 14.8 / 2);
                if (Math.min(c[0], c[1]) < -1e-6 || Math.max(c[0], c[1]) > Field.SIZE + 1e-6) ok(false, "a corner in the wall");
                if (Math.abs(c[0] - Field.SIZE / 2) < 25 - 1e-6 && Math.abs(c[1] - Field.SIZE / 2) < 19.5 - 1e-6) ok(false, "a corner in the HIVE");
            }
        }
        double[] q0 = Field.shooter(new double[]{50, 60, Math.PI / 2}, 2, 3);
        ok(Math.abs(q0[0] - 47) < 1e-9 && Math.abs(q0[1] - 62) < 1e-9, "robot looks away from the audience: forward is +y, left is -x");
        ok(Field.spot(44, Field.goal(true, true), true, new double[]{18, 18, 0, 0, 0})[0] == Field.spot(44, Field.goal(true, true), true, 18)[0], "the old call still works");

        test("distance from the shooter", () -> { M r = new M() { protected double shooterForward() { return -4; } }; r.at = new double[]{58, 125, -Math.PI / 2}; start(r);
            q.add(() -> say("shooter 4 in behind the centre: 10 cm farther", r.s().contains("now 123"), r.s())); run(r); });
        test("own distance", () -> { M r = new M(); r.at = new double[]{58, 125, -Math.PI / 2}; start(r); shot(r); press(() -> r.gamepad1.a = true);
            q.add(() -> say("distance comes from the robot's position", r.s().contains("stand at 112 cm") && r.s().contains("now 112"), r.s())); run(r); });
        test("hold to drive", () -> { M r = new M(); start(r); q.add(() -> say("does not drive by itself", r.drove == 0, "")); q.add(() -> r.gamepad1.x = true); int[] k = {0};
            r.mid = () -> { clear(r.gamepad1); r.gamepad1.x = k[0]++ > 80 && k[0] < 110; }; idle(20); q.add(() -> say("drives while X is held", r.to != null, r.s())); idle(20);
            q.add(() -> say("stops when X is let go", r.to == null, r.s())); run(r); });
        test("lost while driving", () -> { M r = new M(); start(r); r.mid = null; int[] k = {0}; boolean[] x = {false}; r.mid = () -> { boolean l = r.gamepad1.left_bumper; clear(r.gamepad1); r.gamepad1.left_bumper = l && k[0] < 5; r.gamepad1.x = x[0]; k[0]++; };
            q.add(() -> x[0] = true); idle(4); q.add(() -> say("driving", r.to != null, r.s())); q.add(() -> r.at = null); idle(3); q.add(() -> say("position lost: stops", r.to == null, r.s()));
            q.add(() -> r.at = new double[]{58, 125, 0}); idle(5); q.add(() -> say("position back: does not start again until X is pressed again", r.to == null, r.s())); run(r); });
        test("no shooting while driving", () -> { M r = new M(); start(r); boolean[] x = {false}; r.mid = () -> { clear(r.gamepad1); r.gamepad1.x = x[0]; r.gamepad1.left_bumper = !LinearOpMode.stopped && !r.s().contains("READY") && r.s().contains("OFF") && r.set == 0 && !x[0]; };
            idle(100); q.add(() -> x[0] = true); idle(3); shot(r); q.add(() -> say("RT while driving feeds nothing", r.balls == 0 && r.to != null, r.balls + " " + r.s())); run(r); });
        test("HIVE in the way", () -> { M r = new M(); r.at = new double[]{58, 20, 0}; start(r); boolean[] x = {false}; r.mid = () -> { clear(r.gamepad1); r.gamepad1.x = x[0]; }; q.add(() -> x[0] = true); idle(4);
            double[][] via = {null}; q.add(() -> { via[0] = r.to; say("drives round the HIVE", r.to != null && way(r.at, r.to, 18) && !r.s().contains("in the way"), r.s()); });
            q.add(() -> r.at = new double[]{58 + (via[0][0] - 58) * .5, 20 + (via[0][1] - 20) * .5, 0}); idle(1); q.add(() -> x[0] = false); idle(3); q.add(() -> say("let go half way: stops", r.to == null, r.s()));
            q.add(() -> x[0] = true); idle(4); for (int k = 0; k < 40; k++) { q.add(() -> { if (r.to != null) { double dx = r.to[0] - r.at[0], dy = r.to[1] - r.at[1], d = Math.hypot(dx, dy), f = d < 8 ? 1 : 8 / d; r.at = new double[]{r.at[0] + dx * f, r.at[1] + dy * f, r.to[2]}; } }); idle(1); }
            q.add(() -> say("and gets to the place", r.to != null && r.at[1] > 100 && Math.hypot(r.to[0] - r.at[0], r.to[1] - r.at[1]) < .1 && !r.to.equals(via[0]), r.s())); run(r); });
        test("cannot drive", () -> { M r = new M(); r.auto = false; start(r); boolean[] x = {false}; r.mid = () -> { clear(r.gamepad1); r.gamepad1.x = x[0]; }; q.add(() -> x[0] = true); idle(4);
            q.add(() -> say("drive() not filled in: X does nothing", r.to == null, r.s())); run(r); });
        test("X held at START", () -> { M r = new M(); q = new ArrayList<>(); r.gamepad1.x = true; r.mid = () -> { clear(r.gamepad1); r.gamepad1.x = true; }; q.add(() -> LinearOpMode.started = true); idle(20);
            q.add(() -> say("X held since INIT does not drive", r.drove == 0, "" + r.drove)); run(r); });
        test("bad position", () -> { M r = new M(); r.at = new double[]{Double.NaN, 1, 2}; start(r); q.add(() -> say("NaN position = no position", r.s().contains("stand at") && !r.s().contains("now"), r.s())); run(r); });
        test("other unit", () -> { M r = new M() { protected String unit() { return "ticks"; } }; start(r); q.add(() -> say("unknown unit: works without the map", r.s().contains("stand at") && !r.s().contains("tile"), r.s())); run(r); });
        test("next place while driving", () -> { M r = new M(); start(r); boolean[] x = {false}, rb = {false}; r.mid = () -> { clear(r.gamepad1); r.gamepad1.x = x[0]; r.gamepad1.right_bumper = rb[0]; };
            q.add(() -> x[0] = true); idle(4); q.add(() -> say("driving", r.to != null, r.s())); q.add(() -> rb[0] = true); idle(3); q.add(() -> say("RB while driving: does not go on to the old place", r.to == null && r.s().contains("place has changed"), r.s())); run(r); });
        test("jump while driving", () -> { M r = new M(); start(r); boolean[] x = {false}; r.mid = () -> { clear(r.gamepad1); r.gamepad1.x = x[0]; }; q.add(() -> x[0] = true); idle(4); q.add(() -> say("driving", r.to != null, r.s()));
            q.add(() -> r.at = new double[]{58, 15, 0}); idle(3); q.add(() -> say("position jumps behind the HIVE: stops", r.to == null && r.s().contains("jumped"), r.s())); run(r); });
        test("turned over while driving", () -> { M r = new M(); start(r); boolean[] x = {false}; r.mid = () -> { clear(r.gamepad1); r.gamepad1.x = x[0]; }; q.add(() -> x[0] = true); idle(4);
            q.add(() -> r.at = new double[]{35, 112, Math.PI / 2}); idle(3); q.add(() -> say("heading jumps: stops", r.to == null, r.s())); run(r); });
        test("off the field", () -> { M r = new M(); r.at = new double[]{-12, 50, 0}; start(r); boolean[] x = {false}; r.mid = () -> { clear(r.gamepad1); r.gamepad1.x = x[0]; }; q.add(() -> x[0] = true); idle(4);
            q.add(() -> say("zero in the middle of the field: does not drive", r.to == null && r.s().contains("off the field"), r.s())); run(r); });
        test("other HIVE after a shot", () -> { M r = new M() { protected double distance() { return 130; } }; r.web = true; start(r); shot(r); idle(70); shot(r);
            q.add(() -> { try (java.net.Socket c = new java.net.Socket("127.0.0.1", Integer.parseInt(r.s().replaceAll("(?s).*192.168.43.1:(\\d+).*", "$1")))) { c.getOutputStream().write("POST /do/team HTTP/1.1\r\nHost: 127.0.0.1\r\nX-Shot-Tuner: 1\r\n\r\n".getBytes("US-ASCII")); new Scanner(c.getInputStream()).useDelimiter("\\A").next(); } catch (Exception e) { throw new RuntimeException(e); } }); idle(5); json(r);
            q.add(() -> { double sx = Double.parseDouble(json.replaceAll("(?s).*\"spot\":\\[([0-9.]+),.*", "$1")); say("the place moves to the blue HIVE", json.contains("\"red\":false") && sx > Field.SIZE / 2, "x " + sx); });
            press(() -> r.gamepad1.a = true); idle(10); json(r); q.add(() -> say("the answer keeps the distance of the shot", json.contains("\"log\":[[130.000,"), json)); run(r); });
        ok(way(new double[]{20, 126.5, 0}, new double[]{60, 126.5, 0}, 18) && !way(new double[]{20, 126.5, 0}, new double[]{60, 126.5, Math.PI / 2}, 18), "past a FLOWER: straight yes, turning no (a corner hits it)");
        ok(!way(new double[]{58, 125, -Math.PI / 2}, Field.spot(137 / 2.54, Field.goal(true, true), true, 18), 18), "18 inch robot to the first place: its corner goes 1.2 in into a FLOWER");
        for (boolean away : new boolean[]{true, false}) for (double size : new double[]{14, 16, 18}) for (double d = 24; d < 85; d++) { double[] p = Field.spot(d, Field.goal(true, away), away, size); if (p != null && !way(new double[]{70.75, away ? 110 : 31.5, p[2]}, p, size) && !way(new double[]{p[0], p[1] + (away ? -3 : 3), p[2]}, p, size)) ok(false, "cannot drive to its own place at " + d + " in, robot " + size); }
        test("too far for the field", () -> { M r = new M(); r.at = null; r.st = new ShotTable(new double[]{200, 260, 320}, new double[]{2400, 2600, 3200}); start(r);
            q.add(() -> say("no room at that distance: takes the farthest place that fits", at(r) > 150 && at(r) < 260 && r.s().contains("tile"), r.s()));
            double[] d = {0}; q.add(() -> d[0] = at(r)); press(() -> r.gamepad1.dpad_right = true); q.add(() -> say("D-pad still goes farther, for a practice without walls", at(r) > d[0], r.s())); run(r); });
        test("RT too early", () -> { M r = new M(); r.at = null; q = new ArrayList<>(); idle(2); q.add(() -> LinearOpMode.started = true); idle(1); boolean[] rt = {false}; int[] k = {0};
            r.mid = () -> { clear(r.gamepad1); r.gamepad1.left_bumper = k[0]++ > 3 && k[0] < 7; r.gamepad1.right_trigger = rt[0] ? 1 : 0; };
            idle(6); q.add(() -> rt[0] = true); idle(2); q.add(() -> say("RT before READY does not shoot", r.balls == 0 && r.set > 0, r.balls + " " + r.s())); idle(150);
            q.add(() -> say("RT held from before READY: one ball at READY", r.balls == 1, r.balls + " " + r.s())); idle(50); q.add(() -> say("and only one", r.balls == 1, "" + r.balls)); run(r); });
        if (bugs > 0) { System.out.println(bugs + " bugs"); System.exit(1); }
        System.out.println("ok, " + checks + " map checks");
        System.exit(0);
    }
}
