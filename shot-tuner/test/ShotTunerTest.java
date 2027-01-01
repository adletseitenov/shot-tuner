import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.hardware.*;
import com.qualcomm.robotcore.util.ElapsedTime;
import org.firstinspires.ftc.teamcode.shottuner.*;
import java.io.*;
import java.util.*;

/** Runs on a PC: java ShotTunerTest. The FTC classes are small fakes, see fake/. */
public class ShotTunerTest {
    static int n = 0;
    static void ok(boolean b, String what) { n++; if (!b) throw new AssertionError(what); }
    static void near(double a, double b, double e, String what) { ok(Math.abs(a - b) <= e, what + ": " + a + " instead of " + b); }
    static void bad(Runnable r, String what) { try { r.run(); } catch (IllegalArgumentException e) { n++; return; } throw new AssertionError("accepted " + what); }

    public static void main(String[] a) throws Exception { Locale.setDefault(Locale.GERMANY); table(); spot(); tuner(); program(false); program(true); System.out.println("ok, " + n + " checks"); }

    static void table() throws Exception {
        ShotTable t = new ShotTable(new double[]{200, 60, 120}, new double[]{3000, 2000, 2300.5});
        near(t.rpm(60), 2000, 0, "first"); near(t.rpm(90), 2150.25, 1e-9, "between"); near(t.rpm(10), 2000, 0, "below"); near(t.rpm(900), 3000, 0, "above");
        ok(t.toJava().equals("new ShotTable(new double[]{60, 120, 200}, new double[]{2000, 2300.5, 3000})"), t.toJava());
        bad(() -> new ShotTable(new double[]{1, 1}, new double[]{5, 6}), "twice"); bad(() -> new ShotTable(new double[]{}, new double[]{}), "empty");
        bad(() -> new ShotTable(new double[]{1}, new double[]{Double.NaN}), "NaN"); bad(() -> new ShotTable(new double[]{1, 2}, new double[]{5}), "lengths");
        File f = new File(System.getProperty("java.io.tmpdir"), "st" + System.nanoTime() + "/x.csv");
        ok(ShotTable.load(f, t) == t, "no file"); t.save(f); t.save(f); ShotTable u = ShotTable.load(f, null);
        ok(Arrays.equals(u.rpms(), t.rpms()) && Arrays.equals(u.distances(), t.distances()), "round trip");
        try (FileWriter w = new FileWriter(f)) { w.write("distance,rpm\n60,abc\n"); } ok(ShotTable.load(f, t) == t, "damaged");
        try (FileWriter w = new FileWriter(f)) { w.write(""); } ok(ShotTable.load(f, t) == t, "empty file");
    }
    static Spot.Result shoot(double rpm, double mid, double half) { return rpm < mid - half ? Spot.Result.SHORT : rpm > mid + half ? Spot.Result.LONG : Spot.Result.HIT; }

    static void spot() {
        for (double off : new double[]{.8, .92, 1, 1.08, 1.25}) {
            Spot s = new Spot(100, 2500, 1, .12);
            for (int i = 0; i < 9; i++) { double r = s.next(); s.add(r, shoot(r, 2500 * off, 70)); }
            near(s.best(), 2500 * off, 60, "clean shots, off by " + off);
        }
        Spot s = new Spot(100, 2500, 1, .12); double x = s.next(), y = s.best();
        s.add(2400, Spot.Result.LONG); ok(s.undo() && s.next() == x && s.best() == y && s.shots() == 0 && !s.undo(), "undo brings everything back");
        for (int i = 0; i < 12; i++) { double r = s.next(); s.add(r, i == 2 ? Spot.Result.LONG : shoot(r, 2600, 70)); }
        near(s.best(), 2600, 80, "one wrong button");
        for (int i = 0; i < 300; i++) s.add(2500, Spot.Result.values()[i % 3]); ok(s.best() > 1000 && s.best() < 4000, "nonsense answers stay finite");
    }
    static void tuner() {
        ShotTable st = new ShotTable(new double[]{60, 120, 200}, new double[]{2400, 2600, 3200});
        ShotTuner t = new ShotTuner(ShotTuner.Mode.TRIM, st, 6000); ok(t.table() == st && t.spots() == 2, "start");
        for (int i = 0; i < 2; i++, t.go(1)) while (!t.spotDone()) t.record(t.nextRpm(), shoot(t.nextRpm(), st.rpm(t.distance()) * 1.05, 90));
        ok(t.allDone() && t.totalShots() == 12 && !t.tableFine() && !t.inconsistent(), "trim is 12 shots");
        for (double d : new double[]{60, 120, 200}) near(t.table().rpm(d) / st.rpm(d), 1.05, .03, "trim moves the whole table");
        t = new ShotTuner(ShotTuner.Mode.TRIM, st, 6000);      // far is 8 % low, near is right
        for (int i = 0; i < 2; i++, t.go(1)) while (!t.spotDone()) t.record(t.nextRpm(), shoot(t.nextRpm(), st.rpm(t.distance()) * (t.distance() > 130 ? 1.08 : 1), 90));
        near(t.table().rpm(200) / st.rpm(200), 1.08, .03, "trim far"); near(t.table().rpm(60) / st.rpm(60), 1, .03, "trim near");
        t = new ShotTuner(ShotTuner.Mode.TRIM, st, 6000);
        for (int i = 0; i < 2; i++, t.go(1)) while (!t.spotDone()) t.record(t.nextRpm(), shoot(t.nextRpm(), st.rpm(t.distance()), 90));
        ok(t.tableFine(), "a good table is called fine"); near(t.table().rpm(120) / st.rpm(120), 1, .015, "and stays");
        t = new ShotTuner(ShotTuner.Mode.TRIM, st, 6000);
        t.record(2800, Spot.Result.LONG); t.record(3000, Spot.Result.SHORT); ok(!t.inconsistent(), "one wrong answer is normal");
        t.record(2800, Spot.Result.LONG); t.record(3000, Spot.Result.SHORT); ok(t.inconsistent(), "contradicting answers are noticed");
        t = new ShotTuner(ShotTuner.Mode.FULL, st, 6000); Set<Double> seen = new HashSet<>();
        for (int i = 0; i < t.spots(); i++, t.go(1)) { seen.add(t.distance()); while (!t.spotDone()) t.record(t.nextRpm(), shoot(t.nextRpm(), 2000 + 8 * t.distance(), 90)); }
        ok(seen.size() == 4 && t.allDone() && t.totalShots() == 20, "20 shots at 4 places");
        for (double d = 60; d <= 200; d += 10) near(t.table().rpm(d), 2000 + 8 * d, 90, "full table at " + d);
        int k = 0; while (t.undo() > 0) k++; ok(k == 20 && t.table() == st && t.spot() == 0, "undo everything");
        t.standAt(95); near(t.distance(), 95, 0, "stand"); t.record(2600, Spot.Result.HIT); t.standAt(150); near(t.distance(), 95, 0, "cannot move a spot with shots");
        t.record(Double.NaN, Spot.Result.HIT); ok(t.shots() == 1, "NaN rpm ignored");
        t = new ShotTuner(ShotTuner.Mode.FULL, st, 2500); for (int i = 0; i < 20; i++) { ok(t.nextRpm() <= 2500, "limit"); t.record(t.nextRpm(), Spot.Result.SHORT); } ok(t.table().rpm(200) <= 2500, "table limit");
        ok(new ShotTuner(ShotTuner.Mode.FULL, new ShotTable(new double[]{100}, new double[]{2500}), 6000).spots() == 1, "one row");
    }

    /** A fake robot and a fake driver go through the whole program with the gamepad. */
    static class Robot extends ShotTunerOpMode {
        double set, now, fed; int balls; boolean was; final boolean sensor; double x = 100;
        Robot(boolean s) { sensor = s; }
        protected void setup(HardwareMap h) { }
        protected ShotTable startTable() { return new ShotTable(new double[]{60, 120, 200}, new double[]{2400, 2600, 3200}); }
        protected void setRpm(double r) { set = r; now += (r - now) * .15; }
        protected double rpm() { return now; }
        protected double distance() { return sensor ? x : Double.NaN; }
        protected String tableName() { return "test" + sensor; }
        protected void feed(boolean on) { if (on && !was) { balls++; fed = now; } was = on; }
    }
    static void program(boolean sensor) throws Exception {
        final Robot r = new Robot(sensor); final Iterator<Runnable> script = script(r); LinearOpMode.started = LinearOpMode.stopped = false;
        LinearOpMode.tick = () -> { ElapsedTime.now += .02; r.gamepad1.a = r.gamepad1.b = r.gamepad1.x = r.gamepad1.y = r.gamepad1.dpad_up = r.gamepad1.dpad_down = r.gamepad1.left_bumper = r.gamepad1.right_bumper = false; if (script.hasNext()) script.next().run(); else LinearOpMode.stopped = true; };
        r.runOpMode(); near(r.set, 0, 0, "flywheel stopped at the end"); ok(!r.was, "feeder stopped at the end"); ok(r.balls == 20, "20 balls, not " + r.balls);
        ShotTable t = ShotTunerOpMode.saved(r.tableName(), null); ok(t != null, "saved");
        for (double d = 60; d <= 200; d += 20) near(t.rpm(d), truth(d), 110, "program, table at " + d);
    }
    static double truth(double d) { return 2100 + 7 * d; }
    static Iterator<Runnable> script(final Robot r) {
        final Gamepad g = r.gamepad1; final List<Runnable> q = new ArrayList<>(); final Runnable idle = () -> { };
        for (int i = 0; i < 3; i++) q.add(idle);
        q.add(() -> LinearOpMode.started = true); q.add(idle);
        q.add(() -> { ok(r.set == 0, "no spin before LB"); g.right_trigger = 1; }); q.add(() -> g.right_trigger = 0); q.add(() -> ok(r.balls == 0, "no shot while off"));
        q.add(() -> g.a = true); q.add(() -> ok(r.telemetry.shown.contains("Shoot first"), "answer before a shot")); q.add(() -> g.left_bumper = true);
        q.add(() -> g.right_trigger = 1); q.add(() -> { g.right_trigger = 0; ok(r.balls == 0, "no shot before READY"); });
        final int[] need = {7, 5, 4, 4};
        for (int s = 0; s < 4; s++) {
            q.add(() -> { String t = r.telemetry.shown; r.x = Double.parseDouble(t.replaceAll("(?s).*stand at (\\d+).*", "$1")); });
            for (int i = 0; i < need[s]; i++) {
                for (int k = 0; k < 60; k++) q.add(idle);
                q.add(() -> g.right_trigger = 1); q.add(idle); q.add(() -> g.right_trigger = 0);
                q.add(() -> { Spot.Result o = shoot(r.fed, truth(r.x), 90); g.a = o == Spot.Result.HIT; g.dpad_down = o == Spot.Result.SHORT; g.dpad_up = o == Spot.Result.LONG; }); q.add(idle);
                if (i == 1) { q.add(() -> g.a = true); q.add(idle); q.add(() -> ok(r.telemetry.shown.contains("Shoot first"), "one answer per shot")); }
                if (i == 2) { q.add(() -> g.b = true); q.add(idle); q.add(() -> { ok(r.telemetry.shown.contains("removed"), "undo"); Spot.Result o = shoot(r.fed, truth(r.x), 90); g.a = o == Spot.Result.HIT; g.dpad_down = o == Spot.Result.SHORT; g.dpad_up = o == Spot.Result.LONG; }); q.add(idle); }
            }
            q.add(() -> g.right_bumper = true); q.add(idle); q.add(idle);
        }
        q.add(() -> { ok(r.telemetry.shown.contains("new ShotTable("), "table on the screen"); g.y = true; }); q.add(idle); q.add(() -> ok(r.telemetry.shown.contains("SAVED"), "saved message"));
        return q.iterator();
    }
}
