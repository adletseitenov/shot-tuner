package org.firstinspires.ftc.teamcode.shottuner;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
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
        ShotTable code = startTable(), start = saved(tableName(), code);
        boolean fromFile = start != code;
        ShotTuner.Mode mode = fromFile ? ShotTuner.Mode.TRIM : ShotTuner.Mode.FULL;
        boolean x = true;
        while (opModeInInit()) {
            if (gamepad1.x && !x) mode = mode == ShotTuner.Mode.TRIM ? ShotTuner.Mode.FULL : ShotTuner.Mode.TRIM;
            x = gamepad1.x;
            telemetry.addData("Mode (X)", mode == ShotTuner.Mode.TRIM ? "TRIM: 1 place, 5 shots, fixes the whole table" : "FULL: 4 places, 20 shots, new table");
            telemetry.addData("Start table", fromFile ? "saved on the robot" : "from the code");
            web(page);
            telemetry.addLine("The flywheel will spin after START and LB. Keep hands away.");
            telemetry.update();
        }

        ShotTuner t = new ShotTuner(mode, start, maxRpm());
        boolean on = false, feeding = false, answered = false, lb = true, rb = true, rt = true, a = true, b = true, y = true, up = true, down = true, left = true, right = true;
        double fired = 0, manual = t.distance();
        String note = "";
        ElapsedTime steady = new ElapsedTime(), shown = new ElapsedTime();
        ShotTable now = t.table();
        int known = -1;

        while (opModeIsActive()) {
            double sensor = distance();
            boolean hasSensor = !Double.isNaN(sensor);

            String web = page.command();     // one button from the page per loop, same meaning as on the gamepad
            if (web == null) web = "";

            if (gamepad1.left_bumper && !lb) on = !on;
            if ((gamepad1.right_bumper && !rb || web.equals("next")) && !feeding) {
                if (t.spot() < t.spots() - 1) { t.go(1); manual = t.distance(); fired = 0; note = ""; }
                else note = "This was the last place. Press Y to save.";
            }
            if (!hasSensor && t.shots() == 0 && fired == 0) {
                if (gamepad1.dpad_right && !right || web.equals("farther")) { manual += distanceStep(); t.standAt(manual); }
                if ((gamepad1.dpad_left && !left || web.equals("closer")) && manual > distanceStep()) { manual -= distanceStep(); t.standAt(manual); }
            }

            // An answer belongs to the rpm of the last shot, not to the rpm that is shown now.
            Spot.Result r = gamepad1.a && !a || web.equals("hit") ? Spot.Result.HIT
                    : gamepad1.dpad_down && !down || web.equals("short") ? Spot.Result.SHORT
                    : gamepad1.dpad_up && !up || web.equals("long") ? Spot.Result.LONG : null;
            if (r != null) {
                if (fired <= 0 || answered) note = "Shoot first (RT), then answer.";
                else { t.record(fired, r); answered = true; note = "Noted: " + r + " at " + Math.round(fired) + " rpm"; }
            }
            if (gamepad1.b && !b || web.equals("undo")) {
                double rpm = t.undo();
                note = rpm > 0 ? "Last answer removed. Answer again, or just shoot." : "Nothing to undo";
                if (rpm > 0) { fired = rpm; answered = false; }
                manual = t.distance();
            }
            if (gamepad1.y && !y || web.equals("save")) note = save(t);

            target = on ? t.nextRpm() : 0;
            if (Math.abs(rpm() - target) > readyRpm()) steady.reset();
            boolean ready = on && steady.seconds() > .15;
            boolean trigger = gamepad1.right_trigger > .5;
            if (trigger && !rt) {
                if (!on) note = "Press LB: the flywheel is off.";
                else if (!ready) note = "Wait for READY.";
                else {
                    if (hasSensor) {
                        if (t.shots() == 0) t.standAt(sensor);
                        else if (Math.abs(sensor - t.distance()) > 2 * distanceStep()) note = "Robot moved: go back to " + Math.round(t.distance()) + " " + unit();
                    }
                    feeding = true;
                    fired = target;
                    answered = false;
                    note = "";
                }
            }
            if (!trigger || !on) feeding = false;
            setRpm(target);
            feed(feeding);

            lb = gamepad1.left_bumper; rb = gamepad1.right_bumper; rt = trigger; a = gamepad1.a; b = gamepad1.b; y = gamepad1.y;
            up = gamepad1.dpad_up; down = gamepad1.dpad_down; left = gamepad1.dpad_left; right = gamepad1.dpad_right;

            if (t.totalShots() != known || t.shots() == 0) { now = t.table(); known = t.totalShots(); }
            if (page.port() > 0 && shown.seconds() > .1) {
                shown.reset();
                page.show(state(t, start, now, on, ready, hasSensor, answered ? 0 : fired, note));
            }

            web(page);
            telemetry.addData("Place", "%d of %d: stand at %.0f %s%s", t.spot() + 1, t.spots(), t.distance(), unit(),
                    hasSensor ? String.format(" (now %.0f)", sensor) : "");
            telemetry.addData("Flywheel", "%.0f / %.0f rpm  %s", rpm(), target, !on ? "OFF (LB)" : ready ? "READY" : "wait");
            telemetry.addData("Shots here", "%d of %d%s", t.shots(), ShotTuner.SHOTS, !t.spotDone() ? "" : t.allDone() ? "  DONE: Y to save" : "  DONE: RB, next place");
            if (t.shots() > 0) telemetry.addData("Best rpm here", "%.0f  (sure to about %.1f %%)", t.bestRpm(), 100 * t.doubt());
            telemetry.addLine("RT shoot | A scored | D-pad down short, up long | B undo");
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

    private String state(ShotTuner t, ShotTable start, ShotTable now, boolean on, boolean ready, boolean sensor, double fired, String note) {
        String k = note.startsWith("Shoot first") ? "shoot" : note.startsWith("This was the last") ? "last" : note.startsWith("Last answer") ? "removed"
                : note.startsWith("Nothing") ? "nothing" : note.startsWith("Press LB") ? "off" : note.startsWith("Wait") ? "wait" : note.startsWith("Robot moved") ? "moved"
                : note.startsWith("SAVED") ? "saved" : note.startsWith("No shots") ? "none" : note.startsWith("NOT SAVED") ? "failed" : "";
        StringBuilder log = new StringBuilder();
        for (double[] s : t.log()) log.append(log.length() > 0 ? "," : "").append(String.format(Locale.US, "[%.1f,%.0f,%d]", s[0], s[1], (int) s[2]));
        return String.format(Locale.US, "{\"place\":%d,\"places\":%d,\"distance\":%.1f,\"unit\":\"%s\",\"step\":%s,\"rpm\":%.0f,\"target\":%.0f,\"on\":%b,\"ready\":%b,"
                        + "\"shots\":%d,\"need\":%d,\"total\":%d,\"done\":%b,\"best\":%.0f,\"fired\":%.0f,\"sensor\":%b,\"note\":\"%s\",\"start\":%s,\"table\":%s,\"log\":[%s],\"java\":\"%s\"}",
                t.spot() + 1, t.spots(), t.distance(), unit().replaceAll("[^\\p{L}0-9 ]", ""), number(distanceStep()), number(rpm()), target, on, ready,
                t.shots(), ShotTuner.SHOTS, t.totalShots(), t.allDone(), t.bestRpm(), fired, sensor, k, rows(start), rows(now), log, now.toJava());
    }

    private static double number(double v) { return Double.isNaN(v) || Double.isInfinite(v) ? 0 : v; }

    private static String rows(ShotTable t) {
        StringBuilder s = new StringBuilder("[");
        double[] d = t.distances(), r = t.rpms();
        for (int i = 0; i < d.length; i++) s.append(i > 0 ? "," : "").append(String.format(Locale.US, "[%.1f,%.1f]", d[i], r[i]));
        return s.append("]").toString();
    }

    private String save(ShotTuner t) {
        if (t.totalShots() == 0) return "No shots yet, nothing to save.";
        try {
            t.table().save(file(tableName()));
            return "SAVED. Copy it into your code too:\n" + t.table().toJava();
        } catch (IOException e) {
            return "NOT SAVED: " + e.getMessage();
        }
    }
}
