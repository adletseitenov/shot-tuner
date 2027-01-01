import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import org.firstinspires.ftc.teamcode.shottuner.*;
import java.util.*;

/** The field map: where to stand, the distance from the robot's own position, and driving there only while X is held. */
public class MapTest extends Bugs {
    static class M extends R {
        double[] at = {58, 125, -Math.PI / 2}, to; boolean auto = true; double back = 0; int drove;
        protected double[] pose() { return at; }
        protected boolean canDrive() { return auto; }
        protected double shooterHeading() { return back; }
        protected void drive(double[] p) { to = p; if (p != null) drove++; }
    }
    static void ok(boolean b, String what) { say(what, b, ""); }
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

        test("own distance", () -> { M r = new M(); start(r); shot(r); press(() -> r.gamepad1.a = true);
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
            q.add(() -> say("does not drive through the HIVE", r.to == null && r.s().contains("in the way"), r.s())); run(r); });
        test("cannot drive", () -> { M r = new M(); r.auto = false; start(r); boolean[] x = {false}; r.mid = () -> { clear(r.gamepad1); r.gamepad1.x = x[0]; }; q.add(() -> x[0] = true); idle(4);
            q.add(() -> say("drive() not filled in: X does nothing", r.to == null, r.s())); run(r); });
        test("X held at START", () -> { M r = new M(); q = new ArrayList<>(); r.gamepad1.x = true; r.mid = () -> { clear(r.gamepad1); r.gamepad1.x = true; }; q.add(() -> LinearOpMode.started = true); idle(20);
            q.add(() -> say("X held since INIT does not drive", r.drove == 0, "" + r.drove)); run(r); });
        test("bad position", () -> { M r = new M(); r.at = new double[]{Double.NaN, 1, 2}; start(r); q.add(() -> say("NaN position = no position", r.s().contains("stand at") && !r.s().contains("now"), r.s())); run(r); });
        test("other unit", () -> { M r = new M() { protected String unit() { return "ticks"; } }; start(r); q.add(() -> say("unknown unit: works without the map", r.s().contains("stand at") && !r.s().contains("tile"), r.s())); run(r); });
        if (bugs > 0) { System.out.println(bugs + " bugs"); System.exit(1); }
        System.out.println("ok, " + checks + " map checks");
        System.exit(0);
    }
}
