import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.hardware.*;
import com.qualcomm.robotcore.util.ElapsedTime;
import org.firstinspires.ftc.teamcode.shottuner.*;
import java.util.*;
import java.util.function.*;

/** Whole sessions with a pretend robot: lost presses, no encoder, a pushed robot, STOP without saving and so on. */
public class Bugs {
    static class R extends ShotTunerOpMode {
        double set, now, x = Double.NaN; boolean was, nan, dead, neg, weak, web; int balls; Runnable mid; String name = "b" + System.nanoTime();
        ShotTable st = new ShotTable(new double[]{60, 120, 200}, new double[]{2400, 2600, 3200});
        List<Double> fedTargets = new ArrayList<>();
        protected void setup(HardwareMap h) { }
        protected ShotTable startTable() { return st; }
        protected void setRpm(double r) { set = r; now += ((weak ? .8 * r : r) - now) * .15; if (mid != null) mid.run(); }
        protected double rpm() { return nan ? Double.NaN : dead ? 0 : neg ? -now : now; }
        protected double distance() { return x; }
        protected String tableName() { return name; }
        protected boolean webPage() { return web; }
        protected void feed(boolean on) { if (on && !was) balls++; if (on) fedTargets.add(set); was = on; }
        String s() { return telemetry.shown; }
    }
    static void clear(Gamepad g) { g.a = g.b = g.x = g.y = g.dpad_up = g.dpad_down = g.dpad_left = g.dpad_right = g.left_bumper = g.right_bumper = false; }
    static List<Runnable> q;
    static void idle(int n) { for (int i = 0; i < n; i++) q.add(() -> { }); }
    static void press(Runnable r) { q.add(r); idle(2); }
    static void start(R r) { q = new ArrayList<>(); idle(2); q.add(() -> LinearOpMode.started = true); idle(1); press(() -> r.gamepad1.left_bumper = true); idle(70); }
    static void begin(R r) { q.add(() -> LinearOpMode.started = true); idle(1); press(() -> r.gamepad1.left_bumper = true); idle(70); }
    static void put(String name, ShotTable t) { try { t.save(ShotTunerOpMode.file(name)); } catch (Exception e) { throw new RuntimeException(e); } }
    static double at(R r) { return Double.parseDouble(r.s().replaceAll("(?s).*stand at (\\d+).*", "$1")); }
    static void answer(R r, double mid, double half) { double v = r.fedTargets.get(r.fedTargets.size() - 1); if (v < mid - half) r.gamepad1.dpad_down = true; else if (v > mid + half) r.gamepad1.dpad_up = true; else r.gamepad1.a = true; }
    static String json = "";
    static void json(R r) { for (int i = 0; i < 2; i++) { q.add(() -> { try (java.net.Socket s = new java.net.Socket("127.0.0.1", Integer.parseInt(r.s().replaceAll("(?s).*192.168.43.1:(\\d+).*", "$1")))) {
        s.getOutputStream().write("GET /state HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n".getBytes("US-ASCII")); json = new Scanner(s.getInputStream(), "UTF-8").useDelimiter("\\A").next(); } catch (Exception e) { throw new RuntimeException(e); } }); idle(10); } }
    static String note() { return json.replaceAll("(?s).*(\"note\":\"[a-z]*\").*", "$1"); }
    static void shot(R r) { q.add(() -> r.gamepad1.right_trigger = 1); idle(2); q.add(() -> r.gamepad1.right_trigger = 0); idle(1); }
    static void run(R r) {
        LinearOpMode.started = LinearOpMode.stopped = false; Iterator<Runnable> it = q.iterator();
        LinearOpMode.tick = () -> { ElapsedTime.now += .02; if (r.mid == null) clear(r.gamepad1); if (it.hasNext()) it.next().run(); else LinearOpMode.stopped = true; };
        r.runOpMode();
    }
    static int bugs = 0, checks = 0;
    static void say(String n, boolean ok, String d) { checks++; if (!ok) { bugs++; System.out.println("BUG  " + n + "  " + d.replace("\n", " | ")); } }
    static void test(String n, Runnable t) { try { t.run(); } catch (Throwable e) { bugs++; System.out.println("BUG  " + n + " threw " + e); } }

    public static void main(String[] a) {
        test("press in the middle of the loop", () -> { R r = new R(); start(r); shot(r);
            int[] hold = {0}; q.add(() -> r.mid = () -> { if (++hold[0] == 1) r.gamepad1.a = true; if (hold[0] == 8) r.gamepad1.a = false; }); idle(12);
            q.add(() -> say("press in the middle of the loop, held 7 loops", r.s().contains("Shots here: 1"), r.s())); run(r); });
        test("toJava", () -> { int bad = 0, n = 0; String ex = ""; Random q = new Random(1);
            for (int k = 0; k < 400; k++) { double lo = 20 + q.nextInt(80), hi = lo + 20 + q.nextInt(200); ShotTable s = new ShotTable(new double[]{lo, hi}, new double[]{2400, 3000});
                ShotTuner t = new ShotTuner(ShotTuner.Mode.FULL, s, 6000); for (int i = 0; i < 4; i++, t.go(1)) t.record(t.nextRpm(), Spot.Result.HIT);
                n++; String e = reparse(t.table()); if (e != null) { bad++; ex = t.table().toJava(); } }
            say("toJava pastes back, no sensor (" + n + " tables)", bad == 0, bad + " crash, e.g. " + ex);
            ShotTuner t = new ShotTuner(ShotTuner.Mode.TRIM, new ShotTable(new double[]{60, 120}, new double[]{2400, 2600}), 6000); t.standAt(60.03); t.record(2400, Spot.Result.HIT);
            String e = reparse(t.table()); say("toJava, sensor says 60.03", e == null, e + " " + t.table().toJava());
            t = new ShotTuner(ShotTuner.Mode.FULL, new ShotTable(new double[]{.6, 1.2, 2}, new double[]{2400, 2600, 3200}), 6000); for (int i = 0; i < 4; i++, t.go(1)) t.record(t.nextRpm(), Spot.Result.HIT);
            e = reparse(t.table()); say("toJava, metres", e == null, e + " " + t.table().toJava()); });
        test("moved", () -> { R r = new R(); r.x = 130; start(r); shot(r); idle(70); shot(r); press(() -> r.gamepad1.a = true); idle(70); q.add(() -> r.x = 170); idle(2); int[] b = {0}; q.add(() -> b[0] = r.balls); shot(r);
            q.add(() -> say("robot moved 40 cm: warned", r.s().contains("Robot moved"), (r.balls - b[0]) + " ball fed; " + r.s())); run(r); });
        test("first", () -> { R r = new R(); r.x = 200; start(r); shot(r); q.add(() -> say("sensor: first shot keeps its target", new HashSet<>(r.fedTargets).size() <= 1, "targets while feeding " + r.fedTargets)); run(r); });
        test("nan", () -> { R r = new R(); r.nan = true; start(r); q.add(() -> say("rpm NaN is not READY", !r.s().contains("READY"), r.s())); run(r); });
        test("dead", () -> { R r = new R(); r.dead = true; start(r); idle(200); q.add(() -> say("encoder unplugged: stops and says why", r.set == 0 && r.s().contains("ncoder"), "target " + r.set + "; " + r.s())); run(r); });
        test("neg", () -> { R r = new R(); r.neg = true; start(r); idle(200); q.add(() -> say("encoder backwards: stops and says why", r.set == 0 && r.s().contains("ncoder"), "target " + r.set + "; " + r.s())); run(r); });
        test("lock", () -> { R r = new R(); r.name = "trim"; try { r.st.save(ShotTunerOpMode.file("trim")); } catch (Exception e) { throw new RuntimeException(e); } start(r); shot(r); press(() -> r.gamepad1.dpad_right = true);
            q.add(() -> say("ball went sideways, distance still settable", r.s().contains("stand at 184"), r.s())); run(r); });
        test("hold", () -> { R r = new R(); start(r); q.add(() -> r.gamepad1.right_trigger = 1); idle(3); press(() -> r.gamepad1.dpad_down = true); idle(3); q.add(() -> say("RT held while answering: feeding stops", !r.was, "feeding " + r.was + " target " + r.fedTargets)); q.add(() -> r.gamepad1.right_trigger = 0); run(r); });
        test("code", () -> { R r = new R(); try { r.st.save(ShotTunerOpMode.file(r.name)); } catch (Exception e) { throw new RuntimeException(e); } r.st = new ShotTable(new double[]{60, 200}, new double[]{2000, 2900}); q = new ArrayList<>(); idle(3); q.add(() -> say("INIT warns that the code has other numbers", r.s().contains("differ"), r.s())); run(r); });
        test("stop", () -> { R r = new R(); start(r); shot(r); press(() -> r.gamepad1.a = true); run(r); R z = new R(); z.name = r.name; q = new ArrayList<>(); idle(3); q.add(() -> say("STOP without Y: answers can be recovered", z.s().contains("not saved"), z.s())); run(z); });
        test("recover", () -> { R r = new R(); start(r); shot(r); press(() -> r.gamepad1.dpad_down = true); run(r); R z = new R(); z.name = r.name; q = new ArrayList<>(); idle(2); press(() -> z.gamepad1.y = true);
            q.add(() -> LinearOpMode.started = true); idle(2); press(() -> z.gamepad1.y = true); run(z); ShotTable v = ShotTunerOpMode.saved(r.name, null);
            say("recovered answers can be saved with Y", v != null && v.rpm(60) > 2401 && !ShotTunerOpMode.file(r.name + "-unsaved").exists(), "" + (v == null ? null : v.toJava())); });
        test("one", () -> { R r = new R(); r.st = new ShotTable(new double[]{100}, new double[]{2500}); q = new ArrayList<>(); idle(3); q.add(() -> say("one row: INIT does not promise 4 places", !r.s().contains("4 places"), r.s())); run(r); });
        test("rb", () -> { R r = new R(); start(r); for (int i = 0; i < 4; i++) press(() -> r.gamepad1.right_bumper = true); q.add(() -> say("places skipped by RB can be reached again", r.s().contains("Place: 1 of 4"), r.s())); run(r); });
        // After the merge: messages and states that must not contradict each other.
        test("fine", () -> { R r = new R(); put(r.name, new ShotTable(new double[]{60, 200}, new double[]{3000, 3900})); q = new ArrayList<>(); idle(2); press(() -> r.gamepad1.y = true); begin(r);
            for (int p = 0; p < 2; p++) { for (int i = 0; i < 7 - 2 * p; i++) { idle(70); shot(r); q.add(() -> answer(r, r.st.rpm(at(r)), 90)); idle(2); } press(() -> r.gamepad1.right_bumper = true); }
            q.add(() -> say("TRIM of the code table, another one is saved: no 'saving changes little'", r.s().contains("DONE") && !r.s().contains("changes little"), r.s())); run(r); });
        test("lost", () -> { R r = new R(); ShotTable old = new ShotTable(new double[]{60, 200}, new double[]{2222, 3333}); put(r.name + "-unsaved", old); q = new ArrayList<>(); idle(2); press(() -> r.gamepad1.y = true); begin(r);
            shot(r); press(() -> r.gamepad1.a = true); press(() -> r.gamepad1.b = true); run(r); ShotTable u = ShotTunerOpMode.saved(r.name + "-unsaved", null);
            say("one answer and undo do not delete last time's answers", u != null && u.toJava().equals(old.toJava()), "" + (u == null ? null : u.toJava())); });
        test("slow", () -> { R r = new R(); r.web = true; start(r); shot(r); press(() -> r.gamepad1.dpad_down = true); q.add(() -> r.weak = true); idle(350); json(r);
            q.add(() -> say("page says why there is no READY, after an answer", r.s().contains("does not reach") && json.contains("\"note\":\"slow\""), note())); 
            shot(r); idle(10); json(r); q.add(() -> say("page says why there is no READY, after RT", json.contains("\"note\":\"slow\""), note())); run(r); });
        test("blink", () -> { R r = new R(); r.x = 150; start(r); q.add(() -> r.x = Double.NaN); shot(r); q.add(() -> r.x = 150); press(() -> r.gamepad1.a = true); shot(r);
            q.add(() -> say("sensor blinks at RT: the shot is not written to another distance", r.s().contains("stand at 150"), r.s())); run(r); });
        test("sensor lost", () -> { R r = new R(); r.x = 150; start(r); shot(r); idle(5); q.add(() -> r.x = Double.NaN); idle(80); press(() -> r.gamepad1.dpad_right = true);
            q.add(() -> say("sensor gone for good: D-pad goes on from the measured distance", r.s().contains("stand at 155"), r.s())); run(r); });
        test("again", () -> { R r = new R(); r.dead = true; start(r); idle(200); q.add(() -> r.dead = false); press(() -> r.gamepad1.left_bumper = true); idle(70);
            q.add(() -> say("flywheel runs again: no 'stopped' message", r.s().contains("READY") && !r.s().contains("Flywheel stopped"), r.s())); run(r); });
        test("off", () -> { R r = new R(); q = new ArrayList<>(); idle(2); q.add(() -> LinearOpMode.started = true); idle(1); press(() -> r.gamepad1.left_bumper = true); shot(r); press(() -> r.gamepad1.left_bumper = true);
            q.add(() -> say("flywheel switched off: no 'Wait for READY'", !r.s().contains("Wait for READY"), r.s())); run(r); });
        test("undo while feeding", () -> { R r = new R(); start(r); shot(r); press(() -> r.gamepad1.a = true); press(() -> r.gamepad1.right_bumper = true); idle(70); q.add(() -> { r.fedTargets.clear(); r.gamepad1.right_trigger = 1; }); idle(2); press(() -> r.gamepad1.b = true); idle(3);
            q.add(() -> say("B while RT is held: no feeding at the rpm of another place", !r.was && new HashSet<>(r.fedTargets).size() == 1, "feeding " + r.was + ", targets " + r.fedTargets)); q.add(() -> r.gamepad1.right_trigger = 0); run(r); });
        test("undo elsewhere", () -> { R r = new R(); start(r); shot(r); press(() -> r.gamepad1.a = true); press(() -> r.gamepad1.right_bumper = true); press(() -> r.gamepad1.b = true);
            q.add(() -> say("undo goes back a place: it does not say 'just shoot'", r.s().contains("Place: 1 of 4") && !r.s().contains("just shoot"), r.s())); run(r); });
        ShotTuner t = new ShotTuner(ShotTuner.Mode.FULL, new R().st, 6000); for (int s = 0; s < 3; s++) { for (int i = 0; i < 5; i++) t.record(t.nextRpm(), Spot.Result.HIT); t.go(1); }
        long n = 0; for (int w = 0; w < 300; w++) { long z = System.nanoTime(); t.table(); if (w > 200) n += System.nanoTime() - z; }
        long m = 0; for (int w = 0; w < 60; w++) { long z = System.nanoTime(); t.record(t.nextRpm(), Spot.Result.HIT); if (w > 30) m += System.nanoTime() - z; t.undo(); }
        if (bugs > 0) { System.out.println(bugs + " bugs"); System.exit(1); }
        System.out.println("ok, " + checks + " sessions");
        System.out.printf(Locale.US, "PC warm: table() at a new 4th place %.2f ms, record() %.2f ms%n", n / 99 / 1e6, m / 29 / 1e6);
    }
    static String reparse(ShotTable t) { String[] p = t.toJava().split("\\{|\\}"); try { new ShotTable(nums(p[1]), nums(p[3])); return null; } catch (IllegalArgumentException e) { return e.getMessage(); } }
    static double[] nums(String s) { return Arrays.stream(s.split(", ")).mapToDouble(Double::parseDouble).toArray(); }
}
