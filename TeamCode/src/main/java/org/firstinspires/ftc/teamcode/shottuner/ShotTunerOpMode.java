package org.firstinspires.ftc.teamcode.shottuner;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.hardware.Gamepad;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.util.ElapsedTime;

import org.firstinspires.ftc.robotcore.internal.system.AppUtil;

import java.io.File;
import java.io.IOException;
import java.util.Locale;

/**
 * The tuning program. Extend it, fill in the methods below and add @TeleOp: see SimpleShotTuner.
 *
 * INIT:  X / square   switch between TRIM (quick fix) and FULL (new table)
 *        Y / triangle choose the start table: saved, last time's or from the code
 * START: LB           flywheel on / off
 *        RT           shoot (waits until the flywheel is at speed)
 *        A / cross    it scored
 *        D-pad down   too short        D-pad up   too long
 *        B / circle   undo the last answer
 *        RB           next distance
 *        D-pad left / right   distance, when there is no sensor for it
 *        Y / triangle save the table on the robot
 *
 * The same answers can be given on a phone or laptop on the robot's Wi-Fi: http://192.168.43.1:24690
 */
public abstract class ShotTunerOpMode extends LinearOpMode {
    // ---- what you fill in
    /** Get your motors here. */
    protected abstract void setup(HardwareMap hw);
    /**
     * Start with the numbers from https://tailwind-hive-shot.vercel.app. The first and last distance set the range that
     * is tuned. No idea yet? Use your nearest and farthest distance with the same guess for both.
     */
    protected abstract ShotTable startTable();
    /** Called every loop. 0 = let the flywheel stop. */
    protected abstract void setRpm(double rpm);
    /** Measured flywheel rpm. */
    protected abstract double rpm();
    /** true = push balls into the flywheel, false = hold them. Called every loop. */
    protected abstract void feed(boolean on);

    // ---- what you may change
    protected double maxRpm() { return 6000; }
    /** Distance to the goal from odometry or a camera, in the unit of your table. NaN = the driver sets it. */
    protected double distance() { return Double.NaN; }
    /** One press of the D-pad. */
    protected double distanceStep() { return 5; }
    protected String unit() { return "cm"; }
    /** File name, if the robot has more than one table. */
    protected String tableName() { return "shooter"; }
    /** The web page. At an event robots may not send such data over Wi-Fi: check the manual and return false. */
    protected boolean webPage() { return true; }
    /** Allowed rpm error when shooting. */
    protected double readyRpm() { return Math.max(40, .02 * target); }

    /** For your match code: the table saved by this program, or the one from your code if nothing was saved. */
    public static ShotTable saved(String name, ShotTable fallback) { return ShotTable.load(file(name), fallback); }
    public static File file(String name) { return new File(AppUtil.FIRST_FOLDER, "shot-tuner/" + name + ".csv"); }

    private double target = 0;
    private boolean picked;     // the driver chose the start table in INIT, so it may be saved without shots
    private ShotTable lost;     // last time's answers that were never saved

    @Override
    public void runOpMode() {
        ShotPage page = new ShotPage();
        try {
            tune(page);
        } finally {
            page.close();       // the port is free again as soon as the program stops
        }
    }

    private void tune(ShotPage page) {
        setup(hardwareMap);
        if (webPage()) page.open();
        ShotTable code = startTable(), file = saved(tableName(), null);
        lost = saved(tableName() + "-unsaved", null);
        ShotTable[] from = {file, lost, code};      // Y goes through them
        int pick = file != null ? 0 : 2;
        ShotTable start = from[pick];
        boolean fromFile = file != null, y0 = true;
        picked = false;
        ShotTuner.Mode mode = fromFile ? ShotTuner.Mode.TRIM : ShotTuner.Mode.FULL;
        boolean x = true;
        while (opModeInInit()) {
            if (gamepad1.x && !x) mode = mode == ShotTuner.Mode.TRIM ? ShotTuner.Mode.FULL : ShotTuner.Mode.TRIM;
            x = gamepad1.x;
            if (gamepad1.y && !y0) { do pick = (pick + 1) % 3; while (from[pick] == null); start = from[pick]; picked = true; }
            y0 = gamepad1.y;
            telemetry.addData("Mode (X)", mode == ShotTuner.Mode.TRIM ? start.min() == start.max() ? "TRIM: 1 place, 7 shots" : "TRIM: 2 places, 12 shots, fixes the whole table" : start.min() == start.max() ? "FULL, but the start table has 1 distance: only that one is tuned" : "FULL: 4 places, 20 shots, new table");
            telemetry.addData("Start table (Y)", pick == 2 ? "from the code" : pick == 0 ? "saved on the robot" : "last time, not saved");
            if (file != null && !file.toJava().equals(code.toJava())) telemetry.addLine("The saved table and the code differ. The saved one is used in matches.");
            if (lost != null && pick != 1) telemetry.addLine("Last time the answers were not saved. Press Y to go on from them.");
            page.show("{\"init\":true}");
            while (page.command() != null) { }      // a button pressed on the page before START must not act after it
            web(page);
            telemetry.addLine("The flywheel will spin after START and LB. Keep hands away.");
            telemetry.update();
        }

        ShotTuner t = new ShotTuner(mode, start, maxRpm());
        boolean usedInMatches = pick == 0 || file == null && pick == 2;     // another start table must be saved even if it is fine
        boolean on = false, feeding = false, answered = false, lb = true, rb = true, rt = true, a = true, b = true, y = true, up = true, down = true, left = true, right = true;
        double fired = 0, manual = t.distance(), measured = Double.NaN;
        String note = "";
        ElapsedTime steady = new ElapsedTime(), alive = new ElapsedTime(), climb = new ElapsedTime(), shown = new ElapsedTime(), seen = new ElapsedTime();
        ShotTable now = t.table();
        int known = -1;
        boolean fine = false, clash = false;

        Gamepad g = new Gamepad();
        while (opModeIsActive()) {
            g.copy(gamepad1);       // the SDK changes gamepad1 at any moment, so one loop must look at one copy
            double sensor = distance();
            if (!Double.isNaN(sensor)) { measured = sensor; seen.reset(); }
            else if (seen.seconds() < .5) sensor = measured;    // a camera misses a frame now and then
            boolean hasSensor = !Double.isNaN(sensor);

            String web = page.command();     // one button from the page per loop, same meaning as on the gamepad
            if (web == null) web = "";

            if (g.left_bumper && !lb) on = !on;
            if ((g.right_bumper && !rb || web.equals("next")) && !feeding) {
                if (t.spot() < t.spots() - 1) { t.go(1); manual = t.distance(); fired = 0; note = ""; }
                else if (t.spots() > 1 && !t.allDone()) { t.go(-t.spots()); while (t.spotDone()) t.go(1); manual = t.distance(); fired = 0; note = ""; }
                else note = "This was the last place. Press Y to save.";
            }
            if (!hasSensor && t.shots() == 0 && !feeding) {
                double before = manual;
                if (g.dpad_right && !right || web.equals("farther")) { manual += distanceStep(); t.standAt(manual); }
                if ((g.dpad_left && !left || web.equals("closer")) && manual > distanceStep()) { manual -= distanceStep(); t.standAt(manual); }
                if (manual != before) fired = 0;      // that ball flew from another distance
            }

            // An answer belongs to the rpm of the last shot, not to the rpm that is shown now.
            Spot.Result r = g.a && !a || web.equals("hit") ? Spot.Result.HIT
                    : g.dpad_down && !down || web.equals("short") ? Spot.Result.SHORT
                    : g.dpad_up && !up || web.equals("long") ? Spot.Result.LONG : null;
            if (r != null) {
                if (fired <= 0 || answered) note = "Shoot first (RT), then answer.";
                else { t.record(fired, r); answered = true; feeding = false; note = "Noted: " + r + " at " + Math.round(fired) + " rpm"; }
            }
            if (g.b && !b || web.equals("undo")) {
                int place = t.spot();
                double rpm = t.undo();
                note = rpm <= 0 ? "Nothing to undo" : t.spot() == place ? "Last answer removed. Answer again, or just shoot."
                        : "Last answer removed. Back at place " + (t.spot() + 1) + ": answer again, or drive there to shoot.";
                if (rpm > 0) { fired = rpm; answered = false; feeding = false; }
                manual = t.distance();
            }
            if (g.y && !y || web.equals("save")) note = save(t);

            target = on ? t.nextRpm() : 0;
            double speed = rpm();
            if (!(Math.abs(speed - target) <= readyRpm())) steady.reset();      // also when rpm() is NaN
            if (!on || speed > .1 * target) alive.reset();
            if (alive.seconds() > 3) {      // with no encoder the hub gives full power
                on = false;
                target = 0;
                note = "Flywheel stopped: rpm is " + Math.round(speed) + ". Check the encoder cable, motor direction and a jam.";
            }
            boolean ready = on && steady.seconds() > .15;
            if ((ready || !on) && note.startsWith("Wait") || on && (note.startsWith("Press LB") || note.startsWith("Flywheel stopped"))) note = "";
            if (!on || ready) climb.reset();
            boolean slow = climb.seconds() > 6;
            boolean trigger = g.right_trigger > .5;
            if (trigger && !rt) {
                if (!on) note = "Press LB: the flywheel is off.";
                else if (!ready) note = "Wait for READY.";
                else {
                    note = "";
                    if (hasSensor && t.shots() == 0) {
                        t.standAt(sensor);
                        manual = t.distance();
                        if (Math.abs(t.nextRpm() - target) > readyRpm() / 2) { note = "Wait for READY: new rpm for this distance."; fired = 0; }
                    } else if (hasSensor && Math.abs(sensor - t.distance()) > 2 * distanceStep()) note = "Robot moved: go back to " + length(t.distance()) + " " + unit();
                    if (note.isEmpty()) {
                        feeding = true;
                        fired = target;
                        answered = false;
                    }
                }
            }
            if (!trigger || !on) feeding = false;
            setRpm(target);
            feed(feeding);

            lb = g.left_bumper; rb = g.right_bumper; rt = trigger; a = g.a; b = g.b; y = g.y;
            up = g.dpad_up; down = g.dpad_down; left = g.dpad_left; right = g.dpad_right;

            if (t.totalShots() != known) {
                now = t.table();
                if (known >= 0) backup(now, t.totalShots());
                known = t.totalShots();
                fine = usedInMatches && t.tableFine();
                clash = t.inconsistent();
            }
            if (page.watched() && shown.seconds() > .1) {
                shown.reset();
                page.show(state(t, start, now, on, ready, hasSensor, answered ? 0 : fired, clash, fine,
                        slow && (note.isEmpty() || note.startsWith("Noted") || note.startsWith("Wait") || note.startsWith("Last answer")) ? "slow" : note));
            }

            web(page);
            telemetry.addData("Place", "%d of %d: stand at %s %s%s", t.spot() + 1, t.spots(), length(t.distance()), unit(),
                    hasSensor ? " (now " + length(sensor) + ")" : Double.isNaN(measured) ? "" : " (the sensor sees nothing)");
            telemetry.addData("Flywheel", "%.0f / %.0f rpm  %s", rpm(), target, !on ? "OFF (LB)" : ready ? "READY" : "wait");
            telemetry.addData("Shots here", "%d of %d%s", t.shots(), t.need(), !t.spotDone() ? "" : t.allDone() ? "  DONE: Y to save" : "  DONE: RB, next place");
            if (t.shots() > 0) telemetry.addData("Best rpm here", "%.0f  (give or take %.0f)", t.bestRpm(), 2 * t.doubt() * t.bestRpm());
            if (clash) telemetry.addLine("Answers contradict each other: a wrong button (B = undo), or the shooter is inconsistent. Then fix that first.");
            if (fine) telemetry.addLine("Your old table was still about right: saving changes little.");
            telemetry.addLine("RT shoot 1 ball | A scored | D-pad down short, up long | B undo");
            if (slow) telemetry.addLine("The flywheel does not reach the target. Check TICKS_PER_REV, maxRpm() and the motor PIDF.");
            if (!note.isEmpty()) telemetry.addLine(note);
            if (t.allDone()) telemetry.addLine(now.toJava());
            telemetry.update();
        }
        setRpm(0);
        feed(false);
    }

    private void web(ShotPage page) {
        if (page.port() > 0) telemetry.addLine("Page: http://192.168.43.1:" + page.port() + " (phone hub: 192.168.49.1)");
    }

    private String state(ShotTuner t, ShotTable start, ShotTable now, boolean on, boolean ready, boolean sensor, double fired, boolean clash, boolean fine, String note) {
        String k = note.startsWith("Shoot first") ? "shoot" : note.startsWith("This was the last") ? "last" : note.startsWith("Last answer") ? "removed"
                : note.startsWith("Nothing") ? "nothing" : note.startsWith("Press LB") ? "off" : note.startsWith("Flywheel stopped") ? "stopped" : note.equals("slow") ? "slow" : note.startsWith("Wait") ? "wait" : note.startsWith("Robot moved") ? "moved"
                : note.startsWith("SAVED") ? "saved" : note.startsWith("No shots") ? "none" : note.startsWith("NOT SAVED") ? "failed" : "";
        StringBuilder log = new StringBuilder();
        for (double[] s : t.log()) log.append(log.length() > 0 ? "," : "").append(String.format(Locale.US, "[%.3f,%.0f,%d]", s[0], s[1], (int) s[2]));
        return String.format(Locale.US, "{\"place\":%d,\"places\":%d,\"distance\":%.3f,\"unit\":\"%s\",\"step\":%s,\"rpm\":%.0f,\"target\":%.0f,\"on\":%b,\"ready\":%b,"
                        + "\"shots\":%d,\"need\":%d,\"total\":%d,\"done\":%b,\"best\":%.0f,\"give\":%.0f,\"clash\":%b,\"fine\":%b,\"fired\":%.0f,\"sensor\":%b,\"note\":\"%s\",\"start\":%s,\"table\":%s,\"log\":[%s],\"java\":\"%s\"}",
                t.spot() + 1, t.spots(), t.distance(), unit().replaceAll("[^\\p{L}0-9 ]", ""), number(distanceStep()), number(rpm()), target, on, ready,
                t.shots(), t.need(), t.totalShots(), t.allDone(), t.bestRpm(), 2 * t.doubt() * t.bestRpm(), clash, fine, fired, sensor, k, rows(start), rows(now), log, now.toJava());
    }

    /** 1.37 m, but 137 cm. */
    private String length(double d) { return String.format(Locale.US, distanceStep() < 1 ? "%.2f" : "%.0f", d); }

    private static double number(double v) { return Double.isNaN(v) || Double.isInfinite(v) ? 0 : v; }

    private static String rows(ShotTable t) {
        StringBuilder s = new StringBuilder("[");
        double[] d = t.distances(), r = t.rpms();
        for (int i = 0; i < d.length; i++) s.append(i > 0 ? "," : "").append(String.format(Locale.US, "[%.3f,%.1f]", d[i], r[i]));
        return s.append("]").toString();
    }

    /** After every answer, so STOP, a crash or an empty battery loses nothing. Matches do not use this file. */
    private void backup(ShotTable t, int shots) {
        File f = file(tableName() + "-unsaved");
        try {
            if (shots > 0) t.save(f); else if (lost != null) lost.save(f); else f.delete();
        } catch (IOException ignored) { }     // Y will show the reason
    }

    private String save(ShotTuner t) {
        if (t.totalShots() == 0 && !picked) return "No shots yet, nothing to save.";
        try {
            t.table().save(file(tableName()));
            file(tableName() + "-unsaved").delete();
            lost = null;
            return "SAVED. Copy it into your code too:\n" + t.table().toJava();
        } catch (IOException e) {
            return "NOT SAVED: " + e.getMessage();
        }
    }
}
