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
 *        B / circle   red or blue HIVE        A / cross   which side of it (the side the raised cell faces)
 * START: LB           flywheel on / off
 *        RT           shoot (waits until the flywheel is at speed)
 *        A / cross    it scored
 *        D-pad down   too short        D-pad up   too long
 *        B / circle   undo the last answer
 *        RB           next distance
 *        D-pad left / right   distance, when there is no sensor for it
 *        Y / triangle save the table on the robot
 *        X / square   hold: the robot drives to the place by itself, if you filled in drive(). Let go: it stops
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
    /**
     * Where the robot is, for the map on the page: {x, y, heading} in Pedro Pathing field coordinates, inches and radians.
     * null = no localization. Called every loop, also before START: update your localizer here. This is the robot's
     * centre; shooterForward() and shooterLeft() say where the shooter is. The distance to the goal is worked out by itself.
     */
    protected double[] pose() { return null; }
    /** true = the robot can drive to a place by itself: fill in drive() and pose(). It drives only while X is held. */
    protected boolean canDrive() { return false; }
    /** Called every loop after START. {x, y, heading} = drive there; null = stop, or let the driver use the sticks. */
    protected void drive(double[] to) { }
    /** Where the shooter points, degrees from the robot's front, left is plus. 180 = it shoots over the back. */
    protected double shooterHeading() { return 0; }
    /** Distance to the goal from a sensor, in the unit of your table. NaN = take it from pose(), or the driver sets it. */
    protected double distance() { return Double.NaN; }
    /** The longer side of the robot, inches. The map looks for places where it fits. */
    protected double robotSize() { return 18; }
    /** Front to back and side to side, inches, if the robot is not a square. */
    protected double robotLength() { return robotSize(); }
    protected double robotWidth() { return robotSize(); }
    /**
     * From the robot's centre to the shooter axis, inches; minus = behind, or to the right. Distances are measured from
     * there, so do the same in a match: Field.distance(pose, goal, forward, left).
     */
    protected double shooterForward() { return 0; }
    protected double shooterLeft() { return 0; }
    private double[] robot() { return new double[]{robotLength(), robotWidth(), Math.toRadians(shooterHeading()), shooterForward(), shooterLeft()}; }
    /** {x, y} on the floor that your distances are measured to, inches. far = the side away from the audience. */
    protected double[] goal(boolean red, boolean far) { return Field.goal(red, far); }
    /** One press of the D-pad. */
    protected double distanceStep() { return 5; }
    protected String unit() { return "cm"; }
    /** File name, if the robot has more than one table. */
    protected String tableName() { return "shooter"; }
    /** The web page. At an event robots may not send such data over Wi-Fi: check the manual and set ShotLauncher.ON = false. */
    protected boolean webPage() { return ShotLauncher.ON; }
    /**
     * true = the page may start the program, spin the flywheel, shoot and drive, and it has a STOP button. When the phone
     * that does it loses the connection, the flywheel and the drive stop.
     */
    protected boolean fromPage() { return false; }
    /** How long one press of "Shoot" on the page feeds, seconds. Long enough for one ball. */
    protected double feedSeconds() { return .4; }
    /** The page says how many balls flew: 0 or 2. Change the time of feeding here if you can. */
    protected void balls(int n) { }
    /** Allowed rpm error when shooting. */
    protected double readyRpm() { return Math.max(40, .02 * target); }

    /** For your match code: the table saved by this program, or the one from your code if nothing was saved. */
    public static ShotTable saved(String name, ShotTable fallback) { return ShotTable.load(file(name), fallback); }
    public static File file(String name) { return new File(AppUtil.FIRST_FOLDER, "shot-tuner/" + name + ".csv"); }

    /** The robot was lifted for the motor check and now stands on its starting place again: set the starting pose here. */
    protected void placed() { }

    // ---- for EasyShotTuner: the robot is described on the page, not in code
    /** The form as JSON, or "". */
    String form() { return ""; }
    /** A field was filled in. true = start over with the new numbers. */
    boolean fill(String key, String value) { return false; }
    /** What is still missing, "" = nothing. */
    String missing() { return ""; }
    /** The button "check again" before START. */
    boolean again(String command) { return false; }
    /** After START, before the first shot. false = stop. */
    boolean begin(ShotPage page) { return true; }

    private double target = 0;
    private boolean feedingNow;
    private boolean picked;     // the driver chose the start table in INIT, so it may be saved without shots
    private ShotTable lost;     // last time's answers that were never saved
    private boolean red = true, far = true;
    private double[] pose;      // now, null = unknown

    @Override
    public void runOpMode() {
        ShotPage page = new ShotPage();
        try {
            tune(page);
        } finally {
            page.close();       // the port is free again as soon as the program stops
            if (page.stopped()) ShotLauncher.stop(this);
        }
    }

    private void tune(ShotPage page) {
        setup(hardwareMap);
        if (fromPage()) page.allowPower();
        if (webPage()) page.open();
        ShotTable code = startTable(), file = saved(tableName(), null);
        lost = saved(tableName() + "-unsaved", null);
        ShotTable[] from = {file, lost, code};      // Y goes through them
        int pick = file != null ? 0 : 2;
        ShotTable start = from[pick];
        boolean fromFile = file != null, y0 = true;
        picked = false;
        ShotTuner.Mode mode = fromFile ? ShotTuner.Mode.TRIM : ShotTuner.Mode.FULL;
        boolean x = true, b0 = true, a0 = true;
        boolean map = Field.perInch(unit()) > 0;
        boolean late = false, go = false;       // started on the Driver Station with an empty form: still wait for "Start" on the page
        while ((opModeInInit() || (!missing().isEmpty() || late && !go) && opModeIsActive()) && !page.stopped()) {
            if (!missing().isEmpty() && isStarted()) late = true;
            pose = checked(pose());
            if (gamepad1.b && !b0) red = !red;
            if (gamepad1.a && !a0) far = !far;
            b0 = gamepad1.b; a0 = gamepad1.a;
            if (gamepad1.x && !x) mode = mode == ShotTuner.Mode.TRIM ? ShotTuner.Mode.FULL : ShotTuner.Mode.TRIM;
            x = gamepad1.x;
            if (gamepad1.y && !y0) { do pick = (pick + 1) % 3; while (from[pick] == null); start = from[pick]; picked = true; }
            y0 = gamepad1.y;
            telemetry.addData("Mode (X)", mode == ShotTuner.Mode.TRIM ? start.min() == start.max() ? "TRIM: 1 place, 7 shots" : "TRIM: 2 places, 12 shots, fixes the whole table" : start.min() == start.max() ? "FULL, but the start table has 1 distance: only that one is tuned" : "FULL: 4 places, 20 shots, new table");
            telemetry.addData("Start table (Y)", pick == 2 ? "from the code" : pick == 0 ? "saved on the robot" : "last time, not saved");
            if (file != null && !file.toJava().equals(code.toJava())) telemetry.addLine("The saved table and the code differ. The saved one is used in matches.");
            if (lost != null && pick != 1) telemetry.addLine("Last time the answers were not saved. Press Y to go on from them.");
            if (map) telemetry.addData("HIVE (B, A)", "%s, %s side", red ? "red" : "blue", far ? "far" : "audience");
            page.show("{\"init\":true,\"trim\":" + (mode == ShotTuner.Mode.TRIM) + ",\"many\":" + (start.min() < start.max()) + ",\"from\":" + pick + ",\"lost\":" + (lost != null) + ",\"power\":" + fromPage() + form() + field(null, false, false) + "}");
            for (String c; (c = page.command()) != null; ) {
                turn(c);
                if (c.equals("full")) mode = ShotTuner.Mode.FULL;
                if (c.equals("trim")) mode = ShotTuner.Mode.TRIM;
                if (c.equals("last") && lost != null) { pick = pick != 1 ? 1 : file != null ? 0 : 2; start = from[pick]; picked = true; }
                if (c.equals("go") && missing().isEmpty()) { go = true; ShotLauncher.start(this); }
                again(c);
                String[] q = c.split(" ", 3);
                if (q.length == 3 && q[0].equals("set") && fill(q[1], q[2])) {
                    code = startTable();
                    file = saved(tableName(), null);
                    lost = saved(tableName() + "-unsaved", null);
                    from = new ShotTable[]{file, lost, code};
                    picked = q[1].matches("table|wheel|wk|grip");       // just typed in: that is the one to start from
                    pick = file != null && !picked ? 0 : 2;
                    start = from[pick];
                    map = Field.perInch(unit()) > 0;
                }
            }      // an answer pressed on the page before START must not act after it
            if (!missing().isEmpty()) telemetry.addLine("Describe the shooter on the page first.");
            web(page);
            telemetry.addLine("The flywheel will spin after START and LB. Keep hands away.");
            telemetry.update();
        }

        if (page.stopped() || isStopRequested() || !begin(page)) return;
        ShotTuner t = new ShotTuner(mode, start, maxRpm());
        boolean usedInMatches = pick == 0 || file == null && pick == 2;     // another start table must be saved even if it is fine
        boolean on = false, feeding = false, answered = false, lb = true, rb = true, rt = true, a = true, b = true, y = true, up = true, down = true, left = true, right = true;
        double fired = 0, manual = t.distance(), measured = Double.NaN;
        String note = "";
        double[][] stood = new double[t.spots()][];     // where the robot was at the first shot of each place
        double[] chosen = null, spot = null, going = null, end = null, last = null;      // picked on the map; where to stand; where the robot drives now, and after that; its pose one loop ago
        double planned = t.distance(), spotFor = Double.NaN;
        int chosenAt = 0, fitted = -1;
        boolean early = false;      // RT was pressed before READY and is still held
        boolean gx = true, spotRed = red, spotFar = far;
        ElapsedTime steady = new ElapsedTime(), alive = new ElapsedTime(), climb = new ElapsedTime(), shown = new ElapsedTime(), seen = new ElapsedTime();
        ShotTable now = t.table();
        int known = -1;
        boolean remote = false, pageShot = false;      // the page started the flywheel; it is shooting
        ElapsedTime pulse = new ElapsedTime();
        boolean fine = false, clash = false;
        Dip dip = new Dip();

        Gamepad g = new Gamepad();
        while (opModeIsActive() && !page.stopped()) {
            g.copy(gamepad1);       // the SDK changes gamepad1 at any moment, so one loop must look at one copy
            pose = checked(pose());
            double sensor = distance();
            if (Double.isNaN(sensor) && pose != null && map) {
                double[] goal = goal(red, pose[1] > Field.SIZE / 2);
                sensor = Field.distance(pose, goal, shooterForward(), shooterLeft()) * Field.perInch(unit());
            }
            if (!Double.isNaN(sensor)) { measured = sensor; seen.reset(); }
            else if (seen.seconds() < .5) sensor = measured;    // a camera misses a frame now and then
            boolean hasSensor = !Double.isNaN(sensor);

            String web = page.command();     // one button from the page per loop, same meaning as on the gamepad
            if (web == null) web = "";
            if (web.equals("team") || web.equals("side")) { turn(web); chosen = null; stood = new double[t.spots()][]; }     // the old places belong to the other HIVE

            if (g.left_bumper && !lb) { on = !on; remote = false; }
            if (web.equals("flyon") && !on) {
                on = true;
                remote = true;
                if (hasSensor && t.shots() == 0) { t.standAt(sensor); manual = t.distance(); fired = 0; }     // spin up for where it really stands
            }
            if (web.equals("flyoff")) on = false;
            if (on && remote && !page.present()) { on = false; note = "No phone: the flywheel was stopped."; }
            if (web.equals("shoot")) { pageShot = true; pulse.reset(); }
            if (pageShot && (pulse.seconds() > feedSeconds() || !page.present())) pageShot = false;
            if ((g.right_bumper && !rb || web.equals("next")) && !feeding) {
                if (t.spot() < t.spots() - 1) { t.go(1); manual = t.distance(); fired = 0; note = ""; }
                else if (t.spots() > 1 && !t.allDone()) { t.go(-t.spots()); while (t.spotDone()) t.go(1); manual = t.distance(); fired = 0; note = ""; }
                else note = "This was the last place. Press Y to save.";
                if (remote) on = false;     // now people carry the robot
            }
            if (!hasSensor && t.shots() == 0 && !feeding) {
                double before = manual;
                if (g.dpad_right && !right || web.equals("farther")) { manual += distanceStep(); t.standAt(manual); }
                if ((g.dpad_left && !left || web.equals("closer")) && manual > distanceStep()) { manual -= distanceStep(); t.standAt(manual); }
                if (manual != before) { fired = 0; chosen = null; }      // that ball flew from another distance
            }
            if (web.equals("auto") && chosen != null && t.shots() == 0 && !feeding) { manual = planned; t.standAt(manual); chosen = null; fired = 0; }
            if (map && web.startsWith("at ")) {
                String[] q = web.split(" ");
                double x1 = Double.parseDouble(q[1]), y1 = Double.parseDouble(q[2]);
                boolean away = y1 > Field.SIZE / 2;
                double[] goal = goal(red, away), p = Field.picked(x1, y1, goal, away, robot());
                if (t.shots() > 0 || feeding) note = "This place already has answers: finish it first.";
                else if (p == null) note = "Not there: no room, or the cell cannot be hit from there.";
                else {
                    if (chosen == null) planned = t.distance();
                    far = away;
                    chosen = p;
                    chosenAt = t.spot();
                    manual = Math.hypot(goal[0] - x1, goal[1] - y1) * Field.perInch(unit());
                    t.standAt(manual);
                    fired = 0;
                    note = "";
                }
            }

            if ((web.equals("none") || web.equals("two")) && fromPage() && fired > 0 && !answered && !feeding) {
                balls(web.equals("none") ? 0 : 2);
                if (web.equals("none")) { fired = 0; note = ""; }        // nothing to answer: shoot again
            }
            // An answer belongs to the rpm of the last shot, not to the rpm that is shown now.
            Spot.Result r = g.a && !a || web.equals("hit") ? Spot.Result.HIT
                    : g.dpad_down && !down || web.equals("short") ? Spot.Result.SHORT
                    : g.dpad_up && !up || web.equals("long") ? Spot.Result.LONG : null;
            if (r != null) {
                if (fired <= 0 || answered) note = "Shoot first (RT), then answer.";
                else { t.record(fired, r); answered = true; feeding = false; if (remote && t.spotDone()) on = false; note = "Noted: " + r + " at " + Math.round(fired) + " rpm"; }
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

            if (chosenAt != t.spot()) chosen = null;
            if (!map) spot = null;
            else if ((t.shots() > 0 || fired > 0) && stood[t.spot()] != null) { spot = stood[t.spot()]; spotFor = Double.NaN; }
            else if (chosen != null) { spot = chosen; spotFor = Double.NaN; }
            else if (spotFor != t.distance() || spotRed != red || spotFar != far) {     // takes a moment, so only when something changed
                spotFor = t.distance(); spotRed = red; spotFar = far;
                spot = Field.spot(spotFor / Field.perInch(unit()), goal(red, far), far, robot());
                if (spot == null && fitted != t.spot() && t.shots() == 0 && fired <= 0) {       // a new place that is too far for the field: take the farthest one
                    for (double d = spotFor / Field.perInch(unit()); spot == null && d > 24; d -= .5) {
                        spot = Field.spot(d, goal(red, far), far, robot());
                        if (spot != null) { manual = d * Field.perInch(unit()); t.standAt(manual); spotFor = t.distance(); }
                    }
                }
                fitted = t.spot();
            }

            if (fromPage() && page.holding()) g.x = true;
            if (g.x && !gx && canDrive() && !feeding) {
                if (pose == null) note = "Cannot drive: the robot does not know where it is.";
                else if (spot == null) note = "Cannot drive: there is no place for this distance.";
                else if (Math.min(Math.min(pose[0], pose[1]), Field.SIZE - Math.max(pose[0], pose[1])) < 3) note = "Cannot drive: the robot is off the field on the map. Check the starting pose in your code.";
                else if ((going = Field.clear(pose, spot, robot()) ? spot : Field.around(pose, spot, robot())) == null) note = "Cannot drive: the HIVE or a FLOWER is in the way. Go around it with the sticks.";
                else { end = spot; note = ""; }
            }
            gx = g.x;
            if (!g.x || pose == null) going = null;
            if (going != null && (spot == null || Math.hypot(spot[0] - end[0], spot[1] - end[1]) > .1)) { going = null; note = "Stopped: the place has changed. Press X again."; }
            if (going != null && last != null && (Math.hypot(pose[0] - last[0], pose[1] - last[1]) > 12 || Math.cos(pose[2] - last[2]) < .5)) {
                going = null;       // a new position: the way was checked from the old one
                note = "Cannot drive: the robot's position jumped. Check it on the map, then press X again.";
            }
            if (going != null && going != end && Math.hypot(pose[0] - going[0], pose[1] - going[1]) < 2.5 && Field.clear(pose, end, robot())) going = end;     // round the corner
            last = pose;
            drive(going);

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
            if ((ready || !on) && note.startsWith("Wait") || on && (note.startsWith("Press LB") || note.startsWith("No phone") || note.startsWith("Flywheel stopped"))) note = "";
            if (!on || ready) climb.reset();
            boolean slow = climb.seconds() > 6;
            boolean trigger = g.right_trigger > .5 || pageShot;
            boolean press = trigger && (!rt || early && ready && going == null);     // pressed too early and still held: shoot at READY
            if (press || !trigger || !on || r != null) early = false;
            if (press && going != null) note = "Let go of X first: the robot is driving.";
            else if (press) {
                if (!on) note = "Press LB: the flywheel is off.";
                else if (!ready) { note = "Wait for READY."; early = true; }
                else {
                    note = "";
                    if (hasSensor && t.shots() == 0) {
                        t.standAt(sensor);
                        manual = t.distance();
                        if (Math.abs(t.nextRpm() - target) > readyRpm() / 2) { note = "Wait for READY: new rpm for this distance."; fired = 0; early = true; }
                    } else if (hasSensor && Math.abs(sensor - t.distance()) > 2 * distanceStep()) note = "Robot moved: go back to " + length(t.distance()) + " " + unit();
                    if (note.isEmpty()) {
                        if (t.shots() == 0) stood[t.spot()] = pose != null ? pose : spot;
                        feeding = true;
                        fired = target;
                        answered = false;
                        dip.start(target);
                    }
                }
            }
            if (!feeding) pageShot = false;       // refused: press again
            if (!trigger || !on) feeding = false;
            feedingNow = feeding;
            setRpm(target);
            feed(feeding);

            dip.look(speed, target, readyRpm(), feedSeconds() + 1.5);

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
                page.show(state(t, start, now, on, ready, hasSensor, answered ? 0 : fired, clash, fine, dip.json() + field(spot, chosen != null, going != null),
                        slow && (note.isEmpty() || note.startsWith("Noted") || note.startsWith("Wait") || note.startsWith("Last answer")) ? "slow" : note));
            }

            telemetry.addData("NOW", now(t, on, ready, going != null, fired > 0 && !answered));
            web(page);
            telemetry.addData("Place", "%d of %d: stand at %s %s%s", t.spot() + 1, t.spots(), length(t.distance()), unit(),
                    hasSensor ? " (now " + length(sensor) + ")" : Double.isNaN(measured) ? "" : " (the sensor sees nothing)");
            if (spot != null && t.shots() == 0) telemetry.addLine((red ? "Red" : "Blue") + " HIVE: " + Field.words(spot, Field.perInch(unit()), unit()));
            telemetry.addData("Flywheel", "%.0f / %.0f rpm  %s", rpm(), target, !on ? "OFF (LB)" : ready ? "READY" : "wait");
            telemetry.addData("Shots here", "%d of %d%s", t.shots(), t.need(), !t.spotDone() ? "" : t.allDone() ? "  DONE: Y to save" : "  DONE: RB, next place");
            if (t.shots() > 0) telemetry.addData("Best rpm here", "%.0f  (give or take %.0f)", t.bestRpm(), 2 * t.doubt() * t.bestRpm());
            if (clash) telemetry.addLine("Answers contradict each other: a wrong button (B = undo), or the shooter is inconsistent. Then fix that first.");
            if (fine) telemetry.addLine("Your old table was still about right: saving changes little.");
            if (canDrive()) telemetry.addLine(going != null ? "DRIVING: let go of X to stop" : "Hold X: the robot drives to the place");
            telemetry.addLine("RT shoot 1 ball | A scored | D-pad down short, up long | B undo");
            if (slow) telemetry.addLine("The flywheel does not reach the target. Check TICKS_PER_REV, maxRpm() and the motor PIDF.");
            if (!note.isEmpty()) telemetry.addLine(note);
            if (t.allDone()) telemetry.addLine(now.toJava());
            telemetry.update();
        }
        setRpm(0);
        feed(false);
        drive(null);
    }

    private void web(ShotPage page) {
        if (page.port() > 0) telemetry.addLine("Page: http://192.168.43.1:" + page.port() + " (phone hub: 192.168.49.1)");
    }

    /** How much the flywheel slows down when a ball goes through, and how soon it is back. This is what its weight and the motor do. */
    static class Dip {
        private final ElapsedTime t = new ElapsedTime();
        private double aim, low, lowAt, backAt, share = Double.NaN, back = Double.NaN;
        private boolean looking;

        void start(double target) { aim = low = target; lowAt = 0; backAt = Double.NaN; looking = true; t.reset(); }

        void look(double speed, double target, double near, double window) {
            if (!looking) return;
            double s = t.seconds();
            if (target == aim && s < window) {
                if (speed < low) { low = speed; lowAt = s; backAt = Double.NaN; }
                else if (Double.isNaN(backAt) && speed > aim - near) backAt = s;
                return;
            }
            looking = false;
            if (target != aim && Double.isNaN(backAt)) return;        // the next rpm came before it was back: nothing to say
            share = 1 - low / aim;
            back = backAt - lowAt;
        }

        /** NaN = never came back in this time. */
        String json() { return Double.isNaN(share) ? "" : String.format(Locale.US, ",\"dip\":%.3f,\"back\":%s", share, Double.isNaN(back) ? "-1" : String.format(Locale.US, "%.2f", back)); }
    }

    private String state(ShotTuner t, ShotTable start, ShotTable now, boolean on, boolean ready, boolean sensor, double fired, boolean clash, boolean fine, String field, String note) {
        String k = note.startsWith("Shoot first") ? "shoot" : note.startsWith("This was the last") ? "last" : note.startsWith("Last answer") ? "removed"
                : note.startsWith("Nothing") ? "nothing" : note.startsWith("Press LB") ? "off" : note.startsWith("Flywheel stopped") ? "stopped" : note.startsWith("No phone") ? "nophone" : note.equals("slow") ? "slow" : note.startsWith("Wait") ? "wait" : note.startsWith("Robot moved") ? "moved" : note.startsWith("Not there") ? "room" : note.startsWith("This place already") ? "busy"
                : note.startsWith("Cannot drive: the robot") ? "blind" : note.startsWith("Cannot drive: there") ? "noplace" : note.startsWith("Cannot drive") ? "blocked" : note.startsWith("Let go") ? "letgo"
                : note.startsWith("SAVED") ? "saved" : note.startsWith("No shots") ? "none" : note.startsWith("NOT SAVED") ? "failed" : "";
        StringBuilder log = new StringBuilder();
        for (double[] s : t.log()) log.append(log.length() > 0 ? "," : "").append(String.format(Locale.US, "[%.3f,%.0f,%d]", s[0], s[1], (int) s[2]));
        return String.format(Locale.US, "{\"power\":%b,\"feed\":%.2f,\"feeding\":%b,\"all\":%s,\"place\":%d,\"places\":%d,\"distance\":%.3f,\"unit\":\"%s\",\"step\":%s,\"rpm\":%.0f,\"target\":%.0f,\"on\":%b,\"ready\":%b,"
                        + "\"shots\":%d,\"need\":%d,\"total\":%d,\"done\":%b,\"best\":%.0f,\"give\":%.0f,\"clash\":%b,\"fine\":%b,\"fired\":%.0f,\"sensor\":%b,\"note\":\"%s\",\"start\":%s,\"table\":%s,\"log\":[%s],\"java\":\"%s\"%s}",
                fromPage(), feedSeconds(), feedingNow, all(t), t.spot() + 1, t.spots(), t.distance(), unit().replaceAll("[^\\p{L}0-9 ]", ""), number(distanceStep()), number(rpm()), target, on, ready,
                t.shots(), t.need(), t.totalShots(), t.allDone(), t.bestRpm(), 2 * t.doubt() * t.bestRpm(), clash, fine, fired, sensor, k, rows(start), rows(now), log, now.toJava(), field);
    }

    /** The map for the page, inches. */
    private String field(double[] spot, boolean chosen, boolean going) {
        if (Field.perInch(unit()) == 0) return "";
        double[] goal = goal(red, far);
        return String.format(Locale.US, ",\"field\":{\"red\":%b,\"far\":%b,\"size\":[%s,%s],\"at\":[%s,%s],\"unit\":\"%s\",\"per\":%s,\"goal\":[%.2f,%.2f],\"spot\":%s,\"pose\":%s,\"picked\":%b,\"auto\":%b,\"going\":%b,\"shooter\":%s}",
                red, far, number(robotLength()), number(robotWidth()), number(shooterForward()), number(shooterLeft()), unit().replaceAll("[^\\p{L}0-9 ]", ""), number(Field.perInch(unit())), goal[0], goal[1], place(spot), place(pose), chosen, canDrive(), going, number(shooterHeading()));
    }

    private static String place(double[] p) { return p == null ? "null" : String.format(Locale.US, "[%.2f,%.2f,%.3f]", p[0], p[1], p[2]); }


    private static double[] checked(double[] p) {
        if (p == null || p.length < 3) return null;
        for (int i = 0; i < 3; i++) if (Double.isNaN(p[i]) || Double.isInfinite(p[i])) return null;
        return new double[]{p[0], p[1], p[2]};
    }

    private void turn(String command) {
        if (command.equals("team")) red = !red;
        if (command.equals("side")) far = !far;
    }

    private static String all(ShotTuner t) {
        StringBuilder s = new StringBuilder("[");
        for (double[] p : t.progress()) s.append(s.length() > 1 ? "," : "").append(String.format(Locale.US, "[%.3f,%.0f,%.0f]", p[0], p[1], p[2]));
        return s.append("]").toString();
    }

    /** The one thing to do now, for the first line of the Driver Station. */
    private String now(ShotTuner t, boolean on, boolean ready, boolean driving, boolean asks) {
        if (driving) return "the robot drives to the place. Let go of X to stop";
        if (asks) return "say where the ball went: A scored, D-pad down short, D-pad up long";
        if (t.allDone()) return "press Y to save the table";
        if (t.spotDone()) return "press RB for the next place";
        String put = t.shots() == 0 ? "put the robot on the place below, " : "";
        return put + (!on ? "press LB to start the flywheel" : ready ? "hold RT until one ball flies out" : "wait until the flywheel is at speed");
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
